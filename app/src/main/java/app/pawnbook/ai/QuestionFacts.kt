package app.pawnbook.ai

import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.util.dayToDate
import app.pawnbook.util.rupees
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Works out the numbers a question needs *before* the model sees it.
 * Small models are bad at calendars and arithmetic and sometimes skip tool calls, so PawnBook resolves
 * "next Friday" to a date and computes the exact amounts itself; the model only has to read them.
 */
object QuestionFacts {
    private val pretty = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val weekdays = DayOfWeek.entries.associateBy { it.name.lowercase() } +
        DayOfWeek.entries.associateBy { it.name.lowercase().take(3) }

    data class DateRef(val phrase: String, val day: Long)

    /** Finds date phrases in [question], e.g. "next friday", "in 10 days", "18 dec", "end of the month". */
    fun dates(question: String, today: Long): List<DateRef> {
        val q = question.lowercase().replace('’', '\'')
        val t = dayToDate(today)
        val out = linkedMapOf<Long, String>()
        fun add(phrase: String, d: LocalDate) { if (d.toEpochDay() !in out) out[d.toEpochDay()] = phrase }

        Regex("\\bday after tomorrow\\b").find(q)?.let { add(it.value, t.plusDays(2)) }
        if (!q.contains("day after tomorrow")) Regex("\\btomorrow\\b").find(q)?.let { add(it.value, t.plusDays(1)) }
        Regex("\\btoday\\b|\\bright now\\b|\\bnow\\b").find(q)?.let { add(it.value, t) }

        Regex("\\b(?:in|after|within)\\s+(\\d{1,3}|a|one|two|three)\\s+(day|days|week|weeks|month|months)\\b").findAll(q).forEach { m ->
            val n = when (val v = m.groupValues[1]) { "a", "one" -> 1; "two" -> 2; "three" -> 3; else -> v.toInt() }
            val d = when {
                m.groupValues[2].startsWith("day") -> t.plusDays(n.toLong())
                m.groupValues[2].startsWith("week") -> t.plusWeeks(n.toLong())
                else -> t.plusMonths(n.toLong())
            }
            add(m.value, d)
        }
        Regex("\\b(\\d{1,3})\\s+days?\\s+from\\s+(?:now|today)\\b").findAll(q).forEach { add(it.value, t.plusDays(it.groupValues[1].toLong())) }
        Regex("\\bnext week\\b").find(q)?.let { add(it.value, t.plusWeeks(1)) }
        Regex("\\bnext month\\b").find(q)?.let { add(it.value, t.plusMonths(1)) }
        Regex("\\bend of (?:the |this )?month\\b|\\bmonth[- ]end\\b").find(q)?.let { add(it.value, t.with(TemporalAdjusters.lastDayOfMonth())) }
        Regex("\\bend of next month\\b").find(q)?.let { add(it.value, t.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth())) }

        // Weekdays: "friday", "this friday", "next friday", "on fri" -> the coming one (a week ahead if today is that day).
        Regex("\\b(?:(next|this|coming|on)\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun)\\b").findAll(q).forEach { m ->
            val dow = weekdays[m.groupValues[2]] ?: return@forEach
            if (m.groupValues[1].isEmpty() && m.groupValues[2].length == 3 && m.groupValues[2] in setOf("mon", "sat", "sun")) return@forEach // too ambiguous as plain words
            add(m.value.trim(), t.with(TemporalAdjusters.next(dow)))
        }

