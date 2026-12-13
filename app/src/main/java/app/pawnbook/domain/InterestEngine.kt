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

/** How one payment was split. All amounts in whole rupees. */
data class PaymentAllocation(
    val eventId: Long,
    val day: Long,
    val amount: Long,
    val toLateFee: Long,
    val toInterest: Long,
    val toPrincipal: Long,
    /** Paid beyond everything owed at that moment. */
    val excess: Long,
) {
    val income: Long get() = toLateFee + toInterest
}

/** A computed snapshot of where a loan stands on a given day. All amounts in whole rupees. */
data class LoanSummary(
    val principalOutstanding: Long,
    /** Interest accrued over the life of the loan (late charges not included). */
    val interestAccrued: Long,
    val interestPaid: Long,
    /** Late charges still unpaid. */
    val penalty: Long,
    val penaltyPaid: Long,
    /** Interest + late charges still unpaid. */
    val interestDue: Long,
    /** Principal + interest + late charges still unpaid: what he must pay to get the device back today. */
    val totalDue: Long,
    val totalPaid: Long,
    val totalLent: Long,
    val daysElapsed: Int,
    /** Positive = days left, negative = days overdue. */
    val daysToDue: Int,
    val status: DisplayStatus,
    val allocations: List<PaymentAllocation> = emptyList(),
) {
    /** Income received from this loan: interest + late charges. */
    val earned: Long get() = interestPaid + penaltyPaid

    /** Unpaid interest without late charges. */
    val interestOnlyDue: Long get() = (interestDue - penalty).coerceAtLeast(0)

    /** Share of everything owed over the loan's life that has been paid, 0..1. */
    val repaidFraction: Float
        get() = if (totalPaid + totalDue <= 0) 0f else (totalPaid.toFloat() / (totalPaid + totalDue)).coerceIn(0f, 1f)
}

/**
 * Pure, deterministic interest calculator. No Android dependencies, so it is fully unit-tested.
 *
 * Model: simple interest on the outstanding principal (never compounding).
 *  - Payments clear late charges first, then accrued interest, then principal.
 *  - Top-ups raise the principal from that day on.
 *  - In PERIOD mode with [Loan.roundUpPeriods], every observation (payment / today) is rounded up
 *    to the end of the current period, so a part-period counts as a full period.
 *    A payment made mid-period therefore reduces the principal from the *next* period.
 *  - At least one day / one period is always charged once the loan exists.
 *  - Late charges accrue per actual day after the (possibly extended) due date, only while principal is
 *    outstanding. Late charges still unpaid when a loan is closed are treated as waived.
 */
object InterestEngine {

