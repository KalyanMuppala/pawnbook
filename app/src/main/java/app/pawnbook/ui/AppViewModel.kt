package app.pawnbook.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pawnbook.PawnBookApp
import app.pawnbook.data.AppSettings
import app.pawnbook.data.Borrower
import app.pawnbook.data.Collateral
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.reminders.Reminders
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One ViewModel for the whole app: the data set is small and every screen shares it. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as PawnBookApp).container
    val repo = container.repository

    val loans: StateFlow<List<LoanView>?> =
        repo.loanViews.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val borrowers: StateFlow<List<Borrower>> =
        repo.borrowers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings: StateFlow<AppSettings?> =
        container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private fun run(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun saveBorrower(b: Borrower, onSaved: (Long) -> Unit = {}) = run { onSaved(repo.saveBorrower(b)) }
    fun deleteBorrower(b: Borrower) = run { repo.deleteBorrower(b) }

    fun createLoan(loan: Loan, collateral: Collateral?, onCreated: (Long) -> Unit) =
        run { onCreated(repo.createLoan(loan, collateral)) }

    fun updateCollateral(c: Collateral) = run { repo.updateCollateral(c) }
    fun recordPayment(loanId: Long, amount: Long, day: Long, note: String) = run { repo.recordPayment(loanId, amount, day, note) }
    fun topUp(loanId: Long, amount: Long, day: Long, note: String) = run { repo.topUp(loanId, amount, day, note) }
    fun extend(loan: Loan, newDue: Long, day: Long, note: String) = run { repo.extend(loan, newDue, day, note) }
    fun settle(view: LoanView, received: Long, day: Long, note: String) = run { repo.settleAndReturn(view, received, day, note) }
    fun markDefaulted(loan: Loan, day: Long, note: String) = run { repo.markDefaulted(loan, day, note) }
    fun reopen(loan: Loan, day: Long) = run { repo.reopen(loan, day) }
    fun addNote(loanId: Long, day: Long, note: String) = run { repo.addNote(loanId, day, note) }
    fun deleteEvent(e: LoanEvent) = run { repo.deleteEvent(e) }
    fun deleteLoan(l: Loan) = run { repo.deleteLoan(l) }

    fun savePolicy(p: InterestPolicy) = run { container.settings.setPolicy(p) }
    fun setLock(on: Boolean) = run { container.settings.setLock(on) }
    fun setLender(name: String, phone: String) = run { container.settings.setLender(name, phone) }
    fun setReminders(enabled: Boolean, hour: Int, minute: Int) = run {
        container.settings.setReminders(enabled, hour, minute)
        Reminders.schedule(getApplication(), enabled, hour, minute)
    }
}
