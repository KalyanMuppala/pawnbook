package app.pawnbook.domain

import app.pawnbook.data.InterestMode

/**
 * The lender's house rules for picking an interest rate automatically from the loan amount.
 *
 * Default (as described by the lender):
 *  - Loans **below ₹1,000** → charged **per day**.
 *  - Loans of **₹1,000 and above** → **₹10 per ₹100** per month.
 *
 * Everything is editable in Settings, and any single loan can override the rule.
 */
data class InterestPolicy(
    val threshold: Long = 1000,
    /** Small loans: either ₹ per ₹100 per day, or a flat ₹ per day. */
    val smallLoanFlatPerDay: Boolean = false,
    val smallLoanRate: Double = 1.0,
    /** Large loans: ₹ per ₹100 per period. */
    val largeLoanRate: Double = 10.0,
    val periodDays: Int = 30,
    val roundUpPeriods: Boolean = true,
    val defaultPenaltyPerDay: Long = 0,
    val defaultDueDays: Int = 30,
) {
    fun resolve(amount: Long): ResolvedRate =
        if (amount < threshold) {
            ResolvedRate(
                mode = if (smallLoanFlatPerDay) InterestMode.DAILY_FLAT else InterestMode.DAILY_PER_100,
                rate = smallLoanRate,
                periodDays = 1,
                roundUp = false,
            )
        } else {
            ResolvedRate(InterestMode.PERIOD_PER_100, largeLoanRate, periodDays, roundUpPeriods)
        }
}

data class ResolvedRate(val mode: InterestMode, val rate: Double, val periodDays: Int, val roundUp: Boolean)
