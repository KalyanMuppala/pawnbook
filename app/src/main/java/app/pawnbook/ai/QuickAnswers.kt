package app.pawnbook.ai

import app.pawnbook.data.Borrower
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.Analytics
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.util.fmtDay
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees

/** Questions answered instantly on the phone: no AI, no internet, always exact. */
enum class QuickKind(val label: String) {
    SUMMARY("Overall summary"),
    OVERDUE("Who's overdue?"),
    WEEK("Due this week"),
    EARNINGS("What have I earned?"),
    DEVICES("Devices I'm holding"),
    TOP("Top borrowers"),
}

enum class RowTone { NEUTRAL, GOOD, WARN, BAD }

data class QuickAnswer(val headline: String, val rows: List<Row> = emptyList(), val footnote: String? = null) {
    data class Row(
        val title: String,
        val detail: String = "",
        val value: String? = null,
        val loanId: Long? = null,
        val borrowerId: Long? = null,
        val tone: RowTone = RowTone.NEUTRAL,
    )
}

object QuickAnswers {

    fun answer(kind: QuickKind, loans: List<LoanView>, today: Long): QuickAnswer {
        if (loans.isEmpty()) return QuickAnswer("You haven't recorded any loans yet. Tap “New loan” to add your first one.")
        val open = loans.filter { it.outstanding }
        return when (kind) {
            QuickKind.SUMMARY -> {
                val t = Analytics.totals(loans, today)
                QuickAnswer(
                    headline = if (t.openCount == 0) "Everything is settled — no money is out right now."
                    else "${t.toCollect.rupees()} to collect across ${t.openCount} open loan${if (t.openCount == 1) "" else "s"}.",
                    rows = listOf(
                        QuickAnswer.Row("Principal out", value = t.principalOut.rupees()),
                        QuickAnswer.Row("Interest & late charges pending", value = t.interestPending.rupees()),
                        QuickAnswer.Row("Overdue", "${t.overdueCount} loan${if (t.overdueCount == 1) "" else "s"}", t.overdueAmount.rupees(), tone = if (t.overdueCount > 0) RowTone.BAD else RowTone.GOOD),
                        QuickAnswer.Row("Due in the next 7 days", "${t.dueWeekCount} loan${if (t.dueWeekCount == 1) "" else "s"}", t.dueWeekAmount.rupees(), tone = if (t.dueWeekCount > 0) RowTone.WARN else RowTone.NEUTRAL),
                        QuickAnswer.Row("Earned this month", value = t.earnedThisMonth.rupees(), tone = RowTone.GOOD),
                        QuickAnswer.Row("Earned all time", value = t.earnedAllTime.rupees(), tone = RowTone.GOOD),
                        QuickAnswer.Row("Devices held", value = "${t.devicesHeld}"),
                    ),
                )
            }

            QuickKind.OVERDUE -> {
                val list = open.filter { it.summary.status == DisplayStatus.OVERDUE }.sortedBy { it.summary.daysToDue }
                if (list.isEmpty()) QuickAnswer("Nobody is overdue right now. 🎉")
                else QuickAnswer(
                    headline = "${list.size} loan${if (list.size == 1) " is" else "s are"} overdue — ${list.sumOf { it.summary.totalDue }.rupees()} to collect.",
                    rows = list.map { v ->
                        QuickAnswer.Row(
                            v.borrower.name,
                            "${relativeDue(v.summary.daysToDue)}${v.collateral?.let { " · ${it.title}" }.orEmpty()}",
                            v.summary.totalDue.rupees(), loanId = v.loan.id, tone = RowTone.BAD,
                        )
                    },
                    footnote = "Open a loan to send a reminder in one tap.",
                )
            }

            QuickKind.WEEK -> {
                val list = open.filter { it.summary.status != DisplayStatus.OVERDUE && it.summary.daysToDue in 0..7 }.sortedBy { it.summary.daysToDue }
                if (list.isEmpty()) QuickAnswer("Nothing is due in the next 7 days.")
                else QuickAnswer(
                    headline = "${list.sumOf { it.summary.totalDue }.rupees()} is due in the next 7 days.",
                    rows = list.map { v ->
                        QuickAnswer.Row(
                            v.borrower.name, "due ${relativeDue(v.summary.daysToDue)} (${v.loan.dueDay.fmtDay()})",
                            v.summary.totalDue.rupees(), loanId = v.loan.id, tone = RowTone.WARN,
                        )
                    },
                )
            }

            QuickKind.EARNINGS -> {
                val t = Analytics.totals(loans, today)
                val months = Analytics.byMonth(loans, today, 6).reversed()
                QuickAnswer(
                    headline = "You've earned ${t.earnedAllTime.rupees()} in interest so far.",
                    rows = months.map { m ->
                        QuickAnswer.Row(
                            m.month.month.name.lowercase().replaceFirstChar(Char::uppercase) + " " + m.month.year,
                            if (m.lent > 0) "lent ${m.lent.rupees()}" else "",
                            m.earned.rupees(), tone = if (m.earned > 0) RowTone.GOOD else RowTone.NEUTRAL,
                        )
                    },
                    footnote = "Another ${t.interestPending.rupees()} of interest and late charges is still to come from open loans.",
                )
            }

            QuickKind.DEVICES -> {
                val list = open.filter { it.collateral != null }.sortedBy { it.summary.daysToDue }
                if (list.isEmpty()) QuickAnswer("You're not holding any devices right now.")
                else QuickAnswer(
                    headline = "You're holding ${list.size} device${if (list.size == 1) "" else "s"}.",
                    rows = list.map { v ->
                        val c = v.collateral!!
                        QuickAnswer.Row(
                            c.title,
                            "from ${v.borrower.name}" + (if (c.storageLocation.isNotBlank()) " · kept at ${c.storageLocation}" else ""),
                            if (c.estimatedValue > 0) "worth ${c.estimatedValue.rupees()}" else null,
                            loanId = v.loan.id,
                            tone = if (v.summary.status == DisplayStatus.OVERDUE) RowTone.BAD else RowTone.NEUTRAL,
                        )
                    },
                )
            }

            QuickKind.TOP -> {
                val people = loans.groupBy { it.borrower.id }.values.sortedByDescending { l -> l.sumOf { it.summary.totalLent } }.take(8)
                QuickAnswer(
                    headline = "Your top borrowers by amount borrowed.",
                    rows = people.map { list ->
                        val b = list.first().borrower
                        val onTime = Analytics.onTimeRate(list)
                        QuickAnswer.Row(
                            b.name,
                            "${list.size} loan${if (list.size == 1) "" else "s"}" + (onTime?.let { " · $it% on time" } ?: "") +
                                (if (list.any { it.loan.status == LoanStatus.DEFAULTED }) " · defaulted before" else ""),
                            list.sumOf { it.summary.totalLent }.rupees(), borrowerId = b.id,
                            tone = when {
                                list.any { it.loan.status == LoanStatus.DEFAULTED } -> RowTone.BAD
                                onTime != null && onTime >= 80 -> RowTone.GOOD
                                else -> RowTone.NEUTRAL
                            },
                        )
                    },
                )
            }
        }
    }

