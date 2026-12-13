package app.pawnbook.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import app.pawnbook.data.LoanView
import app.pawnbook.domain.InterestEngine
import java.io.File
import java.time.LocalDate

/** Exports every loan as a spreadsheet-friendly CSV and opens the share sheet. */
object CsvExport {
    private val header = listOf(
        "Loan", "Borrower", "Phone", "Hostel", "Room", "Branch", "Year", "Section", "Status", "Given on", "Due on", "Closed on",
        "Interest rule", "Amount lent", "Paid so far", "Interest earned", "Principal left", "Interest due", "Total due today",
        "Device", "IMEI / serial", "Device value",
    )

    fun build(loans: List<LoanView>): String = buildString {
        appendLine(header.joinToString(",") { esc(it) })
        loans.sortedBy { it.loan.id }.forEach { v ->
            val s = v.summary
            val b = v.borrower
            val row = listOf(
                "#${v.loan.id}", b.name, b.phone, b.hostel, b.room, b.branch, b.year, b.section, s.status.name.lowercase().replace('_', ' '),
                LocalDate.ofEpochDay(v.loan.startDay).toString(), LocalDate.ofEpochDay(v.loan.dueDay).toString(),
                v.loan.closedDay?.let { LocalDate.ofEpochDay(it).toString() }.orEmpty(),
                InterestEngine.describeRate(v.loan).replace("₹", "Rs "),
                s.totalLent.toString(), s.totalPaid.toString(), s.earned.toString(), s.principalOutstanding.toString(),
                s.interestDue.toString(), s.totalDue.toString(),
                v.collateral?.title.orEmpty(), v.collateral?.imei.orEmpty(), (v.collateral?.estimatedValue ?: 0).toString(),
            )
            appendLine(row.joinToString(",") { esc(it) })
        }
    }

    fun share(context: Context, loans: List<LoanView>) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "PawnBook-loans-${LocalDate.now()}.csv")
        // BOM so Excel opens it as UTF-8.
        file.writeText(Char(0xFEFF).toString() + build(loans))
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PawnBook loans")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Export loans").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun esc(v: String): String {
        // Neutralise spreadsheet formulas, then quote.
        val safe = if (v.startsWith("=") || v.startsWith("+") || v.startsWith("@")) "'$v" else v
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
