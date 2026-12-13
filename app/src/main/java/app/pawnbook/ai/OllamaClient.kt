package app.pawnbook.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException

data class ToolCall(val name: String, val arguments: JsonObject)

/** One message in Ollama's chat format. */
data class ChatMessage(
    val role: String,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolName: String? = null,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("role", role)
        put("content", content)
        if (toolCalls.isNotEmpty()) putJsonArray("tool_calls") {
            toolCalls.forEach { c -> addJsonObject { putJsonObject("function") { put("name", c.name); put("arguments", c.arguments) } } }
        }
        if (toolName != null) put("tool_name", toolName)
    }
}

sealed interface ChatChunk {
    data class Content(val text: String) : ChatChunk
    data class Thinking(val text: String) : ChatChunk
    data class Tools(val calls: List<ToolCall>) : ChatChunk
    data class Done(val reason: String?, val promptTokens: Int, val outputTokens: Int) : ChatChunk
}

class AiException(message: String, val kind: Kind = Kind.OTHER) : Exception(message) {
    enum class Kind { NETWORK, AUTH, PAYMENT, FORBIDDEN, NOT_FOUND, RATE_LIMIT, SERVER, OTHER }
}

/** Ollama's HTTP protocol, kept free of networking so it can be unit-tested. */
object OllamaProtocol {
    private val json = Json { ignoreUnknownKeys = true }

