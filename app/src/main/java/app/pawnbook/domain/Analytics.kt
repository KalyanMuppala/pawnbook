package app.pawnbook.domain

import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.util.dayToDate
import java.time.YearMonth

/** Portfolio-level numbers shared by the dashboard, the AI context and instant answers. */
object Analytics {

    data class Totals(
        val openCount: Int,
        val closedCount: Int,
        val principalOut: Long,
        val interestPending: Long,
        val toCollect: Long,
        val overdueCount: Int,
        val overdueAmount: Long,
        val dueWeekCount: Int,
        val dueWeekAmount: Long,
        val devicesHeld: Int,
        val earnedAllTime: Long,
        val earnedThisMonth: Long,
        val earnedLastMonth: Long,
    )

    data class MonthTotal(val month: YearMonth, val earned: Long, val lent: Long)

    fun totals(loans: List<LoanView>, today: Long): Totals {
        val open = loans.filter { it.outstanding }
        val overdue = open.filter { it.summary.status == DisplayStatus.OVERDUE }
        val week = open.filter { it.summary.status != DisplayStatus.OVERDUE && it.summary.daysToDue in 0..7 }
        val thisMonth = YearMonth.from(dayToDate(today))
        return Totals(
            openCount = open.size,
            closedCount = loans.count { it.loan.status == LoanStatus.CLOSED },
            principalOut = open.sumOf { it.summary.principalOutstanding },
            interestPending = open.sumOf { it.summary.interestDue },
            toCollect = open.sumOf { it.summary.totalDue },
            overdueCount = overdue.size,
            overdueAmount = overdue.sumOf { it.summary.totalDue },
            dueWeekCount = week.size,
            dueWeekAmount = week.sumOf { it.summary.totalDue },
            devicesHeld = open.count { it.collateral != null },
            earnedAllTime = loans.sumOf { it.summary.earned },
            earnedThisMonth = earnedIn(loans, thisMonth),
            earnedLastMonth = earnedIn(loans, thisMonth.minusMonths(1)),
        )
    }

    /** Interest + late charges actually received in [month]. */
    fun earnedIn(loans: List<LoanView>, month: YearMonth): Long =
        loans.sumOf { v -> v.summary.allocations.filter { YearMonth.from(dayToDate(it.day)) == month }.sumOf { it.income } }

    /** The last [months] months, oldest first, including the current one. */
    fun byMonth(loans: List<LoanView>, today: Long, months: Int = 6): List<MonthTotal> {
        val current = YearMonth.from(dayToDate(today))
        return (months - 1 downTo 0).map { back ->
            val m = current.minusMonths(back.toLong())
            val lent = loans.sumOf { v ->
                (if (YearMonth.from(dayToDate(v.loan.startDay)) == m) v.loan.principal else 0L) +
                    v.events.filter { it.type == app.pawnbook.data.EventType.TOPUP && YearMonth.from(dayToDate(it.day)) == m }.sumOf { it.amount }
            }
            MonthTotal(m, earnedIn(loans, m), lent)
        }
    }

    /** Share of a borrower's closed loans settled by the (possibly extended) due date, or null if none closed. */
    fun onTimeRate(loans: List<LoanView>): Int? {
        val closed = loans.filter { it.loan.status == LoanStatus.CLOSED }
        if (closed.isEmpty()) return null
        return closed.count { (it.loan.closedDay ?: Long.MAX_VALUE) <= it.loan.dueDay } * 100 / closed.size
    }
}
