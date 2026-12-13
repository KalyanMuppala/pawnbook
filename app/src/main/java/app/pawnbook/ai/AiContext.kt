package app.pawnbook.ai

import app.pawnbook.data.AppSettings
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.Analytics
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.util.dayToDate
import app.pawnbook.util.fmtDay
import app.pawnbook.util.rupees
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Turns the ledger into a compact, pre-computed briefing for the model.
 * Every number is calculated here by the interest engine, so even a small model only has to read, not do maths.
 *
 * Never included: phone numbers, emails, IMEI/serial numbers, roll numbers, guardian details, photos.
 */
object AiContext {
    private const val MAX_OPEN = 60
    private const val MAX_CLOSED = 30
    private val longDate = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.ENGLISH)
    private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    fun systemPrompt(loans: List<LoanView>, settings: AppSettings, today: Long): String = buildString {
        val lender = settings.lenderName.ifBlank { "the user" }
        appendLine("You are the assistant inside PawnBook, a private lending ledger app. $lender lends money to friends (mostly college hostel mates) and usually keeps a device as security until it is repaid with interest.")
        appendLine()
        appendLine("How to answer:")
        appendLine("- Use only the DATA below. If the answer isn't there, say you don't have that information. Never invent people, loans or amounts.")
        appendLine("- Start with the direct answer in one short sentence (an amount, a name or a date). Then add up to 4 short bullet points only if they help.")
        appendLine("- Write amounts like ₹12,500 and dates like 13 Dec 2026. Plain text only: no tables, no headings.")
        appendLine("- Don't calculate interest or dates yourself. If the question comes with a block \"Calculated by PawnBook\", answer with exactly those numbers and dates. Otherwise, for an amount on another date or a loan that doesn't exist yet, call a tool.")
        appendLine("- Refer to loans by number (#3) the first time you mention them.")
        appendLine("- Be friendly and practical. Never suggest threats, shaming or harassment.")
        appendLine()
        appendLine("Today is ${dayToDate(today).format(longDate)}.")
        appendLine("Next 7 days: " + (1..7).joinToString(", ") { dayToDate(today + it).format(shortDay) } + ".")
        appendLine()
        appendLine("DATA")
        append(data(loans, settings, today))
    }

    fun data(loans: List<LoanView>, settings: AppSettings, today: Long): String = buildString {
        val t = Analytics.totals(loans, today)
        appendLine(
            "Summary: ${t.openCount} open loan${plural(t.openCount)}; principal out ${t.principalOut.rupees()}; " +
                "to collect today ${t.toCollect.rupees()} (interest and late charges ${t.interestPending.rupees()}); " +
                "overdue ${t.overdueAmount.rupees()} in ${t.overdueCount} loan${plural(t.overdueCount)}; " +
                "due in the next 7 days ${t.dueWeekAmount.rupees()} in ${t.dueWeekCount} loan${plural(t.dueWeekCount)}; " +
                "devices held ${t.devicesHeld}; closed loans ${t.closedCount}.",
        )
        val months = Analytics.byMonth(loans, today, 6)
        appendLine(
            "Interest earned (received): all time ${t.earnedAllTime.rupees()}; by month: " +
                months.joinToString(", ") { "${it.month.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)} ${it.month.year} ${it.earned.rupees()}" } + ".",
        )
        val p = settings.policy
        appendLine(
            "Rules for new loans: below ${p.threshold.rupees()} → " +
                (if (p.smallLoanFlatPerDay) "₹${num(p.smallLoanRate)} flat per day" else "₹${num(p.smallLoanRate)} per ₹100 per day") +
                "; ${p.threshold.rupees()} and above → ₹${num(p.largeLoanRate)} per ₹100 every ${if (p.periodDays == 30) "month" else "${p.periodDays} days"}" +
                (if (p.roundUpPeriods) " (part of a period counts as a full period)" else "") +
                (if (p.defaultPenaltyPerDay > 0) "; late charge ${p.defaultPenaltyPerDay.rupees()}/day after the due date" else "") + ".",
        )

        val open = loans.filter { it.outstanding }.sortedBy { it.summary.daysToDue }
        appendLine()
        appendLine("Open loans (${open.size}):")
        if (open.isEmpty()) appendLine("none")
        open.take(MAX_OPEN).forEach { appendLine(openLine(it)) }
        if (open.size > MAX_OPEN) appendLine("…and ${open.size - MAX_OPEN} more open loans (not listed).")

        val closed = loans.filter { it.loan.status == LoanStatus.CLOSED }.sortedByDescending { it.loan.closedDay ?: 0 }
        if (closed.isNotEmpty()) {
            appendLine()
            appendLine("Closed loans (latest ${minOf(closed.size, MAX_CLOSED)} of ${closed.size}):")
            closed.take(MAX_CLOSED).forEach { v ->
                val s = v.summary
                val onTime = (v.loan.closedDay ?: Long.MAX_VALUE) <= v.loan.dueDay
                appendLine(
                    "#${v.loan.id} ${v.borrower.name}: lent ${s.totalLent.rupees()} on ${v.loan.startDay.fmtDay()}, " +
                        "settled ${(v.loan.closedDay ?: v.loan.dueDay).fmtDay()} (${if (onTime) "on time" else "late"}), " +
                        "received ${s.totalPaid.rupees()}, earned ${s.earned.rupees()}" + (v.collateral?.let { "; device ${it.title} returned" } ?: "") + ".",
                )
            }
        }

        val people = loans.groupBy { it.borrower.id }
        if (people.isNotEmpty()) {
            appendLine()
            appendLine("People:")
            people.values.sortedByDescending { list -> list.sumOf { it.summary.totalLent } }.forEach { list ->
                val b = list.first().borrower
                val onTime = Analytics.onTimeRate(list)
                val where = listOf(b.branch, b.year.takeIf { it.isNotBlank() }?.let { "$it yr" }, b.section.takeIf { it.isNotBlank() }?.let { "sec $it" }, b.hostel, b.room.takeIf { it.isNotBlank() }?.let { "room $it" })
                    .filterNotNull().filter { it.isNotBlank() }.joinToString(", ")
                appendLine(
                    "${b.name}${if (where.isNotBlank()) " ($where)" else ""}: ${list.size} loan${plural(list.size)}, " +
                        "${list.count { it.outstanding }} open, borrowed ${list.sumOf { it.summary.totalLent }.rupees()} in total, " +
                        "interest paid ${list.sumOf { it.summary.earned }.rupees()}" +
                        (onTime?.let { ", repaid on time $it% of closed loans" } ?: "") +
                        (if (list.any { it.loan.status == LoanStatus.DEFAULTED }) ", has a defaulted loan" else "") + ".",
                )
            }
        }
    }

    private fun openLine(v: LoanView): String {
        val s = v.summary
        val l = v.loan
        val status = when (s.status) {
            DisplayStatus.OVERDUE -> "OVERDUE by ${-s.daysToDue} day${plural(-s.daysToDue)}"
            DisplayStatus.DEFAULTED -> "DEFAULTED (marked as not repaying)"
            else -> when (s.daysToDue) {
                0 -> "due TODAY"
                1 -> "due tomorrow"
                else -> "due in ${s.daysToDue} days"
            }
        }
        val payments = v.events.filter { it.type == app.pawnbook.data.EventType.PAYMENT }.sortedBy { it.day }
        val paid = if (payments.isEmpty()) "nothing paid yet" else
            "paid ${s.totalPaid.rupees()} so far in ${payments.size} payment${plural(payments.size)} (" +
                payments.takeLast(3).joinToString(", ") { "${it.amount.rupees()} on ${it.day.fmtDay()}" } + ")"
        val breakdown = buildString {
            append("principal ${s.principalOutstanding.rupees()} + interest ${s.interestOnlyDue.rupees()}")
            if (s.penalty > 0) append(" + late charges ${s.penalty.rupees()}")
        }
        val rate = InterestEngine.describeRate(l) + if (l.penaltyPerDay > 0) ", late charge ${l.penaltyPerDay.rupees()}/day" else ""
        val device = v.collateral?.let { c ->
            " · holding ${c.title} (${c.category.lowercase()}" + (if (c.estimatedValue > 0) ", worth about ${c.estimatedValue.rupees()}" else "") +
                (if (c.storageLocation.isNotBlank()) ", kept at ${c.storageLocation}" else "") + ")"
        } ?: " · no device held"
        val notes = l.notes.takeIf { it.isNotBlank() }?.let { " · note: \"${redact(it).take(120)}\"" }.orEmpty()
        return "#${l.id} ${v.borrower.name} · $status · lent ${s.totalLent.rupees()} on ${l.startDay.fmtDay()}, due ${l.dueDay.fmtDay()} · " +
            "$rate · $paid · to collect today ${s.totalDue.rupees()} = $breakdown$device$notes"
    }

    /** Hides anything that looks like a phone number or IMEI typed into a note. */
    fun redact(text: String): String = text.replace(Regex("\\+?\\d[\\d\\s-]{7,}\\d"), "[number]")

    private fun plural(n: Int) = if (n == 1) "" else "s"
    private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
}
