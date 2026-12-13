package app.pawnbook.domain

import app.pawnbook.data.EventType
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView

data class Badge(val id: String, val emoji: String, val title: String, val detail: String, val progress: Float) {
    val unlocked: Boolean get() = progress >= 1f
}

/** Small goals that make good lending habits feel rewarding. Pure, computed from the ledger. */
object Achievements {

    /** Consecutive most-recent closed loans that were settled by their due date. */
    fun onTimeStreak(loans: List<LoanView>): Int =
        loans.filter { it.loan.status == LoanStatus.CLOSED }
            .sortedByDescending { it.loan.closedDay ?: 0 }
            .takeWhile { (it.loan.closedDay ?: Long.MAX_VALUE) <= it.loan.dueDay }
            .size

    fun badges(loans: List<LoanView>): List<Badge> {
        val earned = loans.sumOf { it.summary.earned }
        val lent = loans.sumOf { it.summary.totalLent }
        val closed = loans.count { it.loan.status == LoanStatus.CLOSED }
        val people = loans.map { it.borrower.id }.distinct().size
        val payments = loans.sumOf { v -> v.events.count { it.type == EventType.PAYMENT } }
        val streak = onTimeStreak(loans)
        fun p(v: Number, goal: Number) = (v.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
        return listOf(
            Badge("first_loan", "📒", "First loan", "Record your first loan", p(loans.size, 1)),
            Badge("first_payment", "💸", "First repayment", "Collect your first payment", p(payments, 1)),
            Badge("earned_1k", "💰", "₹1K earned", "Earn ₹1,000 in interest", p(earned, 1_000)),
            Badge("closed_5", "✅", "5 loans closed", "Settle 5 loans", p(closed, 5)),
            Badge("streak_3", "🔥", "On-time trio", "3 loans in a row repaid on time", p(streak, 3)),
            Badge("people_10", "👥", "Trusted circle", "Lend to 10 different people", p(people, 10)),
            Badge("earned_10k", "🏆", "₹10K earned", "Earn ₹10,000 in interest", p(earned, 10_000)),
            Badge("lent_1l", "🚀", "₹1 lakh lent", "Lend ₹1,00,000 in total", p(lent, 100_000)),
        ).sortedByDescending { if (it.unlocked) 2f else it.progress }
    }

    fun unlockedIds(loans: List<LoanView>): Set<String> = badges(loans).filter { it.unlocked }.map { it.id }.toSet()
}
