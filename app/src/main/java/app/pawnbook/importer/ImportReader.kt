package app.pawnbook.importer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Text pulled out of one file. [table] is true when it came from a spreadsheet (tab-separated rows). */
data class ImportSource(val name: String, val text: String, val table: Boolean = false, val isBackup: Boolean = false)

/** Reads old records into text: spreadsheets, Word, text, PDFs and photos (on-device OCR), and ZIPs of those. */
object ImportReader {
    private const val MAX_PAGES = 30

    suspend fun read(context: Context, uri: Uri, onStep: (String) -> Unit): List<ImportSource> = withContext(Dispatchers.IO) {
        val name = displayName(context, uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't open $name")
        readBytes(context, name, bytes, onStep)
    }

    private suspend fun readBytes(context: Context, name: String, bytes: ByteArray, onStep: (String) -> Unit): List<ImportSource> {
        val ext = name.substringAfterLast('.', "").lowercase()
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        return when {
            ext == "xlsx" || (isZip && hasEntry(bytes, "xl/workbook.xml")) -> { onStep("Reading $name"); listOf(ImportSource(name, xlsx(bytes), table = true)) }
            ext == "docx" || (isZip && hasEntry(bytes, "word/document.xml")) -> { onStep("Reading $name"); listOf(ImportSource(name, docx(bytes))) }
            isZip && hasEntry(bytes, "data.json") -> listOf(ImportSource(name, "", isBackup = true))
            isZip || ext == "zip" -> zip(context, bytes, onStep)
            ext == "pdf" || bytes.startsWith("%PDF") -> pdf(context, name, bytes, onStep)
            ext in setOf("jpg", "jpeg", "png", "webp", "heic", "bmp") || looksLikeImage(bytes) -> {
                onStep("Reading the photo $name")
                val bmp = decode(bytes) ?: error("Couldn't open the photo $name")
                listOf(ImportSource(name, ocr(bmp)))
            }
            else -> {
                onStep("Reading $name")
                val text = bytes.decodeToString().removePrefix("\uFEFF")
                listOf(ImportSource(name, text, table = ext in setOf("csv", "tsv") || ImportParser.looksLikeTable(text)))
            }
        }
    }

    private fun ByteArray.startsWith(s: String) = size >= s.length && s.indices.all { this[it] == s[it].code.toByte() }
    private fun looksLikeImage(b: ByteArray) = (b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()) || b.startsWith("\u0089PNG")

    private fun hasEntry(bytes: ByteArray, entry: String): Boolean =
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> generateSequence { z.nextEntry }.any { it.name == entry } }

