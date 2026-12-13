package app.pawnbook.importer

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pawnbook.PawnBookApp
import app.pawnbook.ai.ChatChunk
import app.pawnbook.ai.ChatMessage
import app.pawnbook.ai.OllamaClient
import app.pawnbook.ai.OllamaProtocol
import app.pawnbook.data.AiProvider
import app.pawnbook.data.Borrower
import app.pawnbook.data.Collateral
import app.pawnbook.data.Loan
import app.pawnbook.data.LoanStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.util.dayToDate
import app.pawnbook.util.todayDay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

enum class ImportStage { PICK, READING, REVIEW, SAVING, DONE }

data class ImportUi(
    val stage: ImportStage = ImportStage.PICK,
    val step: String = "",
    val drafts: List<DraftLoan> = emptyList(),
    val files: List<String> = emptyList(),
    val usedAi: Boolean = false,
    val error: String? = null,
    val foundBackup: Boolean = false,
    val saved: Int = 0,
)

/** Old records → editable drafts → real borrowers and loans. */
class ImportViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as PawnBookApp).container
    private val _ui = MutableStateFlow(ImportUi())
    val ui: StateFlow<ImportUi> = _ui.asStateFlow()

    fun reset() { _ui.value = ImportUi() }

    fun readFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _ui.value = ImportUi(stage = ImportStage.READING, step = "Opening files…")
        viewModelScope.launch {
            val sources = mutableListOf<ImportSource>()
            val errors = mutableListOf<String>()
            for (u in uris) {
                runCatching { ImportReader.read(getApplication(), u) { s -> _ui.update { it.copy(step = s) } } }
                    .onSuccess { sources += it }.onFailure { errors += it.message ?: "Couldn't read a file" }
            }
            structure(sources, errors)
        }
    }

    fun readText(text: String) {
        if (text.isBlank()) return
        _ui.value = ImportUi(stage = ImportStage.READING, step = "Reading your notes…")
        viewModelScope.launch { structure(listOf(ImportSource("Pasted text", text, table = ImportParser.looksLikeTable(text))), emptyList()) }
    }

    private suspend fun structure(sources: List<ImportSource>, errors: List<String>) {
        val today = todayDay()
        val ai = container.settings.settings.first().ai
        val drafts = mutableListOf<DraftLoan>()
        var usedAi = false
        val backup = sources.any { it.isBackup }
        for (src in sources.filter { !it.isBackup && it.text.isNotBlank() }) {
            val table = if (src.table || ImportParser.looksLikeTable(src.text)) ImportParser.fromTable(src.text, today, src.name) else emptyList()
            if (table.isNotEmpty()) { drafts += table; continue }
            if (ai.ready) {
                _ui.update { it.copy(step = "Understanding ${src.name} with AI…") }
                val viaAi = runCatching { aiExtract(src, today) }.getOrDefault(emptyList())
                if (viaAi.isNotEmpty()) { drafts += viaAi; usedAi = true; continue }
            }
            drafts += ImportParser.fromText(src.text, today, src.name)
        }
        _ui.value = ImportUi(
            stage = ImportStage.REVIEW, drafts = drafts, files = sources.map { it.name }.distinct(), usedAi = usedAi, foundBackup = backup,
            error = when {
                drafts.isEmpty() && backup -> null
                drafts.isEmpty() && errors.isNotEmpty() -> errors.first()
                drafts.isEmpty() -> "No loans found in ${if (sources.size == 1) "that file" else "those files"}." +
                    if (!ai.ready) " Turning on the AI assistant helps with handwritten or messy notes." else ""
                else -> null
            },
        )
    }

    private suspend fun aiExtract(src: ImportSource, today: Long): List<DraftLoan> {
        val ai = container.settings.settings.first().ai
        val client = OllamaClient(ai.baseUrl, ai.apiKey)
        val caps = runCatching { client.capabilities(ai.model) }.getOrDefault(emptySet())
        val think = when { "thinking" !in caps -> null; ai.model.startsWith("gpt-oss") -> JsonPrimitive("low"); else -> JsonPrimitive(false) }
        return src.text.chunked(6000).flatMap { part ->
            val reply = StringBuilder()
            val req = OllamaProtocol.chatRequest(
                ai.model, listOf(ChatMessage("user", ImportParser.aiPrompt(part, dayToDate(today)))), null, think,
                if (ai.provider == AiProvider.LOCAL) 16384 else null,
            )
            client.chat(req).collect { if (it is ChatChunk.Content) reply.append(it.text) }
            ImportParser.fromAiJson(reply.toString(), today, src.name)
        }
    }

    fun update(d: DraftLoan) = _ui.update { s -> s.copy(drafts = s.drafts.map { if (it.key == d.key) d else it }) }
    fun remove(d: DraftLoan) = _ui.update { s -> s.copy(drafts = s.drafts.filterNot { it.key == d.key }) }
    fun add() = _ui.update { s -> s.copy(drafts = s.drafts + DraftLoan(key = System.nanoTime(), source = "Added by hand")) }

    fun save(onDone: (Int) -> Unit) {
        val todo = _ui.value.drafts.filter { it.include && it.importable }
        if (todo.isEmpty()) return
        _ui.update { it.copy(stage = ImportStage.SAVING, step = "Saving ${todo.size} loans…") }
        viewModelScope.launch {
            val repo = container.repository
            val policy = container.settings.settings.first().policy
            val today = todayDay()
            val people = repo.borrowers.first().toMutableList()
            var saved = 0
            for (d in todo) {
                val digits = d.phone.filter(Char::isDigit)
                val existing = people.firstOrNull { b -> (digits.length >= 10 && b.phone.filter(Char::isDigit).endsWith(digits.takeLast(10))) || b.name.equals(d.name.trim(), true) }
                val borrowerId = existing?.id ?: repo.saveBorrower(Borrower(name = d.name.trim(), phone = d.phone, hostel = d.hostel)).also { id ->
                    people += Borrower(id = id, name = d.name.trim(), phone = d.phone)
                }
                val amount = d.amount ?: continue
                val start = d.startDay ?: today
                val due = d.dueDay ?: (start + policy.defaultDueDays)
                val r = policy.resolve(amount)
                val closedDay = if (d.closed) minOf(maxOf(due, start), today) else null
                val loan = Loan(
                    borrowerId = borrowerId, principal = amount, startDay = start, dueDay = maxOf(due, start),
                    interestMode = r.mode, rate = r.rate, periodDays = r.periodDays, roundUpPeriods = r.roundUp,
                    penaltyPerDay = policy.defaultPenaltyPerDay,
                    status = if (d.closed) LoanStatus.CLOSED else LoanStatus.ACTIVE, closedDay = closedDay,
                    notes = listOf(d.notes.take(300), "Imported from ${d.source.ifBlank { "old records" }}").filter { it.isNotBlank() }.joinToString(" · "),
                )
                val collateral = if (d.device.isNotBlank() || d.imei.isNotBlank()) Collateral(
                    loanId = 0, category = category(d.device), model = d.device.ifBlank { "Device" }, imei = d.imei,
                ) else null
                val id = repo.createLoan(loan, collateral)
                when {
                    d.paid > 0 -> repo.recordPayment(id, d.paid, if (d.closed) closedDay!! else today, "Paid before moving to PawnBook")
                    d.closed -> {
                        // Settled in the old records without an amount: assume it was repaid in full.
                        val owed = InterestEngine.summarize(loan.copy(status = LoanStatus.ACTIVE), emptyList(), closedDay!!).totalDue
                        repo.recordPayment(id, owed, closedDay, "Settled (from old records)")
                    }
                }
                if (d.closed) repo.addNote(id, closedDay!!, "Closed in old records")
                saved++
            }
            _ui.update { it.copy(stage = ImportStage.DONE, saved = saved) }
            onDone(saved)
        }
    }

    private fun category(device: String): String {
        val d = device.lowercase()
        return when {
            listOf("macbook", "laptop", "notebook", "thinkpad", "dell", "hp ").any { d.contains(it) } -> "Laptop"
            listOf("ipad", "tab").any { d.contains(it) } -> "Tablet"
            d.contains("watch") -> "Watch"
            listOf("airpods", "buds", "earphone", "headphone").any { d.contains(it) } -> "Earbuds"
            d.contains("camera") -> "Camera"
            listOf("ps5", "ps4", "xbox", "switch").any { d.contains(it) } -> "Console"
            listOf("bike", "scooty", "activa").any { d.contains(it) } -> "Bike"
            else -> "Phone"
        }
    }
}
