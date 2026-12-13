package app.pawnbook.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One loan found in an old record. Anything not found stays empty for the lender to fill in. */
data class DraftLoan(
    val key: Long,
    val name: String = "",
    val phone: String = "",
    val amount: Long? = null,
    val startDay: Long? = null,
    val dueDay: Long? = null,
    val paid: Long = 0,
    val device: String = "",
    val imei: String = "",
    val hostel: String = "",
    val notes: String = "",
    val closed: Boolean = false,
    val include: Boolean = true,
    val source: String = "",
) {
    val missing: List<String>
        get() = buildList {
            if (name.isBlank()) add("name")
            if (amount == null || amount <= 0) add("amount")
            if (phone.filter(Char::isDigit).length < 10) add("phone")
            if (startDay == null) add("date given")
            if (dueDay == null && !closed) add("due date")
        }

    /** Can be saved: a name and an amount are the minimum. Everything else gets a sensible default. */
    val importable: Boolean get() = name.isNotBlank() && (amount ?: 0) > 0
}

/** Turns old records (spreadsheets, notes, AI output) into [DraftLoan]s. Pure Kotlin, unit-tested. */
object ImportParser {
    private var seq = 1L
    private fun next() = seq++

    // ---------- Spreadsheets ----------

    private val columns = linkedMapOf(
        "name" to listOf("borrower", "name", "person", "friend", "customer", "student"),
        "phone" to listOf("phone", "mobile", "contact", "number", "cell", "whatsapp"),
        "amount" to listOf("amount lent", "amount", "principal", "lent", "given", "loan", "money", "rs", "₹"),
        "start" to listOf("given on", "date given", "start", "lent on", "loan date", "date", "taken"),
        "due" to listOf("due on", "due date", "due", "return", "repay by", "deadline"),
        "paid" to listOf("paid so far", "paid", "repaid", "received", "returned amount", "collected"),
        "device" to listOf("device", "item", "collateral", "security", "pledge", "kept", "mobile model", "model"),
        "imei" to listOf("imei", "serial"),
        "hostel" to listOf("hostel", "block", "room"),
        "notes" to listOf("notes", "note", "remarks", "comment", "details"),
        "status" to listOf("status", "closed", "settled", "state"),
    )

    fun looksLikeTable(text: String): Boolean {
        val lines = text.lines().filter { it.isNotBlank() }.take(6)
        if (lines.size < 2) return false
        val d = delimiter(lines.first())
        return d != null && lines.all { it.count { c -> c == d } >= 1 }
    }

    private fun delimiter(line: String): Char? = listOf('\t', ',', ';', '|').maxByOrNull { d -> line.count { it == d } }?.takeIf { d -> line.count { it == d } >= 1 }

