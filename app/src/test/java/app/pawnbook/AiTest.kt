package app.pawnbook

import app.pawnbook.ai.AiContext
import app.pawnbook.ai.AiException
import app.pawnbook.ai.AiTools
import app.pawnbook.ai.ChatChunk
import app.pawnbook.ai.ChatMessage
import app.pawnbook.ai.Mentions
import app.pawnbook.ai.OllamaProtocol
import app.pawnbook.ai.QuickAnswers
import app.pawnbook.ai.QuickKind
import app.pawnbook.ai.ToolCall
import app.pawnbook.data.AppSettings
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.util.rupees
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OllamaProtocolTest {
    @Test fun parsesContentThinkingAndDone() {
        assertEquals(listOf(ChatChunk.Content("Hel")), OllamaProtocol.parseLine("""{"model":"m","message":{"role":"assistant","content":"Hel"},"done":false}"""))
        assertEquals(listOf(ChatChunk.Thinking("hmm")), OllamaProtocol.parseLine("""{"message":{"role":"assistant","content":"","thinking":"hmm"},"done":false}"""))
        val done = OllamaProtocol.parseLine("""{"message":{"role":"assistant","content":""},"done":true,"done_reason":"stop","prompt_eval_count":812,"eval_count":34}""")
        assertEquals(listOf(ChatChunk.Done("stop", 812, 34)), done)
        assertTrue(OllamaProtocol.parseLine("   ").isEmpty())
    }

    @Test fun parsesToolCallsWithObjectOrStringArguments() {
        val obj = OllamaProtocol.parseLine("""{"message":{"role":"assistant","content":"","tool_calls":[{"function":{"name":"amount_due_on","arguments":{"loan_id":3,"date":"2026-12-20"}}}]},"done":false}""")
        val call = (obj.single() as ChatChunk.Tools).calls.single()
        assertEquals("amount_due_on", call.name)
        assertEquals("3", call.arguments["loan_id"]!!.jsonPrimitive.content)
        val str = OllamaProtocol.parseLine("""{"message":{"content":"","tool_calls":[{"function":{"name":"quote_new_loan","arguments":"{\"amount\":2000,\"days\":20}"}}]}}""")
        assertEquals("2000", (str.single() as ChatChunk.Tools).calls.single().arguments["amount"]!!.jsonPrimitive.content)
    }

    @Test(expected = AiException::class) fun errorLineThrows() {
        OllamaProtocol.parseLine("""{"error":"model 'nope' not found"}""")
    }

    @Test fun buildsChatRequest() {
        val req = OllamaProtocol.chatRequest(
            "gpt-oss:120b",
            listOf(ChatMessage("system", "s"), ChatMessage("assistant", "", listOf(ToolCall("t", buildJsonObject { put("a", 1) }))), ChatMessage("tool", "42", toolName = "t")),
            AiTools.definitions, JsonPrimitive("low"), 8192,
        )
        assertEquals("gpt-oss:120b", req["model"]!!.jsonPrimitive.content)
        assertEquals("low", req["think"]!!.jsonPrimitive.content)
        assertEquals(8192, req["options"]!!.jsonObject["num_ctx"]!!.jsonPrimitive.content.toInt())
        val msgs = req["messages"]!!.jsonArray
        assertEquals("t", msgs[1].jsonObject["tool_calls"]!!.jsonArray[0].jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content)
        assertEquals("t", msgs[2].jsonObject["tool_name"]!!.jsonPrimitive.content)
        assertEquals(2, req["tools"]!!.jsonArray.size)
    }

    @Test fun normalisesServerAddresses() {
        assertEquals("http://192.168.1.5:11434", OllamaProtocol.normalizeUrl("192.168.1.5"))
        assertEquals("http://192.168.1.5:11434", OllamaProtocol.normalizeUrl(" http://192.168.1.5:11434/api/ "))
        assertEquals("http://mac.local:8080", OllamaProtocol.normalizeUrl("mac.local:8080"))
        assertEquals("https://ollama.com", OllamaProtocol.normalizeUrl("https://ollama.com/"))
    }

    @Test fun parsesModelsCapabilitiesAndErrors() {
        assertEquals(listOf("gpt-oss:20b", "gemma4:31b"), OllamaProtocol.parseModels("""{"models":[{"name":"gpt-oss:20b"},{"model":"gemma4:31b"}]}"""))
        assertEquals(setOf("completion", "tools", "thinking"), OllamaProtocol.parseCapabilities("""{"capabilities":["completion","tools","thinking"]}"""))
        assertEquals(AiException.Kind.AUTH, OllamaProtocol.errorFor(401, """{"error":"unauthorized"}""", cloud = true).kind)
        assertTrue(OllamaProtocol.errorFor(401, null, cloud = true).message!!.contains("API key"))
        assertEquals(AiException.Kind.NOT_FOUND, OllamaProtocol.errorFor(404, """{"error":"model not found"}""", cloud = false).kind)
    }
}

class AiToolsTest {
    private val loans = T.portfolio()
    private val policy = InterestPolicy()

    @Test fun amountDueOnMatchesTheEngine() {
        val future = T.TODAY + 7
        val date = LocalDate.ofEpochDay(future).toString()
        val out = AiTools.execute(ToolCall("amount_due_on", buildJsonObject { put("loan_id", 1); put("date", date) }), loans, policy, T.TODAY)
        val v = loans.first { it.loan.id == 1L }
        val expected = InterestEngine.summarize(v.loan, v.events, future).totalDue
        assertTrue(out, out.contains("= ${expected.rupees()} in total"))
        assertTrue(out, out.contains("Mohan Sai"))
    }

