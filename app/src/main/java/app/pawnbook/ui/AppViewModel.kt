package app.pawnbook.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pawnbook.PawnBookApp
import app.pawnbook.data.AiSettings
import app.pawnbook.data.AppSettings
import app.pawnbook.data.Borrower
import app.pawnbook.data.Channel
import app.pawnbook.data.Collateral
import app.pawnbook.data.EventType
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanView
import app.pawnbook.data.Message
import app.pawnbook.data.MessageKind
import app.pawnbook.data.ThemeMode
import app.pawnbook.domain.Achievements
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.ui.components.Celebration
import app.pawnbook.notify.ComposedMessage
import app.pawnbook.notify.MessageComposer
import app.pawnbook.notify.Messenger
import app.pawnbook.notify.hasValidPhone
import app.pawnbook.reminders.Reminders
import app.pawnbook.util.fmtDay
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Asks the UI to offer sending a message about a change the lender just made. */
data class NotifyRequest(val kind: MessageKind, val loanId: Long, val amount: Long, val eventDay: Long, val headline: String)

sealed interface UiEvent {
    data class Snack(val text: String) : UiEvent
    data class SmsQueued(val messageId: Long, val text: String) : UiEvent
    data class Offer(val request: NotifyRequest) : UiEvent
    data class Celebrate(val c: Celebration) : UiEvent
}

