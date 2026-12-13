package app.pawnbook

import app.pawnbook.data.EventType
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class InterestEngineTest {
    private val start = 20_000L

    private fun loan(
        principal: Long,
        mode: InterestMode,
        rate: Double = 0.0,
        period: Int = 30,
        roundUp: Boolean = true,
        fixed: Long = 0,
        penalty: Long = 0,
        due: Long = start + 30,
        status: LoanStatus = LoanStatus.ACTIVE,
        closed: Long? = null,
    ) = Loan(
        id = 1, borrowerId = 1, principal = principal, startDay = start, dueDay = due,
        interestMode = mode, rate = rate, periodDays = period, roundUpPeriods = roundUp,
        fixedInterest = fixed, penaltyPerDay = penalty, status = status, closedDay = closed,
    )

    private fun pay(amount: Long, day: Long, id: Long = 1) = LoanEvent(id = id, loanId = 1, type = EventType.PAYMENT, amount = amount, day = day)
    private fun topup(amount: Long, day: Long, id: Long = 1) = LoanEvent(id = id, loanId = 1, type = EventType.TOPUP, amount = amount, day = day)

    @Test fun smallLoanPerDay() {
        // ₹500 at ₹1 per ₹100 per day for 10 days = 5 * 10 = ₹50
        val s = InterestEngine.summarize(loan(500, InterestMode.DAILY_PER_100, 1.0), emptyList(), start + 10)
        assertEquals(50, s.interestDue)
        assertEquals(550, s.totalDue)
    }

    @Test fun flatPerDay() {
        val s = InterestEngine.summarize(loan(800, InterestMode.DAILY_FLAT, 5.0), emptyList(), start + 7)
        assertEquals(35, s.interestDue)
    }

    @Test fun largeLoanTenPer100PerMonth() {
        // ₹5000 at ₹10 per ₹100 / month, exactly 1 month = ₹500
        val s = InterestEngine.summarize(loan(5000, InterestMode.PERIOD_PER_100, 10.0), emptyList(), start + 30)
        assertEquals(500, s.interestDue)
        assertEquals(5500, s.totalDue)
    }

    @Test fun partMonthRoundsUpToFullMonth() {
        val s = InterestEngine.summarize(loan(5000, InterestMode.PERIOD_PER_100, 10.0), emptyList(), start + 5)
        assertEquals(500, s.interestDue)
        val s2 = InterestEngine.summarize(loan(5000, InterestMode.PERIOD_PER_100, 10.0), emptyList(), start + 31)
        assertEquals(1000, s2.interestDue)
    }

    @Test fun proRataWhenRoundUpOff() {
        val s = InterestEngine.summarize(loan(3000, InterestMode.PERIOD_PER_100, 10.0, roundUp = false), emptyList(), start + 15)
        assertEquals(150, s.interestDue)
    }

    @Test fun minimumOneDayCharged() {
        val s = InterestEngine.summarize(loan(500, InterestMode.DAILY_PER_100, 1.0), emptyList(), start)
        assertEquals(5, s.interestDue)
    }

    @Test fun fixedInterestIgnoresTime() {
        val a = InterestEngine.summarize(loan(10_000, InterestMode.FIXED, fixed = 1000), emptyList(), start + 3)
        val b = InterestEngine.summarize(loan(10_000, InterestMode.FIXED, fixed = 1000), emptyList(), start + 90)
        assertEquals(11_000, a.totalDue)
        assertEquals(11_000, b.totalDue)
    }

    @Test fun paymentClearsInterestBeforePrincipal() {
        // ₹5000, 1 month → ₹500 interest. Pay ₹700: ₹500 interest + ₹200 principal.
        val s = InterestEngine.summarize(
            loan(5000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(700, start + 30)), start + 30,
        )
        assertEquals(500, s.interestPaid)
        assertEquals(4800, s.principalOutstanding)
        assertEquals(0, s.interestDue)
        assertEquals(4800, s.totalDue)
    }

    @Test fun interestOnlyPaymentKeepsPrincipal() {
        val s = InterestEngine.summarize(
            loan(5000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(500, start + 30)), start + 30,
        )
        assertEquals(5000, s.principalOutstanding)
        assertEquals(5000, s.totalDue)
    }

    @Test fun principalReductionAppliesFromNextPeriod() {
        // ₹5000; at day 30 pay ₹2500+₹500 interest → principal 2500; at day 60 interest is 10% of 2500 = 250
        val s = InterestEngine.summarize(
            loan(5000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(3000, start + 30)), start + 60,
        )
        assertEquals(2500, s.principalOutstanding)
        assertEquals(250, s.interestDue)
        assertEquals(2750, s.totalDue)
    }

    @Test fun topUpRaisesPrincipal() {
        val s = InterestEngine.summarize(
            loan(1000, InterestMode.PERIOD_PER_100, 10.0), listOf(topup(1000, start + 30)), start + 60,
        )
        // month 1: 100 on 1000; month 2: 200 on 2000
        assertEquals(2000, s.principalOutstanding)
        assertEquals(300, s.interestDue)
        assertEquals(2000, s.totalLent)
    }

    @Test fun penaltyAfterDueDate() {
        val s = InterestEngine.summarize(
            loan(500, InterestMode.DAILY_PER_100, 1.0, penalty = 10, due = start + 10), emptyList(), start + 15,
        )
        assertEquals(50, s.penalty)
        assertEquals(500 + 75 + 50, s.totalDue)
        assertEquals(DisplayStatus.OVERDUE, s.status)
    }

    @Test fun statusBuckets() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, due = start + 10)
        assertEquals(DisplayStatus.ACTIVE, InterestEngine.summarize(l, emptyList(), start + 2).status)
        assertEquals(DisplayStatus.DUE_SOON, InterestEngine.summarize(l, emptyList(), start + 8).status)
        assertEquals(DisplayStatus.DUE_SOON, InterestEngine.summarize(l, emptyList(), start + 10).status)
        assertEquals(DisplayStatus.OVERDUE, InterestEngine.summarize(l, emptyList(), start + 11).status)
    }

    @Test fun closedLoanFreezesAtClosingDay() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, status = LoanStatus.CLOSED, closed = start + 10)
        val s = InterestEngine.summarize(l, listOf(pay(550, start + 10)), start + 100)
        assertEquals(0, s.totalDue)
        assertEquals(DisplayStatus.CLOSED, s.status)
        assertEquals(50, s.interestPaid)
    }

    @Test fun policyPicksRateByAmount() {
        val p = InterestPolicy()
        assertEquals(InterestMode.DAILY_PER_100, p.resolve(999).mode)
        assertEquals(InterestMode.PERIOD_PER_100, p.resolve(1000).mode)
        assertEquals(10.0, p.resolve(2500).rate, 0.0)
    }

    @Test fun paymentClearsLateChargesFirst() {
        // ₹500 @ ₹1/₹100/day, ₹10/day late after day 10. On day 15: 75 interest + 50 late = ₹625.
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, penalty = 10, due = start + 10)
        val s = InterestEngine.summarize(l, listOf(pay(625, start + 15)), start + 15)
        assertEquals(0, s.totalDue)
        assertEquals(50, s.penaltyPaid)
        assertEquals(75, s.interestPaid)
        assertEquals(125, s.earned)
        val a = s.allocations.single()
        assertEquals(50, a.toLateFee); assertEquals(75, a.toInterest); assertEquals(500, a.toPrincipal); assertEquals(0, a.excess)
    }

    @Test fun noLateChargesOnceRepaid() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, penalty = 10, due = start + 10)
        val s = InterestEngine.summarize(l, listOf(pay(625, start + 15)), start + 40)
        assertEquals(0, s.totalDue)
        assertEquals(0, s.penalty)
    }

    @Test fun partialPaymentOnOverdueLoanKeepsAccruingLateCharges() {
        // Day 15: owes 500 + 75 + 50. Pays 100 → 50 late + 50 interest. Day 20: interest 25 left + 25 new, late 50 new.
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, penalty = 10, due = start + 10)
        val s = InterestEngine.summarize(l, listOf(pay(100, start + 15)), start + 20)
        assertEquals(500, s.principalOutstanding)
        assertEquals(50, s.penalty)
        assertEquals(500 + 50 + 50, s.totalDue)
    }

    @Test fun overpaymentIsReportedAsExcess() {
        val s = InterestEngine.summarize(loan(1000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(1200, start + 10)), start + 10)
        assertEquals(100, s.allocations.single().excess)
        assertEquals(0, s.totalDue)
    }

    @Test fun eachPaymentGetsItsOwnAllocation() {
        val s = InterestEngine.summarize(
            loan(5000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(500, start + 30, id = 1), pay(3000, start + 60, id = 2)), start + 60,
        )
        assertEquals(2, s.allocations.size)
        assertEquals(500, s.allocations[0].toInterest); assertEquals(0, s.allocations[0].toPrincipal)
        assertEquals(500, s.allocations[1].toInterest); assertEquals(2500, s.allocations[1].toPrincipal)
    }

    @Test fun repaidFractionTracksProgress() {
        val s = InterestEngine.summarize(loan(5000, InterestMode.PERIOD_PER_100, 10.0), listOf(pay(2750, start + 30)), start + 30)
        assertEquals(0.5f, s.repaidFraction, 0.001f)
    }

    @Test fun quoteUsesHouseRules() {
        val p = InterestPolicy()
        assertEquals(200, InterestEngine.quote(p, 2000, 20, start).interestDue) // monthly, part-month = full month
        assertEquals(50, InterestEngine.quote(p, 500, 10, start).interestDue)   // ₹1 per ₹100 per day
    }

    @Test fun paidUpLoanIsNotOverdue() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, due = start + 10)
        assertEquals(DisplayStatus.ACTIVE, InterestEngine.summarize(l, listOf(pay(600, start + 12)), start + 15).status)
    }

    private fun adj(type: EventType, amount: Long, day: Long, id: Long = 50) = LoanEvent(id = id, loanId = 1, type = type, amount = amount, day = day)

    @Test fun interestCanBeReducedByHand() {
        // ₹500 at ₹1 per ₹100 per day: ₹5/day. After 10 days ₹50 interest; he waives ₹20.
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0)
        val s = InterestEngine.summarize(l, listOf(adj(EventType.INTEREST_ADJUST, -20, start + 10)), start + 10)
        assertEquals(30, s.interestOnlyDue)
        assertEquals(530, s.totalDue)
        // Interest keeps adding after the change.
        assertEquals(40, InterestEngine.summarize(l, listOf(adj(EventType.INTEREST_ADJUST, -20, start + 10)), start + 12).interestOnlyDue)
    }

    @Test fun interestCanBeRaisedByHand() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0)
        assertEquals(75, InterestEngine.summarize(l, listOf(adj(EventType.INTEREST_ADJUST, 25, start + 10)), start + 10).interestOnlyDue)
    }

    @Test fun waivingMoreThanOwedLeavesACreditForLaterInterest() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0)
        val e = listOf(adj(EventType.INTEREST_ADJUST, -60, start + 10)) // ₹50 owed, ₹60 waived: ₹10 credit
        assertEquals(0, InterestEngine.summarize(l, e, start + 10).interestOnlyDue)
        assertEquals(5, InterestEngine.summarize(l, e, start + 13).interestOnlyDue) // ₹15 more accrued - ₹10 credit
    }

    @Test fun lateChargesCanBeWaived() {
        val l = loan(500, InterestMode.DAILY_PER_100, 1.0, penalty = 10, due = start + 10)
        val e = listOf(adj(EventType.LATE_ADJUST, -50, start + 15)) // 5 days late = ₹50, all waived
        val s = InterestEngine.summarize(l, e, start + 15)
        assertEquals(0, s.penalty)
        assertEquals(500 + 75, s.totalDue)
        // A payment after a waiver doesn't go to negative late charges.
        val paid = InterestEngine.summarize(l, e + pay(100, start + 15, id = 60), start + 15)
        assertEquals(0, paid.allocations.single().toLateFee)
    }
}
