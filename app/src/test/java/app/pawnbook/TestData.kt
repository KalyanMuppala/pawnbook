package app.pawnbook

import app.pawnbook.data.Borrower
import app.pawnbook.data.Collateral
import app.pawnbook.data.EventType
import app.pawnbook.data.InterestMode
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestEngine

/** Small builders shared by the tests. Day 20_430 = 8 Dec 2025 (any fixed day works). */
object T {
    const val TODAY = 20_430L

    fun borrower(id: Long, name: String, phone: String = "98765432${id.toString().padStart(2, '0')}") =
        Borrower(id = id, name = name, phone = phone, hostel = "Block C", room = "21$id", branch = "CSE", year = "3rd", email = "", rollNo = "20B91A05$id")

    fun loan(
        id: Long, borrowerId: Long, principal: Long, startAgo: Int, dueIn: Int,
        mode: InterestMode = InterestMode.PERIOD_PER_100, rate: Double = 10.0, penalty: Long = 0,
        status: LoanStatus = LoanStatus.ACTIVE, closedAgo: Int? = null,
    ) = Loan(
        id = id, borrowerId = borrowerId, principal = principal, startDay = TODAY - startAgo, dueDay = TODAY + dueIn,
        interestMode = mode, rate = rate, periodDays = 30, roundUpPeriods = mode == InterestMode.PERIOD_PER_100,
        penaltyPerDay = penalty, status = status, closedDay = closedAgo?.let { TODAY - it },
    )

    fun pay(loanId: Long, amount: Long, daysAgo: Int, id: Long = loanId * 100 + daysAgo) =
        LoanEvent(id = id, loanId = loanId, type = EventType.PAYMENT, amount = amount, day = TODAY - daysAgo)

    fun phone(model: String = "iPhone 13", imei: String = "356938035643809") =
        Collateral(loanId = 0, category = "Phone", brand = "Apple", model = model, imei = imei, estimatedValue = 30000, storageLocation = "Locker")

    fun view(loan: Loan, b: Borrower, collateral: Collateral? = null, events: List<LoanEvent> = emptyList(), today: Long = TODAY) =
        LoanView(loan, b, collateral?.copy(loanId = loan.id), events, emptyList(), InterestEngine.summarize(loan, events, today))

    /** A small portfolio: one overdue with a phone, one due soon, one comfortable, one closed. */
    fun portfolio(): List<LoanView> {
        val ravi = borrower(1, "Ravi Teja")
        val mohan = borrower(2, "Mohan Sai", phone = "9000123456")
        val arjun = borrower(3, "Arjun Kumar")
        return listOf(
            view(loan(1, 2, 8000, startAgo = 40, dueIn = -10, penalty = 20), mohan, phone("MacBook Air M1", "FVFH12ABQ6L4").copy(category = "Laptop", brand = "Apple"), listOf(pay(1, 800, 28))),
            view(loan(2, 3, 500, startAgo = 12, dueIn = 2, mode = InterestMode.DAILY_PER_100, rate = 1.0), arjun, phone("iPhone 11")),
            view(loan(3, 1, 5000, startAgo = 5, dueIn = 25), ravi, phone()),
            view(loan(4, 1, 3000, startAgo = 60, dueIn = -30, status = LoanStatus.CLOSED, closedAgo = 33), ravi, null, listOf(pay(4, 3300, 33))),
        )
    }
}
