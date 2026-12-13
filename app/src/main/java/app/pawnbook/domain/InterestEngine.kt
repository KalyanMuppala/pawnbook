package app.pawnbook.domain

import app.pawnbook.data.EventType
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class DisplayStatus { ACTIVE, DUE_SOON, OVERDUE, CLOSED, DEFAULTED }

/** A computed snapshot of where a loan stands on a given day. All amounts in whole rupees. */
data class LoanSummary(
    val principalOutstanding: Long,
    val interestAccrued: Long,
    val interestPaid: Long,
    val penalty: Long,
    /** Interest + penalty still unpaid. */
    val interestDue: Long,
    /** Principal + interest + penalty still unpaid: what he must pay to get the device back today. */
    val totalDue: Long,
    val totalPaid: Long,
    val totalLent: Long,
    val daysElapsed: Int,
    /** Positive = days left, negative = days overdue. */
    val daysToDue: Int,
    val status: DisplayStatus,
)

/**
 * Pure, deterministic interest calculator. No Android dependencies, so it is fully unit-tested.
 *
 * Model: simple interest on the outstanding principal (never compounding).
 *  - Payments clear accrued interest first, then principal.
 *  - Top-ups raise the principal from that day on.
 *  - In PERIOD mode with [Loan.roundUpPeriods], every observation (payment / today) is rounded up
 *    to the end of the current period, so a part-period counts as a full period.
 *    A payment made mid-period therefore reduces the principal from the *next* period.
 *  - At least one day / one period is always charged once the loan exists.
 */
object InterestEngine {

    fun summarize(loan: Loan, events: List<LoanEvent>, asOfDay: Long): LoanSummary {
        val endDay = when {
            loan.status == LoanStatus.CLOSED && loan.closedDay != null -> loan.closedDay
            else -> asOfDay
        }.coerceAtLeast(loan.startDay)

        var principal = loan.principal
        var totalLent = loan.principal
        var interestOwed = if (loan.interestMode == InterestMode.FIXED) loan.fixedInterest.toDouble() else 0.0
        var accruedTotal = interestOwed
        var interestPaid = 0L
        var totalPaid = 0L
        var cursor = loan.startDay

        val relevant = events
            .filter { (it.type == EventType.PAYMENT || it.type == EventType.TOPUP) && it.day <= endDay }
            .sortedWith(compareBy({ it.day }, { it.id }))

        for (e in relevant) {
            val eff = effectiveDay(loan, e.day, minOne = e.type == EventType.PAYMENT)
            val d = max(0L, eff - cursor)
            val accr = accrue(loan, principal, d)
            interestOwed += accr
            accruedTotal += accr
            cursor = max(cursor, eff)

            when (e.type) {
                EventType.PAYMENT -> {
                    totalPaid += e.amount
                    val toInterest = min(interestOwed.roundToLong(), e.amount)
                    interestOwed -= toInterest
                    interestPaid += toInterest
                    val toPrincipal = min(e.amount - toInterest, principal)
                    principal -= toPrincipal
                }
                EventType.TOPUP -> {
                    principal += e.amount
                    totalLent += e.amount
                }
                else -> Unit
            }
        }

        // Final stretch up to today (or the closing day).
        val effEnd = effectiveDay(loan, endDay, minOne = true)
        val tail = max(0L, effEnd - cursor)
        val tailAccr = accrue(loan, principal, tail)
        interestOwed += tailAccr
        accruedTotal += tailAccr

        val isOpen = loan.status == LoanStatus.ACTIVE
        val overdueDays = max(0L, endDay - loan.dueDay)
        val penalty = if (isOpen || loan.status == LoanStatus.DEFAULTED) overdueDays * loan.penaltyPerDay else 0L

        val interestOutstanding = max(0L, interestOwed.roundToLong())
        val interestDue = interestOutstanding + penalty
        val totalDue = if (loan.status == LoanStatus.CLOSED) 0L else principal + interestDue

        val daysToDue = (loan.dueDay - asOfDay).toInt()
        val status = when (loan.status) {
            LoanStatus.CLOSED -> DisplayStatus.CLOSED
            LoanStatus.DEFAULTED -> DisplayStatus.DEFAULTED
            LoanStatus.ACTIVE -> when {
                daysToDue < 0 -> DisplayStatus.OVERDUE
                daysToDue <= 3 -> DisplayStatus.DUE_SOON
                else -> DisplayStatus.ACTIVE
            }
        }

        return LoanSummary(
            principalOutstanding = if (loan.status == LoanStatus.CLOSED) 0 else principal,
            interestAccrued = accruedTotal.roundToLong() + penalty,
            interestPaid = interestPaid,
            penalty = penalty,
            interestDue = if (loan.status == LoanStatus.CLOSED) 0 else interestDue,
            totalDue = totalDue,
            totalPaid = totalPaid,
            totalLent = totalLent,
            daysElapsed = (endDay - loan.startDay).toInt(),
            daysToDue = daysToDue,
            status = status,
        )
    }

    /** The day interest is counted up to for an observation on [day]. */
    private fun effectiveDay(loan: Loan, day: Long, minOne: Boolean): Long {
        val elapsed = max(0L, day - loan.startDay)
        return when (loan.interestMode) {
            InterestMode.PERIOD_PER_100 -> {
                if (!loan.roundUpPeriods) loan.startDay + max(if (minOne) 1L else 0L, elapsed)
                else {
                    val p = max(1, loan.periodDays)
                    val periods = ceil(elapsed.toDouble() / p).toLong()
                    loan.startDay + max(if (minOne) 1L else 0L, periods) * p
                }
            }
            else -> loan.startDay + max(if (minOne) 1L else 0L, elapsed)
        }
    }

    private fun accrue(loan: Loan, principal: Long, days: Long): Double {
        if (days <= 0 || principal <= 0) return 0.0
        return when (loan.interestMode) {
            InterestMode.DAILY_PER_100 -> principal * loan.rate / 100.0 * days
            InterestMode.DAILY_FLAT -> loan.rate * days
            InterestMode.PERIOD_PER_100 -> principal * loan.rate / 100.0 * days / max(1, loan.periodDays)
            InterestMode.FIXED -> 0.0
        }
    }

    /** Human-readable description of a loan's rate, e.g. "₹10 per ₹100 / 30 days". */
    fun describeRate(loan: Loan): String = describe(loan.interestMode, loan.rate, loan.periodDays, loan.fixedInterest)

    fun describe(mode: InterestMode, rate: Double, periodDays: Int, fixed: Long): String = when (mode) {
        InterestMode.DAILY_PER_100 -> "₹${num(rate)} per ₹100 per day"
        InterestMode.DAILY_FLAT -> "₹${num(rate)} flat per day"
        InterestMode.PERIOD_PER_100 -> "₹${num(rate)} per ₹100 every ${if (periodDays == 30) "month" else "$periodDays days"}"
        InterestMode.FIXED -> "Fixed ₹$fixed interest"
    }

    private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')
}