    fun summarize(loan: Loan, events: List<LoanEvent>, asOfDay: Long): LoanSummary {
        val closed = loan.status == LoanStatus.CLOSED
        val endDay = (if (closed && loan.closedDay != null) loan.closedDay else asOfDay).coerceAtLeast(loan.startDay)

        var principal = loan.principal
        var totalLent = loan.principal
        var interestOwed = if (loan.interestMode == InterestMode.FIXED) loan.fixedInterest.toDouble() else 0.0
        var interestAccrued = interestOwed
        var interestPaid = 0L
        var penaltyOwed = 0L
        var penaltyPaid = 0L
        var totalPaid = 0L
        var cursor = loan.startDay // interest counted up to here (an "effective" day)
        var penaltyCursor = loan.dueDay // late charges counted up to here (an actual day)
        val allocations = mutableListOf<PaymentAllocation>()

        fun accruePenalty(toDay: Long) {
            if (toDay <= penaltyCursor) return
            if (loan.penaltyPerDay > 0 && principal > 0) penaltyOwed += (toDay - penaltyCursor) * loan.penaltyPerDay
            penaltyCursor = toDay
        }

        val relevant = events
            .filter { it.type in COUNTED && it.day <= endDay }
            .sortedWith(compareBy({ it.day }, { it.id }))

        for (e in relevant) {
            val eff = effectiveDay(loan, e.day, minOne = e.type != EventType.TOPUP)
            val accr = accrue(loan, principal, max(0L, eff - cursor))
            interestOwed += accr
            interestAccrued += accr
            cursor = max(cursor, eff)
            accruePenalty(e.day)

            when (e.type) {
                EventType.PAYMENT -> {
                    totalPaid += e.amount
                    var left = e.amount
                    val toLate = min(max(0L, penaltyOwed), left)
                    penaltyOwed -= toLate; penaltyPaid += toLate; left -= toLate
                    val toInterest = min(max(0L, interestOwed.roundToLong()), left)
                    interestOwed -= toInterest; interestPaid += toInterest; left -= toInterest
                    val toPrincipal = min(principal, left)
                    principal -= toPrincipal; left -= toPrincipal
                    allocations += PaymentAllocation(e.id, e.day, e.amount, toLate, toInterest, toPrincipal, left)
                }
                EventType.TOPUP -> {
                    principal += e.amount
                    totalLent += e.amount
                }
                // Hand edits. Owed can go below zero: the credit then absorbs interest that accrues later.
                EventType.INTEREST_ADJUST -> { interestOwed += e.amount; interestAccrued += e.amount }
                EventType.LATE_ADJUST -> penaltyOwed += e.amount
                else -> Unit
            }
        }

        // Final stretch up to today (or the closing day).
        val effEnd = effectiveDay(loan, endDay, minOne = true)
        val tail = accrue(loan, principal, max(0L, effEnd - cursor))
        interestOwed += tail
        interestAccrued += tail
        if (!closed) accruePenalty(endDay)

        val interestOutstanding = max(0L, interestOwed.roundToLong())
        val penaltyDue = if (closed) 0L else max(0L, penaltyOwed)
        val interestDue = if (closed) 0L else interestOutstanding + penaltyDue
        val totalDue = if (closed) 0L else principal + interestDue

        val daysToDue = (loan.dueDay - asOfDay).toInt()
        val status = when (loan.status) {
            LoanStatus.CLOSED -> DisplayStatus.CLOSED
            LoanStatus.DEFAULTED -> DisplayStatus.DEFAULTED
            LoanStatus.ACTIVE -> when {
                // Paid up but not closed yet (device still to hand back): not overdue.
                totalDue <= 0 -> DisplayStatus.ACTIVE
                daysToDue < 0 -> DisplayStatus.OVERDUE
                daysToDue <= 3 -> DisplayStatus.DUE_SOON
                else -> DisplayStatus.ACTIVE
            }
        }

        return LoanSummary(
            principalOutstanding = if (closed) 0 else principal,
            interestAccrued = max(0.0, interestAccrued).roundToLong(),
            interestPaid = interestPaid,
            penalty = penaltyDue,
            penaltyPaid = penaltyPaid,
            interestDue = interestDue,
            totalDue = totalDue,
            totalPaid = totalPaid,
            totalLent = totalLent,
            daysElapsed = (endDay - loan.startDay).toInt(),
            daysToDue = daysToDue,
            status = status,
            allocations = allocations,
        )
    }

    private val COUNTED = setOf(EventType.PAYMENT, EventType.TOPUP, EventType.INTEREST_ADJUST, EventType.LATE_ADJUST)

    /** What a hypothetical loan of [amount] for [days] costs under [policy]. */
    fun quote(policy: InterestPolicy, amount: Long, days: Int, startDay: Long): LoanSummary {
        val r = policy.resolve(amount)
        val draft = Loan(
            borrowerId = 0, principal = amount, startDay = startDay, dueDay = startDay + days,
            interestMode = r.mode, rate = r.rate, periodDays = r.periodDays, roundUpPeriods = r.roundUp,
        )
        return summarize(draft, emptyList(), startDay + days)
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

    /** Human-readable description of a loan's rate, e.g. "₹10 per ₹100 every month". */
    fun describeRate(loan: Loan): String = describe(loan.interestMode, loan.rate, loan.periodDays, loan.fixedInterest)

    fun describe(mode: InterestMode, rate: Double, periodDays: Int, fixed: Long): String = when (mode) {
        InterestMode.DAILY_PER_100 -> "₹${num(rate)} per ₹100 per day"
        InterestMode.DAILY_FLAT -> "₹${num(rate)} flat per day"
        InterestMode.PERIOD_PER_100 -> "₹${num(rate)} per ₹100 every ${if (periodDays == 30) "month" else "$periodDays days"}"
        InterestMode.FIXED -> "Fixed ₹$fixed interest"
    }

    private fun num(v: Double) = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')
}
