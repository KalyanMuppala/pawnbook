package app.pawnbook.ai

import app.pawnbook.data.LoanStatus
import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.util.fmtDay
import app.pawnbook.util.rupees
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Tools the model can call so that every rupee in an answer comes from the interest engine. */
object AiTools {

    val definitions: JsonArray = buildJsonArray {
        addJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", "amount_due_on")
                put(
                    "description",
                    "Exact amount needed to settle an open loan on a given date (past or future), assuming no more payments. " +
                        "Use for questions like 'how much will he owe on Friday' or 'what if he pays on the 20th'.",
                )
                putJsonObject("parameters") {
                    put("type", "object")
                    putJsonObject("properties") {
                        putJsonObject("loan_id") { put("type", "integer"); put("description", "The loan number, e.g. 3 for #3") }
                        putJsonObject("date") { put("type", "string"); put("description", "The date as YYYY-MM-DD") }
                    }
                    putJsonArray("required") { add(JsonPrimitive("loan_id")); add(JsonPrimitive("date")) }
                }
            }
        }
        addJsonObject {
            put("type", "function")
            putJsonObject("function") {
                put("name", "quote_new_loan")
                put("description", "Interest and total repayment for a hypothetical new loan, using the lender's interest rules.")
                putJsonObject("parameters") {
                    put("type", "object")
                    putJsonObject("properties") {
                        putJsonObject("amount") { put("type", "integer"); put("description", "Amount to lend, in rupees") }
                        putJsonObject("days") { put("type", "integer"); put("description", "How many days until it is repaid") }
                    }
                    putJsonArray("required") { add(JsonPrimitive("amount")); add(JsonPrimitive("days")) }
                }
            }
        }
    }

    fun execute(call: ToolCall, loans: List<LoanView>, policy: InterestPolicy, today: Long): String = try {
        when (call.name) {
            "amount_due_on" -> amountDueOn(call.arguments, loans, today)
            "quote_new_loan" -> quote(call.arguments, policy, today)
            else -> "Error: unknown tool ${call.name}."
        }
    } catch (e: IllegalArgumentException) {
        "Error: ${e.message}"
    }

    private fun amountDueOn(args: JsonObject, loans: List<LoanView>, today: Long): String {
        val id = long(args, "loan_id") ?: throw IllegalArgumentException("loan_id is missing.")
        val v = loans.firstOrNull { it.loan.id == id } ?: throw IllegalArgumentException("there is no loan #$id.")
        val day = date(args, "date") ?: throw IllegalArgumentException("date is missing or not in YYYY-MM-DD format.")
        if (v.loan.status == LoanStatus.CLOSED) return "Loan #$id (${v.borrower.name}) is already closed; it was settled on ${(v.loan.closedDay ?: v.loan.dueDay).fmtDay()}."
        if (day < v.loan.startDay) throw IllegalArgumentException("that date is before loan #$id started (${v.loan.startDay.fmtDay()}).")
        val s = InterestEngine.summarize(v.loan, v.events, day)
        val parts = buildString {
            append("principal ${s.principalOutstanding.rupees()} + interest ${s.interestOnlyDue.rupees()}")
            if (s.penalty > 0) append(" + late charges ${s.penalty.rupees()}")
        }
        return "Loan #$id (${v.borrower.name}) settled on ${day.fmtDay()} with no more payments: $parts = ${s.totalDue.rupees()} in total. " +
            "Today it is ${v.summary.totalDue.rupees()}. Due date: ${v.loan.dueDay.fmtDay()}."
    }

    private fun quote(args: JsonObject, policy: InterestPolicy, today: Long): String {
        val amount = long(args, "amount")?.takeIf { it > 0 } ?: throw IllegalArgumentException("amount must be a positive number of rupees.")
        val days = long(args, "days")?.toInt()?.takeIf { it in 1..3650 } ?: throw IllegalArgumentException("days must be between 1 and 3650.")
        val r = policy.resolve(amount)
        val s = InterestEngine.quote(policy, amount, days, today)
        return "A new loan of ${amount.rupees()} for $days day${if (days == 1) "" else "s"} at ${InterestEngine.describe(r.mode, r.rate, r.periodDays, 0)}: " +
            "interest ${s.interestDue.rupees()}, total to repay ${s.totalDue.rupees()} on ${(today + days).fmtDay()}."
    }

    /** Accepts 2000, 2000.0, "2,000", "₹2,000" or "#3". */
    private fun long(args: JsonObject, key: String): Long? {
        val p = args[key] as? JsonPrimitive ?: return null
        p.doubleOrNull?.let { return it.toLong() }
        return p.contentOrNull?.replace(Regex("[^0-9.]"), "")?.toDoubleOrNull()?.toLong()
    }

    private val patterns = listOf("d MMM yyyy", "d MMMM yyyy", "dd-MM-yyyy", "dd/MM/yyyy", "d/M/yyyy", "yyyy/MM/dd")
        .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    private fun date(args: JsonObject, key: String): Long? {
        val raw = (args[key] as? JsonPrimitive)?.contentOrNull?.trim() ?: return null
        runCatching { return LocalDate.parse(raw.take(10)).toEpochDay() }
        for (f in patterns) runCatching { return LocalDate.parse(raw, f).toEpochDay() }
        return null
    }
}
