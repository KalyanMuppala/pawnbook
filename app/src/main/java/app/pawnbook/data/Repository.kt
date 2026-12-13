package app.pawnbook.data

import androidx.room.withTransaction
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.LoanSummary
import app.pawnbook.util.todayDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Everything the UI needs to render one loan. */
data class LoanView(
    val loan: Loan,
    val borrower: Borrower,
    val collateral: Collateral?,
    val events: List<LoanEvent>,
    val summary: LoanSummary,
) {
    val isOpen get() = loan.status == LoanStatus.ACTIVE
    val deviceHeld get() = isOpen || loan.status == LoanStatus.DEFAULTED
}

class Repository(private val db: AppDatabase) {
    val borrowers: Flow<List<Borrower>> = db.borrowers().observeAll()

    val loanViews: Flow<List<LoanView>> = combine(
        db.loans().observeAll(), db.borrowers().observeAll(), db.collaterals().observeAll(), db.events().observeAll(),
    ) { loans, borrowers, collaterals, events ->
        val today = todayDay()
        val bById = borrowers.associateBy { it.id }
        val cByLoan = collaterals.associateBy { it.loanId }
        val eByLoan = events.groupBy { it.loanId }
        loans.mapNotNull { loan ->
            val b = bById[loan.borrowerId] ?: return@mapNotNull null
            val ev = eByLoan[loan.id].orEmpty()
            LoanView(loan, b, cByLoan[loan.id], ev, InterestEngine.summarize(loan, ev, today))
        }
    }

    suspend fun snapshot(): List<LoanView> = loanViews.first()

    suspend fun saveBorrower(b: Borrower): Long =
        if (b.id == 0L) db.borrowers().insert(b) else { db.borrowers().update(b); b.id }

    suspend fun deleteBorrower(b: Borrower) = db.borrowers().delete(b)

    suspend fun createLoan(loan: Loan, collateral: Collateral?): Long = db.withTransaction {
        val id = db.loans().insert(loan)
        collateral?.let { db.collaterals().insert(it.copy(loanId = id)) }
        id
    }

    suspend fun updateCollateral(c: Collateral) = db.collaterals().update(c)

    suspend fun recordPayment(loanId: Long, amount: Long, day: Long, note: String) {
        db.events().insert(LoanEvent(loanId = loanId, type = EventType.PAYMENT, amount = amount, day = day, note = note))
    }

    suspend fun topUp(loanId: Long, amount: Long, day: Long, note: String) {
        db.events().insert(LoanEvent(loanId = loanId, type = EventType.TOPUP, amount = amount, day = day, note = note))
    }

    suspend fun extend(loan: Loan, newDue: Long, day: Long, note: String) = db.withTransaction {
        db.loans().update(loan.copy(dueDay = newDue))
        db.events().insert(LoanEvent(loanId = loan.id, type = EventType.EXTENSION, day = day, newDueDay = newDue, note = note))
    }

    /** Settle: records final payment (if any), marks the device returned and closes the loan. */
    suspend fun settleAndReturn(view: LoanView, amountReceived: Long, day: Long, note: String) = db.withTransaction {
        val loan = view.loan
        if (amountReceived > 0) {
            db.events().insert(LoanEvent(loanId = loan.id, type = EventType.PAYMENT, amount = amountReceived, day = day, note = note))
        }
        db.events().insert(LoanEvent(loanId = loan.id, type = EventType.DEVICE_RETURNED, day = day, note = "Device returned"))
        db.events().insert(LoanEvent(loanId = loan.id, type = EventType.CLOSED, day = day, note = "Loan closed"))
        db.loans().update(loan.copy(status = LoanStatus.CLOSED, closedDay = day))
    }

    suspend fun markDefaulted(loan: Loan, day: Long, note: String) = db.withTransaction {
        db.loans().update(loan.copy(status = LoanStatus.DEFAULTED))
        db.events().insert(LoanEvent(loanId = loan.id, type = EventType.DEFAULTED, day = day, note = note))
    }

    suspend fun reopen(loan: Loan, day: Long) = db.withTransaction {
        db.loans().update(loan.copy(status = LoanStatus.ACTIVE, closedDay = null))
        db.events().insert(LoanEvent(loanId = loan.id, type = EventType.NOTE, day = day, note = "Loan reopened"))
    }

    suspend fun addNote(loanId: Long, day: Long, note: String) {
        db.events().insert(LoanEvent(loanId = loanId, type = EventType.NOTE, day = day, note = note))
    }

    suspend fun deleteEvent(e: LoanEvent) = db.events().delete(e)
    suspend fun deleteLoan(l: Loan) = db.loans().delete(l)

    // ---- Backup support ----
    suspend fun exportAll(): BackupData = BackupData(
        borrowers = db.borrowers().all(),
        loans = db.loans().all(),
        collaterals = db.collaterals().all(),
        events = db.events().all(),
    )

    suspend fun replaceAll(d: BackupData) = db.withTransaction {
        db.events().clear(); db.collaterals().clear(); db.loans().clear(); db.borrowers().clear()
        db.borrowers().insertAll(d.borrowers)
        db.loans().insertAll(d.loans)
        db.collaterals().insertAll(d.collaterals)
        db.events().insertAll(d.events)
    }
}

@kotlinx.serialization.Serializable
data class BackupData(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val borrowers: List<Borrower>,
    val loans: List<Loan>,
    val collaterals: List<Collateral>,
    val events: List<LoanEvent>,
)

fun DisplayStatus.needsAttention() = this == DisplayStatus.OVERDUE || this == DisplayStatus.DUE_SOON
