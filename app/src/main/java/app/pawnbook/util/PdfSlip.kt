package app.pawnbook.util

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestEngine
import java.io.File

/** Renders a one-page loan slip (A5-ish) and returns a share intent. Both parties keep a copy. */
object PdfSlip {
    fun share(context: Context, v: LoanView, lender: String) {
        val file = File(File(context.cacheDir, "slips").apply { mkdirs() }, "Loan-${v.loan.id}-${v.borrower.name.replace(' ', '_')}.pdf")
        write(file, v, lender)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share loan slip").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun write(file: File, v: LoanView, lender: String) {
        val w = 420; val h = 595 // A5 in points
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        val c = page.canvas
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(25, 28, 27); textSize = 11f }
        val bold = Paint(ink).apply { typeface = Typeface.DEFAULT_BOLD }
        val muted = Paint(ink).apply { color = Color.rgb(100, 110, 106); textSize = 9.5f }
        val title = Paint(bold).apply { textSize = 18f; color = Color.rgb(11, 110, 79) }
        val line = Paint().apply { color = Color.rgb(210, 218, 214); strokeWidth = 1f }

        var y = 40f
        c.drawText("LOAN SLIP", 28f, y, title);
        c.drawText("#${v.loan.id.toString().padStart(4, '0')}", w - 28f - bold.measureText("#0000"), y, bold)
        y += 14f
        if (lender.isNotBlank()) c.drawText("Lender: $lender", 28f, y, muted)
        y += 10f; c.drawLine(28f, y, w - 28f, y, line); y += 20f

        fun row(label: String, value: String) {
            c.drawText(label, 28f, y, muted)
            c.drawText(value, 140f, y, ink)
            y += 17f
        }
        fun section(t: String) { y += 6f; c.drawText(t.uppercase(), 28f, y, bold.apply { textSize = 9.5f }); bold.textSize = 11f; y += 15f }

        section("Borrower")
        val b = v.borrower
        row("Name", b.name)
        row("Phone", b.phone)
        listOf("Hostel" to listOf(b.hostel, b.room).filter { it.isNotBlank() }.joinToString(", Room "),
            "Course" to listOf(b.branch, b.year, b.section).filter { it.isNotBlank() }.joinToString(" • "),
            "Roll no." to b.rollNo).filter { it.second.isNotBlank() }.forEach { row(it.first, it.second) }

        v.collateral?.let { cl ->
            section("Item held as security")
            row("Item", cl.title)
            if (cl.imei.isNotBlank()) row("IMEI", cl.imei)
            if (cl.serial.isNotBlank()) row("Serial", cl.serial)
            if (cl.condition.isNotBlank()) row("Condition", cl.condition.take(48))
            if (cl.accessories.isNotBlank()) row("Accessories", cl.accessories.take(48))
        }

        section("Loan terms")
        row("Amount lent", v.summary.totalLent.rupees())
        row("Date given", v.loan.startDay.fmtDay())
        row("Due date", v.loan.dueDay.fmtDay())
        row("Interest", InterestEngine.describeRate(v.loan))
        if (v.loan.penaltyPerDay > 0) row("Late charge", "${v.loan.penaltyPerDay.rupees()} per day after due date")

        section("As of ${todayDay().fmtDay()}")
        row("Principal", v.summary.principalOutstanding.rupees())
        row("Interest due", v.summary.interestDue.rupees())
        c.drawText("Total to settle", 28f, y, bold); c.drawText(v.summary.totalDue.rupees(), 140f, y, bold); y += 20f

        y = h - 100f
        c.drawText("The item will be returned once the total amount above is paid in full.", 28f, y, muted)
        y = h - 55f
        c.drawLine(28f, y, 170f, y, line); c.drawLine(w - 170f, y, w - 28f, y, line)
        c.drawText("Lender", 28f, y + 12f, muted); c.drawText("Borrower", w - 170f, y + 12f, muted)

        doc.finishPage(page)
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
    }
}