    fun splitRow(line: String, d: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == d && !quoted -> { out += sb.toString().trim(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString().trim()
        return out.map { it.removePrefix("\uFEFF").removePrefix("'") }
    }

    fun fromTable(text: String, today: Long, source: String = ""): List<DraftLoan> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val d = delimiter(lines.first()) ?: return emptyList()
        val header = splitRow(lines.first(), d).map { it.lowercase() }
        // Exact header names first, then partial matches; each column is used once.
        val map = mutableMapOf<String, Int>()
        for (exact in listOf(true, false)) {
            columns.forEach { (field, names) ->
                if (field in map) return@forEach
                for (n in names) {
                    val idx = header.indices.firstOrNull { i ->
                        i !in map.values && header[i].let { h -> if (exact) h == n else h.startsWith(n) || h.contains(" $n") || h.contains(n) && n.length > 3 }
                    }
                    if (idx != null) { map[field] = idx; break }
                }
            }
        }
        if ("name" !in map || "amount" !in map) return emptyList()
        return lines.drop(1).map { splitRow(it, d) }.mapNotNull { row ->
            fun col(f: String) = map[f]?.let { row.getOrNull(it) }.orEmpty()
            val name = col("name").trim()
            if (name.isBlank()) return@mapNotNull null
            val status = col("status").lowercase()
            DraftLoan(
                key = next(), name = name, phone = phone(col("phone")),
                amount = money(col("amount")), startDay = date(col("start"), today), dueDay = date(col("due"), today),
                paid = money(col("paid")) ?: 0, device = col("device"), imei = col("imei"), hostel = col("hostel"), notes = col("notes"),
                closed = status.contains("clos") || status.contains("settl") || status == "paid" || status == "yes" || status == "done",
                source = source,
            )
        }
    }

    // ---------- Free text (notes, OCR of a notebook) ----------

    private val phoneRe = Regex("(?<!\\d)(?:\\+?91[\\s-]?)?[6-9]\\d{4}[\\s-]?\\d{5}(?!\\d)")
    private val moneyRe = Regex("(?i)(?:₹|rs\\.?|inr)\\s*([\\d,]+(?:\\.\\d+)?)|([\\d,]{3,})(?:\\s*(?:/-|rs|rupees))?")

    /** Best effort, one loan per line: "Ravi 9876543210 5000 12/11/2025 due 12/12/2025 iPhone 11". */
    fun fromText(text: String, today: Long, source: String = ""): List<DraftLoan> =
        text.lines().map { it.trim() }.filter { it.length >= 4 }.mapNotNull { line ->
            val ph = phoneRe.find(line)?.value
            var rest = if (ph != null) line.replace(ph, " ") else line
            val dates = dateRe.findAll(rest).map { it.value }.toList()
            dates.forEach { rest = rest.replace(it, " ") }
            val amt = moneyRe.findAll(rest).mapNotNull { m -> money(m.groupValues[1].ifBlank { m.groupValues[2] }) }.firstOrNull { it >= 50 }
                ?: return@mapNotNull null
            val name = Regex("^[\\p{L}][\\p{L} .']{1,40}").find(line.trim())?.value?.trim()
                ?.split(Regex("\\s+"))?.takeWhile { w -> w.lowercase() !in stopWords }?.take(3)?.joinToString(" ").orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val lower = line.lowercase()
            val dueIdx = Regex("due|return|by\\b").find(lower)?.range?.first
            val parsed = dates.mapNotNull { s -> date(s, today)?.let { s to it } }
            val due = parsed.firstOrNull { dueIdx != null && line.indexOf(it.first) > dueIdx }?.second ?: parsed.getOrNull(1)?.second
            val start = parsed.firstOrNull { it.second != due }?.second
            DraftLoan(
                key = next(), name = name.replaceFirstChar { it.uppercase() }, phone = ph?.let(::phone).orEmpty(), amount = amt,
                startDay = start, dueDay = due, device = deviceIn(line),
                closed = Regex("\\b(closed|settled|returned|cleared|paid back)\\b").containsMatchIn(lower),
                notes = line.take(200), source = source,
            )
        }

    private val stopWords = setOf("rs", "rs.", "inr", "took", "taken", "borrowed", "given", "gave", "lent", "for", "on", "due", "phone", "mobile", "paid")
    private val devices = listOf("iphone", "macbook", "laptop", "ipad", "tablet", "watch", "airpods", "earbuds", "oneplus", "samsung", "redmi", "realme", "vivo", "oppo", "pixel", "camera", "ps5", "bike", "phone")
    private fun deviceIn(line: String): String {
        val l = line.lowercase()
        val d = devices.firstOrNull { l.contains(it) } ?: return ""
        val i = l.indexOf(d)
        return line.substring(i).split(Regex("[,;|]")).first().split(Regex("\\s+")).take(3).joinToString(" ").trim()
    }

    // ---------- AI output ----------

    /** Prompt for the model; it must reply with a JSON array only. */
    fun aiPrompt(text: String, today: LocalDate): String = """
        Below is text from an old record of money lent to friends (a spreadsheet, notes or a scanned notebook page).
        Extract every loan. Reply with ONLY a JSON array, no other words. Each item:
        {"name": string, "phone": string, "amount": number, "given_on": "YYYY-MM-DD", "due_on": "YYYY-MM-DD", "paid": number, "device": string, "imei": string, "hostel": string, "notes": string, "closed": boolean}
        Use "" or 0 when something isn't in the text. Don't invent anything. Amounts are in rupees. Today is $today; dates without a year are in the last 12 months.

        TEXT:
        $text
    """.trimIndent()

    fun fromAiJson(reply: String, today: Long, source: String = ""): List<DraftLoan> {
        val start = reply.indexOf('[')
        val end = reply.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val arr = runCatching { Json.parseToJsonElement(reply.substring(start, end + 1)) as? JsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val name = str("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            DraftLoan(
                key = next(), name = name, phone = phone(str("phone")), amount = money(str("amount")),
                startDay = date(str("given_on"), today), dueDay = date(str("due_on"), today), paid = money(str("paid")) ?: 0,
                device = str("device"), imei = str("imei"), hostel = str("hostel"), notes = str("notes"),
                closed = (o["closed"] as? JsonPrimitive)?.booleanOrNull == true, source = source,
            )
        }
    }

    // ---------- Values ----------

    fun money(raw: String): Long? {
        val cleaned = raw.replace(Regex("(?i)rs\\.?|inr|₹|/-|,|\\s"), "")
        val v = Regex("\\d+(?:\\.\\d+)?").find(cleaned)?.value?.toDoubleOrNull() ?: return null
        return v.toLong().takeIf { it > 0 }
    }

    fun phone(raw: String): String {
        val d = raw.filter(Char::isDigit)
        return when {
            d.length == 12 && d.startsWith("91") -> d.drop(2)
            d.length == 11 && d.startsWith("0") -> d.drop(1)
            d.length in 10..13 -> d
            else -> ""
        }
    }

    private val dateRe = Regex("(?i)\\b(?:\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}[/.-]\\d{1,2}[/.-]\\d{2,4}|\\d{1,2}(?:st|nd|rd|th)?\\s+(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?(?:,?\\s+\\d{4})?)\\b")
    private fun fmt(vararg p: String) = p.map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
    private val withYear = fmt("yyyy-M-d", "d/M/yyyy", "d-M-yyyy", "d.M.yyyy", "d/M/yy", "d-M-yy", "d.M.yy", "d MMM yyyy", "d MMMM yyyy", "d MMM, yyyy", "d MMMM, yyyy", "MMM d yyyy", "MMM d, yyyy")
    private val noYear = fmt("d MMM", "d MMMM", "MMM d", "d/M")

    /** Indian day-first dates. A date without a year is taken as the most recent such date (allowing a month ahead). */
    fun date(raw: String, today: Long): Long? {
        val s = raw.trim().replace(Regex("(?i)(\\d)(st|nd|rd|th)"), "$1").replace(Regex("\\s+"), " ")
            .split(" ").joinToString(" ") { w -> if (w.length > 2 && w.all { it.isLetter() }) w.lowercase().replaceFirstChar(Char::uppercase) else w }
        if (s.isEmpty()) return null
        // Excel stores dates as days since 1899-12-30.
        Regex("^\\d{5}(?:\\.\\d+)?$").find(s)?.let { m -> m.value.toDouble().toLong().takeIf { it in 30_000..60_000 }?.let { return it - 25_569 } }
        withYear.forEach { f -> runCatching { return LocalDate.parse(s, f).toEpochDay() } }
        val t = LocalDate.ofEpochDay(today)
        noYear.forEach { f ->
            runCatching {
                val d = java.time.MonthDay.parse(s, f).atYear(t.year)
                return (if (d.isAfter(t.plusMonths(1))) d.minusYears(1) else d).toEpochDay()
            }
        }
        return null
    }
}