/** One ViewModel for the whole app: the data set is small and every screen shares it. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as PawnBookApp).container
    val repo = container.repository

    val loans: StateFlow<List<LoanView>?> =
        repo.loanViews.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val borrowers: StateFlow<List<Borrower>> =
        repo.borrowers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val messages: StateFlow<List<Message>> =
        repo.messages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings: StateFlow<AppSettings?> =
        container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    /** False until settings are loaded and the first-run check is done (keeps the splash screen up). */
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        viewModelScope.launch {
            val s = container.settings.settings.first()
            knownBadges = Achievements.unlockedIds(repo.snapshot())
            knownBadgesReady = true
            // Someone upgrading from 1.0 already has data: don't show them the first-run welcome.
            if (!s.onboarded && repo.hasData()) container.settings.setOnboarded()
            _ready.value = true
        }
    }

    private fun run(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun saveBorrower(b: Borrower, onSaved: (Long) -> Unit = {}) = run { onSaved(repo.saveBorrower(b)) }
    fun deleteBorrower(b: Borrower) = run { repo.deleteBorrower(b) }

    fun createLoan(loan: Loan, collateral: Collateral?, onCreated: (Long) -> Unit) = run {
        val id = repo.createLoan(loan, collateral)
        onCreated(id)
        afterChange(MessageKind.LOAN_CREATED, id, loan.principal, loan.startDay, "Loan of ${loan.principal.rupees()} saved")
    }

    fun updateCollateral(c: Collateral) = run { repo.updateCollateral(c) }

    fun recordPayment(loanId: Long, amount: Long, day: Long, note: String) = run {
        repo.recordPayment(loanId, amount, day, note)
        afterChange(MessageKind.PAYMENT, loanId, amount, day, "Payment of ${amount.rupees()} recorded")
    }

    fun topUp(loanId: Long, amount: Long, day: Long, note: String) = run {
        repo.topUp(loanId, amount, day, note)
        afterChange(MessageKind.TOPUP, loanId, amount, day, "${amount.rupees()} added to the loan")
    }

    fun extend(loan: Loan, newDue: Long, day: Long, note: String) = run {
        repo.extend(loan, newDue, day, note)
        afterChange(MessageKind.EXTENSION, loan.id, 0, day, "Due date moved to ${newDue.fmtDay()}")
    }

    fun settle(view: LoanView, received: Long, day: Long, note: String) = run {
        repo.settleAndReturn(view, received, day, note)
        afterChange(MessageKind.SETTLED, view.loan.id, received, day, "Loan settled${if (view.collateral != null) " · device returned" else ""}")
    }

    fun updateTerms(old: Loan, new: Loan) = run {
        val changes = termChanges(old, new)
        if (changes.isEmpty()) return@run
        repo.updateTerms(new, todayDay(), "Changed: " + changes.joinToString("; "))
        _events.emit(UiEvent.Snack("Loan updated"))
    }

    /** Sets the interest (or late charges) owed today to a new amount, by recording the difference. */
    fun adjustOwed(loanId: Long, type: EventType, delta: Long, reason: String) = run {
        if (delta == 0L) return@run
        repo.adjust(loanId, type, delta, todayDay(), reason)
        val what = if (type == EventType.LATE_ADJUST) "Late charges" else "Interest"
        _events.emit(UiEvent.Snack("$what ${if (delta < 0) "reduced" else "increased"} by ${kotlin.math.abs(delta).rupees()}"))
    }

    fun markDefaulted(loan: Loan, day: Long, note: String) = run { repo.markDefaulted(loan, day, note) }
    fun reopen(loan: Loan, day: Long) = run { repo.reopen(loan, day) }
    fun addNote(loanId: Long, day: Long, note: String) = run { repo.addNote(loanId, day, note) }
    fun deleteEvent(e: LoanEvent) = run { repo.deleteEvent(e) }
    fun deleteLoan(l: Loan) = run { repo.deleteLoan(l) }

    /**
     * After a change: send the borrower an automatic SMS (GitHub build, if turned on) with a short undo window,
     * or offer to message them through WhatsApp / SMS / email.
     */
    /** Badges already earned, so only new ones get a celebration. */
    private var knownBadges: Set<String>? = null

    /** Returns true if something was celebrated. */
    private suspend fun celebrate(kind: MessageKind, v: LoanView, amount: Long, all: List<LoanView>): Boolean {
        val before = knownBadges ?: emptySet()
        val now = Achievements.unlockedIds(all)
        knownBadges = now
        val fresh = Achievements.badges(all).firstOrNull { it.unlocked && it.id !in before && knownBadgesReady }
        val name = v.borrower.firstName
        val c = when {
            kind == MessageKind.SETTLED -> Celebration(
                "🏆", "Loan closed!", "You earned ${v.summary.earned.rupees()} from $name's loan", big = true,
            )
            kind == MessageKind.PAYMENT && v.summary.totalDue <= 0 -> Celebration(
                "🎉", "${amount.rupees()} collected", "$name has paid everything back", big = true,
            )
            kind == MessageKind.PAYMENT -> Celebration(
                "💸", "${amount.rupees()} collected", "$name now owes ${v.summary.totalDue.rupees()}", big = false,
            )
            else -> null
        }
        c?.let { _events.emit(UiEvent.Celebrate(it)) }
        fresh?.let {
            if (c != null) kotlinx.coroutines.delay(3600)
            _events.emit(UiEvent.Celebrate(Celebration(it.emoji, "Badge unlocked: ${it.title}", it.detail, big = true)))
        }
        return c != null || fresh != null
    }

    private var knownBadgesReady = false

    private suspend fun afterChange(kind: MessageKind, loanId: Long, amount: Long, day: Long, confirmation: String) {
        val s = settings.value ?: container.settings.settings.first()
        val all = repo.snapshot()
        val v = all.firstOrNull { it.loan.id == loanId } ?: return
        val celebrated = celebrate(kind, v, amount, all)
        val b = v.borrower
        val app = getApplication<Application>()
        when {
            b.notifyUpdates && s.autoSms && Messenger.canAutoSms(app) && hasValidPhone(b.phone) -> {
                val body = MessageComposer.compose(kind, v, s.lenderName, Channel.SMS, amount, day).body
                val id = Messenger.queueSms(app, repo, b, loanId, kind, body, Messenger.UNDO_SECONDS)
                _events.emit(UiEvent.SmsQueued(id, "$confirmation · texting ${b.firstName} in ${Messenger.UNDO_SECONDS} s"))
            }
            b.notifyUpdates && s.askAfterChanges -> {
                if (celebrated) kotlinx.coroutines.delay(1700) // let the celebration land before the sheet covers it
                _events.emit(UiEvent.Offer(NotifyRequest(kind, loanId, amount, day, confirmation)))
            }
            else -> if (!celebrated) _events.emit(UiEvent.Snack(confirmation))
        }
    }

    fun cancelSms(id: Long) = run {
        val cancelled = Messenger.cancelSms(getApplication(), repo, id)
        _events.emit(UiEvent.Snack(if (cancelled) "SMS not sent" else "Too late — the SMS already went out"))
    }

    fun compose(kind: MessageKind, v: LoanView, channel: Channel, amount: Long, day: Long): ComposedMessage =
        MessageComposer.compose(kind, v, settings.value?.lenderName.orEmpty(), channel, amount, day)

    fun handOff(channel: Channel, b: Borrower, loanId: Long?, kind: MessageKind, msg: ComposedMessage) = run {
        Messenger.handOff(getApplication(), repo, channel, b, loanId, kind, msg)
    }

    fun snack(text: String) = run { _events.emit(UiEvent.Snack(text)) }

    // ---- Settings ----
    fun savePolicy(p: InterestPolicy) = run { container.settings.setPolicy(p) }
    fun setLock(on: Boolean) = run { container.settings.setLock(on) }
    fun setLender(name: String, phone: String) = run { container.settings.setLender(name, phone) }
    fun setTheme(mode: ThemeMode) = run { container.settings.setTheme(mode) }
    fun setAi(ai: AiSettings) = run { container.settings.setAi(ai) }
    fun setUpdates(ask: Boolean, autoSms: Boolean, autoReminders: Boolean) = run { container.settings.setUpdates(ask, autoSms, autoReminders) }
    fun finishOnboarding() = run { container.settings.setOnboarded() }
    fun setRemindDaysBefore(days: Int) = run { container.settings.setRemindDaysBefore(days) }
    fun setReminders(enabled: Boolean, hour: Int, minute: Int) = run {
        container.settings.setReminders(enabled, hour, minute)
        // Moved to a time still ahead today: today's reminder should come then, even if one already went out.
        val now = java.time.LocalTime.now()
        if (enabled && hour * 60 + minute > now.hour * 60 + now.minute) container.settings.setRemindedDay(-1)
        Reminders.schedule(getApplication(), enabled, hour, minute)
    }
}

/** What changed between two versions of a loan's terms, in words for the loan's history. */
internal fun termChanges(old: Loan, new: Loan): List<String> = buildList {
    if (old.principal != new.principal) add("amount lent ${old.principal.rupees()} → ${new.principal.rupees()}")
    if (old.startDay != new.startDay) add("given on ${old.startDay.fmtDay()} → ${new.startDay.fmtDay()}")
    if (old.dueDay != new.dueDay) add("due ${old.dueDay.fmtDay()} → ${new.dueDay.fmtDay()}")
    val oldRate = app.pawnbook.domain.InterestEngine.describeRate(old)
    val newRate = app.pawnbook.domain.InterestEngine.describeRate(new)
    if (oldRate != newRate) add("interest $oldRate → $newRate")
    if (old.penaltyPerDay != new.penaltyPerDay) add("late charge ${old.penaltyPerDay.rupees()} → ${new.penaltyPerDay.rupees()} a day")
}