    /** Everything about one person: used when the AI is off and the question names someone. */
    fun person(b: Borrower, loans: List<LoanView>): QuickAnswer {
        val mine = loans.filter { it.borrower.id == b.id }.sortedByDescending { it.loan.startDay }
        val open = mine.filter { it.outstanding }
        return QuickAnswer(
            headline = if (open.isEmpty()) "${b.name} has no open loans." else "${b.name} owes ${open.sumOf { it.summary.totalDue }.rupees()} today.",
            rows = mine.map { v ->
                QuickAnswer.Row(
                    "Loan #${v.loan.id} · ${v.summary.totalLent.rupees()}",
                    if (v.outstanding) "due ${v.loan.dueDay.fmtDay()} · ${relativeDue(v.summary.daysToDue)}"
                    else "settled ${(v.loan.closedDay ?: v.loan.dueDay).fmtDay()}",
                    if (v.outstanding) v.summary.totalDue.rupees() else "earned ${v.summary.earned.rupees()}",
                    loanId = v.loan.id,
                    tone = when (v.summary.status) {
                        DisplayStatus.OVERDUE, DisplayStatus.DEFAULTED -> RowTone.BAD
                        DisplayStatus.DUE_SOON -> RowTone.WARN
                        DisplayStatus.CLOSED -> RowTone.GOOD
                        else -> RowTone.NEUTRAL
                    },
                )
            },
        )
    }
}

data class Link(val label: String, val loanId: Long? = null, val borrowerId: Long? = null)

/** Finds borrowers and loans mentioned in a question or an answer. */
object Mentions {
    fun borrowers(text: String, loans: List<LoanView>): List<Borrower> {
        val people = loans.map { it.borrower }.distinctBy { it.id }
        val hay = " " + text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ") + " "
        val firstNames = people.groupingBy { it.firstName.lowercase() }.eachCount()
        return people.filter { b ->
            val full = b.name.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
            val first = b.firstName.lowercase()
            (full.length >= 3 && hay.contains(" $full ")) || (first.length >= 3 && firstNames[first] == 1 && hay.contains(" $first "))
        }
    }

    fun links(text: String, loans: List<LoanView>): List<Link> {
        val out = linkedMapOf<String, Link>()
        Regex("#(\\d+)").findAll(text).mapNotNull { it.groupValues[1].toLongOrNull() }.distinct().forEach { id ->
            loans.firstOrNull { it.loan.id == id }?.let { out["l$id"] = Link("Loan #$id · ${it.borrower.firstName}", loanId = id) }
        }
        borrowers(text, loans).forEach { b ->
            if (out.values.any { l -> l.loanId != null && loans.any { it.loan.id == l.loanId && it.borrower.id == b.id } }) return@forEach
            val open = loans.filter { it.borrower.id == b.id && it.outstanding }
            out["b${b.id}"] = if (open.size == 1) Link("${b.name}'s loan", loanId = open.first().loan.id) else Link(b.name, borrowerId = b.id)
        }
        return out.values.take(4)
    }
}

object AskSuggestions {
    fun forData(loans: List<LoanView>): List<String> {
        val open = loans.filter { it.outstanding }
        val focus = open.minByOrNull { it.summary.daysToDue }
        return buildList {
            focus?.let { add("How much will ${it.borrower.firstName} owe next Friday?") }
            add("Who should I follow up with today?")
            add("If I lend ₹2,000 for 20 days, how much interest will I earn?")
            if (loans.any { it.loan.status == LoanStatus.CLOSED }) add("Who always pays on time?")
            add("How much did I earn last month?")
        }
    }
}