        // Explicit dates: "18 dec", "18th december 2026", "dec 18", "18/12", "18-12-2026", "2026-12-18".
        Regex("\\b(\\d{4})-(\\d{1,2})-(\\d{1,2})\\b").findAll(q).forEach { m ->
            runCatching { add(m.value, LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())) }
        }
        Regex("\\b(\\d{1,2})(?:st|nd|rd|th)?\\s+(?:of\\s+)?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?(?:,?\\s+(\\d{4}))?\\b").findAll(q).forEach { m ->
            resolve(t, m.groupValues[1].toInt(), months.indexOf(m.groupValues[2]) + 1, m.groupValues[3])?.let { add(m.value, it) }
        }
        Regex("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?\\b").findAll(q).forEach { m ->
            resolve(t, m.groupValues[2].toInt(), months.indexOf(m.groupValues[1]) + 1, m.groupValues[3])?.let { add(m.value, it) }
        }
        // Numeric dates need a slash ("18/12") or a full date ("18-12-2026") so "2.5%" or "10-12 days" aren't read as dates.
        (Regex("\\b(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?\\b").findAll(q) + Regex("\\b(\\d{1,2})[.-](\\d{1,2})[.-](\\d{2,4})\\b").findAll(q)).forEach { m ->
            val year = m.groupValues[3].let { if (it.length == 2) "20$it" else it }
            resolve(t, m.groupValues[1].toInt(), m.groupValues[2].toInt(), year)?.let { add(m.value, it) }
        }
        return out.map { (day, phrase) -> DateRef(phrase, day) }.sortedBy { it.day }
    }

    /** A day/month without a year means the next such date (this year, or next year if it has passed). */
    private fun resolve(today: LocalDate, day: Int, month: Int, year: String): LocalDate? = runCatching {
        if (year.isNotEmpty()) return@runCatching LocalDate.of(year.toInt(), month, day)
        val thisYear = LocalDate.of(today.year, month, day)
        if (thisYear.isBefore(today.minusDays(31))) thisYear.plusYears(1) else thisYear
    }.getOrNull()

    data class Hypothetical(val amount: Long, val days: Int)

    /** "If I lend ₹2,000 for 20 days" / "give 500 for 2 weeks" / "₹5000 for a month". */
    fun hypothetical(question: String): Hypothetical? {
        val q = question.lowercase().replace(",", "")
        val m = Regex("(?:lend|give|loan|borrow)[^\\d₹]{0,25}(?:₹|rs\\.?|inr)?\\s*(\\d{2,7})[^\\d]{0,25}?(?:for|over)\\s+(a|one|\\d{1,3})\\s*(day|days|week|weeks|month|months)").find(q)
            ?: Regex("(?:₹|rs\\.?|inr)\\s*(\\d{2,7})[^\\d]{0,10}?(?:for|over)\\s+(a|one|\\d{1,3})\\s*(day|days|week|weeks|month|months)").find(q)
            ?: return null
        val n = m.groupValues[2].let { if (it == "a" || it == "one") 1 else it.toInt() }
        val days = when {
            m.groupValues[3].startsWith("day") -> n
            m.groupValues[3].startsWith("week") -> n * 7
            else -> n * 30
        }
        return Hypothetical(m.groupValues[1].toLong(), days.coerceIn(1, 3650))
    }

    /** The facts block appended to the user's question, or null when nothing needed calculating. */
    fun build(question: String, loans: List<LoanView>, policy: InterestPolicy, today: Long): String? {
        val lines = mutableListOf<String>()
        val dates = dates(question, today).filter { it.day >= today - 366 }
        dates.forEach { lines += "\"${it.phrase}\" = ${dayToDate(it.day).format(pretty)}." }

        val people = Mentions.borrowers(question, loans)
        val future = dates.filter { it.day != today }
        for (b in people) {
            val open = loans.filter { it.borrower.id == b.id && it.outstanding }
            if (open.isEmpty()) {
                lines += "${b.name} has no open loans right now."
                continue
            }
            for (v in open) {
                lines += settle(v, today, today, "today")
                future.forEach { d -> if (d.day >= v.loan.startDay) lines += settle(v, d.day, today, null) }
            }
        }
        if (people.isEmpty() && future.isNotEmpty()) {
            val open = loans.filter { it.outstanding }
            future.forEach { d ->
                val total = open.filter { d.day >= it.loan.startDay }.sumOf { InterestEngine.summarize(it.loan, it.events, d.day).totalDue }
                val dueBy = open.filter { it.loan.dueDay <= d.day && it.loan.dueDay >= today }
                lines += "If every open loan were settled on ${dayToDate(d.day).format(pretty)}: ${total.rupees()} in total." +
                    if (dueBy.isNotEmpty()) " Due between today and then: " + dueBy.joinToString(", ") { "#${it.loan.id} ${it.borrower.name}" } + "." else ""
            }
        }
        hypothetical(question)?.let { h ->
            val r = policy.resolve(h.amount)
            val s = InterestEngine.quote(policy, h.amount, h.days, today)
            lines += "A new loan of ${h.amount.rupees()} for ${h.days} days at ${InterestEngine.describe(r.mode, r.rate, r.periodDays, 0)}: " +
                "interest ${s.interestDue.rupees()}, total to repay ${s.totalDue.rupees()} on ${dayToDate(today + h.days).format(pretty)}."
        }
        if (lines.isEmpty()) return null
        return "[Calculated by PawnBook for this question. Use these exact numbers and dates; don't recalculate them.]\n" + lines.joinToString("\n") { "- $it" }
    }

    private fun settle(v: LoanView, day: Long, today: Long, label: String?): String {
        val s = InterestEngine.summarize(v.loan, v.events, day)
        val parts = buildString {
            append("principal ${s.principalOutstanding.rupees()} + interest ${s.interestOnlyDue.rupees()}")
            if (s.penalty > 0) append(" + late charges ${s.penalty.rupees()}")
        }
        val whenText = label ?: if (day >= today) "on ${dayToDate(day).format(pretty)} (if nothing more is paid)"
        else "on ${dayToDate(day).format(pretty)} (as it stood then)"
        return "Loan #${v.loan.id} ${v.borrower.name} — to settle $whenText: $parts = ${s.totalDue.rupees()}."
    }
}