    /** Parses one line of a streaming /api/chat response (newline-delimited JSON). */
    fun parseLine(line: String): List<ChatChunk> {
        if (line.isBlank()) return emptyList()
        val obj = runCatching { json.parseToJsonElement(line).jsonObject }
            .getOrElse { throw AiException("The AI server sent something unexpected.") }
        (obj["error"] as? JsonPrimitive)?.contentOrNull?.let { throw AiException(it) }
        val out = mutableListOf<ChatChunk>()
        (obj["message"] as? JsonObject)?.let { m ->
            (m["thinking"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { out += ChatChunk.Thinking(it) }
            (m["content"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }?.let { out += ChatChunk.Content(it) }
            (m["tool_calls"] as? JsonArray)?.mapNotNull(::parseToolCall)?.takeIf { it.isNotEmpty() }?.let { out += ChatChunk.Tools(it) }
        }
        if ((obj["done"] as? JsonPrimitive)?.booleanOrNull == true) {
            out += ChatChunk.Done(
                (obj["done_reason"] as? JsonPrimitive)?.contentOrNull,
                (obj["prompt_eval_count"] as? JsonPrimitive)?.intOrNull ?: 0,
                (obj["eval_count"] as? JsonPrimitive)?.intOrNull ?: 0,
            )
        }
        return out
    }

    private fun parseToolCall(el: JsonElement): ToolCall? {
        val f = (el as? JsonObject)?.get("function") as? JsonObject ?: return null
        val name = (f["name"] as? JsonPrimitive)?.contentOrNull ?: return null
        val args = when (val a = f["arguments"]) {
            is JsonObject -> a
            // Some models send the arguments as a JSON string.
            is JsonPrimitive -> a.contentOrNull?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            else -> null
        } ?: JsonObject(emptyMap())
        return ToolCall(name, args)
    }

    fun chatRequest(model: String, messages: List<ChatMessage>, tools: JsonArray?, think: JsonPrimitive?, numCtx: Int?): JsonObject =
        buildJsonObject {
            put("model", model)
            putJsonArray("messages") { messages.forEach { add(it.toJson()) } }
            put("stream", true)
            if (tools != null) put("tools", tools)
            if (think != null) put("think", think)
            putJsonObject("options") {
                put("temperature", 0.2)
                if (numCtx != null) put("num_ctx", numCtx)
            }
            put("keep_alive", "15m")
        }

    fun parseModels(body: String): List<String> =
        ((json.parseToJsonElement(body) as? JsonObject)?.get("models") as? JsonArray).orEmpty().mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            ((o["name"] ?: o["model"]) as? JsonPrimitive)?.contentOrNull
        }

    fun parseCapabilities(body: String): Set<String> =
        ((json.parseToJsonElement(body) as? JsonObject)?.get("capabilities") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()

    fun errorFor(code: Int, body: String?, cloud: Boolean): AiException {
        val server = body?.let { runCatching { (json.parseToJsonElement(it).jsonObject["error"] as? JsonPrimitive)?.contentOrNull }.getOrNull() }
        return when (code) {
            401 -> AiException(
                if (cloud) "Your Ollama API key isn't valid. Create a new one at ollama.com/settings/keys." else "This server needs a key.",
                AiException.Kind.AUTH,
            )
            402 -> AiException("Your Ollama account has no credits left. Add some at ollama.com/settings.", AiException.Kind.PAYMENT)
            403 -> AiException(
                server ?: if (cloud) "Ollama Cloud refused the request. Check your API key, or pick a model your plan includes." else "The server refused the request.",
                AiException.Kind.FORBIDDEN,
            )
            404 -> AiException("That model isn't available${server?.let { " ($it)" } ?: ""}. Pick another one in Settings → AI assistant.", AiException.Kind.NOT_FOUND)
            429 -> AiException("Too many questions at once. Try again in a minute.", AiException.Kind.RATE_LIMIT)
            in 500..599 -> AiException("The AI server had a problem${server?.let { ": $it" } ?: " ($code)"}. Try again.", AiException.Kind.SERVER)
            else -> AiException(server ?: "Unexpected reply from the AI server ($code).")
        }
    }

    /** "192.168.1.5" → "http://192.168.1.5:11434". Accepts pasted URLs with /api or a trailing slash. */
    fun normalizeUrl(raw: String): String {
        var s = raw.trim().trimEnd('/').removeSuffix("/api").trimEnd('/')
        if (s.isEmpty()) return s
        if (!s.contains("://")) s = "http://$s"
        return try {
            val u = URI(s)
            if (u.scheme == "http" && u.port == -1 && u.host != null) "http://${u.host}:11434${u.rawPath.orEmpty()}" else s
        } catch (e: Exception) {
            s
        }
    }
}

/** Minimal Ollama client over HttpURLConnection (no extra dependencies). Works for a local server and ollama.com. */
class OllamaClient(baseUrl: String, private val apiKey: String?) {
    val baseUrl: String = OllamaProtocol.normalizeUrl(baseUrl)
    private val cloud = this.baseUrl.contains("ollama.com")

    suspend fun models(): List<String> = withContext(Dispatchers.IO) { OllamaProtocol.parseModels(request("GET", "/api/tags", null)) }

    suspend fun capabilities(model: String): Set<String> = withContext(Dispatchers.IO) {
        OllamaProtocol.parseCapabilities(request("POST", "/api/show", buildJsonObject { put("model", model) }.toString()))
    }

    /** Streams one chat turn. Cancelling the collector closes the connection. */
    fun chat(body: JsonObject): Flow<ChatChunk> = callbackFlow {
        val c = open("POST", "/api/chat", readTimeoutMs = 180_000)
        val job = launch(Dispatchers.IO) {
            try {
                c.doOutput = true
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = c.responseCode
                if (code !in 200..299) throw OllamaProtocol.errorFor(code, c.errorStream?.bufferedReader()?.use { it.readText() }, cloud)
                c.inputStream.bufferedReader().use { r ->
                    while (true) {
                        val line = r.readLine() ?: break
                        for (chunk in OllamaProtocol.parseLine(line)) send(chunk)
                    }
                }
                close()
            } catch (e: Throwable) {
                close(friendly(e))
            }
        }
        awaitClose {
            job.cancel()
            c.disconnect()
        }
    }

    private fun open(method: String, path: String, readTimeoutMs: Int = 30_000): HttpURLConnection =
        (URL(baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = readTimeoutMs
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, application/x-ndjson")
            // ollama.com rejects Android's default "Dalvik/…" user agent with 403, so name the app.
            setRequestProperty("User-Agent", "PawnBook/${app.pawnbook.BuildConfig.VERSION_NAME} (Android)")
            apiKey?.let { setRequestProperty("Authorization", "Bearer $it") }
        }

    private fun request(method: String, path: String, body: String?): String {
        val c = try {
            open(method, path)
        } catch (e: Exception) {
            throw AiException("That server address doesn't look right.", AiException.Kind.NETWORK)
        }
        try {
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            if (code !in 200..299) throw OllamaProtocol.errorFor(code, c.errorStream?.bufferedReader()?.use { it.readText() }, cloud)
            return c.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Throwable) {
            throw friendly(e)
        } finally {
            c.disconnect()
        }
    }

    private fun friendly(e: Throwable): Throwable = when (e) {
        is AiException, is CancellationException -> e
        is UnknownHostException -> AiException(
            if (cloud) "No internet connection." else "Can't find ${host()}. Check the address in Settings.",
            AiException.Kind.NETWORK,
        )
        is SocketTimeoutException -> AiException("The AI took too long to answer. Try again.", AiException.Kind.NETWORK)
        is ConnectException -> AiException(
            if (cloud) "Can't reach Ollama Cloud. Check your internet."
            else "Can't connect to ${host()}. Is Ollama running on your computer, and is this phone on the same Wi-Fi?",
            AiException.Kind.NETWORK,
        )
        is IOException -> AiException(
            if (cloud) "Connection problem. Check your internet." else "Connection to ${host()} dropped. Is Ollama still running?",
            AiException.Kind.NETWORK,
        )
        else -> AiException(e.message ?: "Something went wrong.")
    }

    private fun host(): String = runCatching { URI(baseUrl).let { "${it.host}:${it.port}" } }.getOrDefault(baseUrl)
}