    @Test fun acceptsLooseArguments() {
        val date = LocalDate.ofEpochDay(T.TODAY + 3)
        val human = "${date.dayOfMonth} ${date.month.name.lowercase().replaceFirstChar(Char::uppercase).take(3)} ${date.year}"
        val out = AiTools.execute(ToolCall("amount_due_on", buildJsonObject { put("loan_id", "#3"); put("date", human) }), loans, policy, T.TODAY)
        assertTrue(out, out.startsWith("Loan #3 (Ravi Teja)"))
        val q = AiTools.execute(ToolCall("quote_new_loan", buildJsonObject { put("amount", 2000.0); put("days", "20") }), loans, policy, T.TODAY)
        assertTrue(q, q.contains("interest ₹200, total to repay ₹2,200"))
    }

    @Test fun reportsErrorsInsteadOfThrowing() {
        assertTrue(AiTools.execute(ToolCall("amount_due_on", buildJsonObject { put("loan_id", 99); put("date", "2026-12-20") }), loans, policy, T.TODAY).startsWith("Error"))
        assertTrue(AiTools.execute(ToolCall("amount_due_on", buildJsonObject { put("loan_id", 1) }), loans, policy, T.TODAY).startsWith("Error"))
        assertTrue(AiTools.execute(ToolCall("launch_rockets", buildJsonObject { }), loans, policy, T.TODAY).startsWith("Error"))
        assertTrue(AiTools.execute(ToolCall("amount_due_on", buildJsonObject { put("loan_id", 4); put("date", "2026-12-20") }), loans, policy, T.TODAY).contains("already closed"))
    }
}

class AiContextTest {
    private val loans = T.portfolio()

    @Test fun briefingHasTheNumbersButNoPrivateDetails() {
        val text = AiContext.systemPrompt(loans, AppSettings(lenderName = "Jagan"), T.TODAY)
        assertTrue(text, text.contains("#1 Mohan Sai · OVERDUE by 10 days"))
        assertTrue(text, text.contains("to collect today ₹9,000 = principal ₹8,000 + interest ₹800 + late charges ₹200"))
        assertTrue(text.contains("holding Apple MacBook Air M1"))
        assertTrue(text.contains("Jagan lends money"))
        // Never sent to the AI:
        loans.forEach { v ->
            assertFalse("phone leaked", text.contains(v.borrower.phone))
            assertFalse("roll number leaked", text.contains(v.borrower.rollNo))
            v.collateral?.imei?.takeIf { it.isNotBlank() }?.let { assertFalse("IMEI leaked", text.contains(it)) }
        }
    }

    @Test fun redactsNumbersTypedIntoNotes() {
        assertEquals("call [number] after exams", AiContext.redact("call 98765 43210 after exams"))
        assertEquals("IMEI [number]", AiContext.redact("IMEI 356938035643809"))
        assertEquals("room 214", AiContext.redact("room 214"))
    }
}

class QuickAnswersTest {
    private val loans = T.portfolio()

    @Test fun overdueListsTheLateLoansWithAmounts() {
        val a = QuickAnswers.answer(QuickKind.OVERDUE, loans, T.TODAY)
        assertTrue(a.headline, a.headline.startsWith("1 loan is overdue — ₹9,000"))
        assertEquals(1L, a.rows.single().loanId)
    }

    @Test fun summaryAndDevicesAreConsistent() {
        val s = QuickAnswers.answer(QuickKind.SUMMARY, loans, T.TODAY)
        val open = loans.filter { it.outstanding }
        assertTrue(s.headline, s.headline.startsWith("${open.sumOf { it.summary.totalDue }.rupees()} to collect across 3 open loans"))
        assertEquals("You're holding 3 devices.", QuickAnswers.answer(QuickKind.DEVICES, loans, T.TODAY).headline)
    }

    @Test fun earningsIncludeClosedLoanInterest() {
        val e = QuickAnswers.answer(QuickKind.EARNINGS, loans, T.TODAY)
        // ₹800 interest from #1 and ₹300 from #4.
        assertTrue(e.headline, e.headline.contains("₹1,100"))
    }

    @Test fun mentionsFindPeopleAndLoans() {
        assertEquals(listOf("Mohan Sai"), Mentions.borrowers("How much will Mohan's loan be on Friday?", loans).map { it.name })
        assertEquals(listOf("Ravi Teja"), Mentions.borrowers("did ravi teja pay", loans).map { it.name })
        assertTrue(Mentions.borrowers("Who is overdue?", loans).isEmpty())
        val links = Mentions.links("Mohan Sai (#1) owes ₹9,000. Ravi is fine.", loans)
        assertEquals("Loan #1 · Mohan", links[0].label)
        assertEquals(1L, links[0].loanId)
        assertEquals(3L, links[1].loanId) // Ravi has one open loan, so the link goes straight to it
    }
}

class UpdaterTest {
    @Test fun parsesVersionFile() {
        val u = app.pawnbook.update.Updater.parse("""{"versionCode": 6, "versionName": "2.0.6", "notes": "In-app updates"}""")!!
        assertEquals(6, u.versionCode); assertEquals("2.0.6", u.versionName); assertEquals("In-app updates", u.notes)
        assertTrue(u.apkUrl.endsWith("/releases/latest/download/PawnBook.apk"))
        assertEquals(null, app.pawnbook.update.Updater.parse("<html>404</html>"))
        assertEquals(null, app.pawnbook.update.Updater.parse("""{"versionName": "x"}"""))
    }
}
