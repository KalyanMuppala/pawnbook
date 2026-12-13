package app.pawnbook.ai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.pawnbook.PawnBookApp
import app.pawnbook.data.AiProvider
import app.pawnbook.data.AiSettings
import app.pawnbook.util.todayDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive

enum class Role { USER, ASSISTANT }

data class ChatItem(
    val id: Long,
    val role: Role,
    val text: String = "",
    val quick: QuickAnswer? = null,
    val streaming: Boolean = false,
    /** The model is reasoning or calling a calculator before it writes. */
    val working: String? = null,
    val error: String? = null,
    val needsSetup: Boolean = false,
    val links: List<Link> = emptyList(),
    /** Footer, e.g. "Instant" or "gpt-oss:120b · 1.8 s". */
    val meta: String? = null,
    /** The question this answers, for Retry. */
    val question: String? = null,
    /** The exact figures PawnBook calculated for this answer ("Show the maths"). */
    val facts: List<String> = emptyList(),
)

/** Drives the Ask tab: instant answers on the phone, everything else via Ollama. */
class AskViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as PawnBookApp).container

    private val _items = MutableStateFlow<List<ChatItem>>(emptyList())
    val items: StateFlow<List<ChatItem>> = _items.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private var job: Job? = null
    private var nextId = 1L
    private val capabilities = mutableMapOf<String, Set<String>>()

    fun quick(kind: QuickKind) = viewModelScope.launch {
        val loans = container.repository.snapshot()
        val answer = withContext(Dispatchers.Default) { QuickAnswers.answer(kind, loans, todayDay()) }
        add(ChatItem(nextId++, Role.USER, kind.label))
        add(ChatItem(nextId++, Role.ASSISTANT, quick = answer, meta = "Instant · from your data"))
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isEmpty() || _busy.value) return
        add(ChatItem(nextId++, Role.USER, q))
        val id = nextId++
        add(ChatItem(id, Role.ASSISTANT, streaming = true, working = "Thinking…", question = q))
        _busy.value = true
        job = viewModelScope.launch {
            try {
                answer(q, id)
            } finally {
                _busy.value = false
            }
        }
    }

    fun retry(item: ChatItem) {
        val q = item.question ?: return
        _items.update { list -> list.filterNot { it.id == item.id }.let { if (it.lastOrNull()?.text == q) it.dropLast(1) else it } }
        ask(q)
    }

    fun stop() {
        job?.cancel()
    }

    fun clear() {
        job?.cancel()
        _items.value = emptyList()
    }

    private suspend fun answer(q: String, id: Long) {
        val settings = container.settings.settings.first()
        val loans = container.repository.snapshot()
        val today = todayDay()
        val ai = settings.ai

        if (!ai.ready) {
            val person = Mentions.borrowers(q, loans).firstOrNull()
            edit(id) {
                it.copy(
                    streaming = false, working = null, needsSetup = true,
                    text = if (person != null) "The AI isn't set up yet, so here's everything about ${person.name}:" else
                        "The AI isn't set up yet. Tap an instant answer above, or set up Ollama to ask anything.",
                    quick = person?.let { p -> QuickAnswers.person(p, loans) },
                    meta = if (person != null) "Instant · from your data" else null,
                )
            }
            return
        }

        val started = System.currentTimeMillis()
        val client = OllamaClient(ai.baseUrl, ai.apiKey)
        try {
            val caps = capabilities.getOrPut(ai.provider.name + ai.model) {
                runCatching { client.capabilities(ai.model) }.getOrDefault(emptySet())
            }
            val tools = if ("tools" in caps) AiTools.definitions else null
            val think: JsonPrimitive? = when {
                "thinking" !in caps -> null
                ai.model.startsWith("gpt-oss") -> JsonPrimitive("low") // can't be switched off; keep it short
                else -> JsonPrimitive(false) // faster answers
            }
            val system = withContext(Dispatchers.Default) { AiContext.systemPrompt(loans, settings, today) }
            val messages = mutableListOf(ChatMessage("system", system))
            messages += history(before = id)
            // PawnBook works out dates and amounts the question needs, so the model only has to read them.
            val facts = withContext(Dispatchers.Default) { QuestionFacts.build(q, loans, settings.policy, today) }
            messages += ChatMessage("user", if (facts != null) "$q\n\n$facts" else q)
            val numCtx = if (ai.provider == AiProvider.LOCAL) contextSize(messages) else null
            if (facts != null) edit(id) { it.copy(working = "Working it out…") }

            var answer = ""
            var round = 0
            while (true) {
                round++
                val calls = mutableListOf<ToolCall>()
                val text = StringBuilder()
                val request = OllamaProtocol.chatRequest(ai.model, messages, tools.takeIf { round <= MAX_TOOL_ROUNDS }, think, numCtx)
                client.chat(request).collect { chunk ->
                    when (chunk) {
                        is ChatChunk.Thinking -> if (text.isEmpty()) edit(id) { it.copy(working = "Thinking…") }
                        is ChatChunk.Content -> {
                            text.append(chunk.text)
                            val shown = text.toString()
                            edit(id) { it.copy(text = shown, working = null) }
                        }
                        is ChatChunk.Tools -> calls += chunk.calls
                        is ChatChunk.Done -> Unit
                    }
                }
                if (calls.isEmpty() || round > MAX_TOOL_ROUNDS) {
                    answer = text.toString()
                    break
                }
                edit(id) { it.copy(text = "", working = "Calculating…") }
                messages += ChatMessage("assistant", text.toString(), toolCalls = calls)
                calls.forEach { c -> messages += ChatMessage("tool", AiTools.execute(c, loans, settings.policy, today), toolName = c.name) }
            }

            val final = clean(answer).ifBlank { "I couldn't find an answer to that in your PawnBook data." }
            val secs = (System.currentTimeMillis() - started) / 100 / 10.0
            edit(id) {
                it.copy(
                    text = final, streaming = false, working = null,
                    links = Mentions.links("$final\n$q", loans),
                    facts = facts?.lines()?.drop(1)?.map { it.removePrefix("- ") }.orEmpty(),
                    meta = "${modelLabel(ai)} · $secs s" + if (facts != null) " · amounts by PawnBook" else "",
                )
            }
        } catch (e: CancellationException) {
            edit(id) { it.copy(streaming = false, working = null, text = it.text.ifBlank { "Stopped." }) }
            throw e
        } catch (e: AiException) {
            edit(id) { it.copy(streaming = false, working = null, error = e.message) }
        } catch (e: Exception) {
            edit(id) { it.copy(streaming = false, working = null, error = e.message ?: "Something went wrong.") }
        }
    }

    /** Recent turns so follow-ups ("and on Monday?") work. Instant cards are summarised by their headline. */
    private fun history(before: Long): List<ChatMessage> =
        _items.value.filter { it.id < before && it.error == null && !it.needsSetup }
            .mapNotNull { item ->
                val content = item.text.ifBlank { item.quick?.headline.orEmpty() }
                if (content.isBlank()) null else ChatMessage(if (item.role == Role.USER) "user" else "assistant", content)
            }
            .takeLast(8)

    /**
     * Local models default to a small context window; size it so the briefing is never cut off.
     * Fixed steps (8k / 16k / 32k) so Ollama doesn't reload the model for every question.
     */
    private fun contextSize(messages: List<ChatMessage>): Int {
        val tokens = messages.sumOf { it.content.length } / 3 + 1500
        return when {
            tokens <= 8192 -> 8192
            tokens <= 16384 -> 16384
            else -> 32768
        }
    }

    private fun clean(text: String): String = text.trim()
        .replace(Regex("(?m)^#{1,6}\\s*"), "") // headings
        .replace(Regex("\n{3,}"), "\n\n")

    private fun modelLabel(ai: AiSettings) = if (ai.provider == AiProvider.CLOUD) "${ai.model} (cloud)" else ai.model

    private fun add(item: ChatItem) = _items.update { it + item }
    private fun edit(id: Long, f: (ChatItem) -> ChatItem) = _items.update { list -> list.map { if (it.id == id) f(it) else it } }

    private companion object { const val MAX_TOOL_ROUNDS = 3 }
}