    private suspend fun zip(context: Context, bytes: ByteArray, onStep: (String) -> Unit): List<ImportSource> {
        val files = mutableListOf<Pair<String, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            generateSequence { z.nextEntry }.forEach { e ->
                if (!e.isDirectory && !e.name.startsWith("__MACOSX") && files.size < 50) files += File(e.name).name to z.readBytes()
            }
        }
        return files.flatMap { (n, b) -> runCatching { readBytes(context, n, b, onStep) }.getOrDefault(emptyList()) }
    }

    // ---------- PDF and photos: on-device OCR ----------

    private suspend fun pdf(context: Context, name: String, bytes: ByteArray, onStep: (String) -> Unit): List<ImportSource> {
        val tmp = File(context.cacheDir, "import.pdf").apply { writeBytes(bytes) }
        val text = StringBuilder()
        try {
            ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    val pages = minOf(r.pageCount, MAX_PAGES)
                    for (i in 0 until pages) {
                        onStep("Reading $name · page ${i + 1} of $pages")
                        r.openPage(i).use { p ->
                            val scale = 1800f / maxOf(p.width, p.height)
                            val bmp = Bitmap.createBitmap((p.width * scale).toInt(), (p.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            text.appendLine(ocr(bmp))
                            bmp.recycle()
                        }
                    }
                }
            }
        } finally {
            tmp.delete()
        }
        return listOf(ImportSource(name, text.toString()))
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / sample > 2400) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Recognises text and rebuilds it row by row, so a photographed ledger keeps one loan per line. */
    private suspend fun ocr(bmp: Bitmap): String {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val result = try {
            suspendCancellableCoroutine { cont ->
                client.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally {
            client.close()
        }
        data class L(val text: String, val top: Int, val bottom: Int, val left: Int)
        val lines = result.textBlocks.flatMap { b -> b.lines.mapNotNull { l -> l.boundingBox?.let { L(l.text, it.top, it.bottom, it.left) } } }
            .sortedBy { (it.top + it.bottom) / 2 }
        val rows = mutableListOf<MutableList<L>>()
        for (l in lines) {
            val mid = (l.top + l.bottom) / 2
            val row = rows.lastOrNull()?.takeIf { r -> r.any { mid in it.top..it.bottom } }
            if (row != null) row += l else rows += mutableListOf(l)
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.left }.joinToString("  ") { it.text } }
    }

    // ---------- Office files ----------

    private fun entries(bytes: ByteArray, wanted: (String) -> Boolean): Map<String, ByteArray> {
        val out = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> generateSequence { z.nextEntry }.forEach { e -> if (wanted(e.name)) out[e.name] = z.readBytes() } }
        return out
    }

    /** First worksheet of an .xlsx as tab-separated text. Excel dates come through as serial numbers. */
    fun xlsx(bytes: ByteArray): String {
        val e = entries(bytes) { it == "xl/sharedStrings.xml" || it == "xl/worksheets/sheet1.xml" }
        val shared = mutableListOf<String>()
        e["xl/sharedStrings.xml"]?.let { xml ->
            val p = parser(xml)
            var cur: StringBuilder? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                when {
                    p.eventType == XmlPullParser.START_TAG && p.name == "si" -> cur = StringBuilder()
                    p.eventType == XmlPullParser.TEXT && cur != null -> cur.append(p.text)
                    p.eventType == XmlPullParser.END_TAG && p.name == "si" -> { shared += cur.toString(); cur = null }
                }
            }
        }
        val sheet = e["xl/worksheets/sheet1.xml"] ?: return ""
        val rows = sortedMapOf<Int, MutableMap<Int, String>>()
        val p = parser(sheet)
        var ref = ""; var type = ""; var value = StringBuilder(); var inValue = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "c" -> { ref = p.getAttributeValue(null, "r").orEmpty(); type = p.getAttributeValue(null, "t").orEmpty(); value = StringBuilder() }
                    "v", "t" -> inValue = true
                }
                XmlPullParser.TEXT -> if (inValue) value.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val text = if (type == "s") shared.getOrNull(value.toString().toIntOrNull() ?: -1).orEmpty() else value.toString()
                        val col = ref.takeWhile { it.isLetter() }.fold(0) { a, ch -> a * 26 + (ch.uppercaseChar() - 'A' + 1) } - 1
                        val row = ref.dropWhile { it.isLetter() }.toIntOrNull() ?: continue
                        if (col >= 0) rows.getOrPut(row) { mutableMapOf() }[col] = text.replace('\t', ' ').replace('\n', ' ')
                    }
                }
            }
        }
        val width = (rows.values.flatMap { it.keys }.maxOrNull() ?: -1) + 1
        return rows.values.joinToString("\n") { r -> (0 until width).joinToString("\t") { r[it].orEmpty() } }
    }

    /** Paragraph text of a .docx (tables come out one row per line). */
    fun docx(bytes: ByteArray): String {
        val xml = entries(bytes) { it == "word/document.xml" }["word/document.xml"] ?: return ""
        val sb = StringBuilder()
        val p = parser(xml)
        var inText = false
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            when (p.eventType) {
                XmlPullParser.START_TAG -> when (p.name) { "w:t", "t" -> inText = true; "w:tab", "tab" -> sb.append('\t'); "w:tc", "tc" -> if (sb.isNotEmpty() && sb.last() != '\n') sb.append('\t') }
                XmlPullParser.TEXT -> if (inText) sb.append(p.text)
                XmlPullParser.END_TAG -> when (p.name) { "w:t", "t" -> inText = false; "w:p", "p" -> sb.append('\n'); "w:tr", "tr" -> sb.append('\n') }
            }
        }
        return sb.toString().replace(Regex("\t\n"), "\n").replace(Regex("\n{2,}"), "\n")
    }

    private fun parser(xml: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        setInput(ByteArrayInputStream(xml), "UTF-8")
    }

    private fun displayName(context: Context, uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment ?: "file"
}
