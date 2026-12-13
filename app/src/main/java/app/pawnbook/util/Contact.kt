package app.pawnbook.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import app.pawnbook.data.LoanView
import app.pawnbook.domain.DisplayStatus

enum class Tone(val label: String) { FRIENDLY("Friendly"), FIRM("Firm"), FINAL("Final notice") }

/** Phone number normalised for wa.me: assumes India (+91) for bare 10-digit numbers. */
fun intlPhone(raw: String): String {
    val d = raw.digitsOnly()
    return when {
        d.length == 10 -> "91$d"
        d.length == 11 && d.startsWith("0") -> "91" + d.drop(1)
        else -> d
    }
}

fun reminderMessage(v: LoanView, tone: Tone, lender: String): String {
    val s = v.summary
    val name = v.borrower.name.substringBefore(' ')
    val device = v.collateral?.title?.takeIf { it.isNotBlank() }?.let { "your $it" } ?: "your item"
    val sign = if (lender.isNotBlank()) "\n— $lender" else ""
    val due = v.loan.dueDay.fmtDay()
    return when (tone) {
        Tone.FRIENDLY -> when (s.status) {
            DisplayStatus.OVERDUE ->
                "Hi $name, a gentle reminder that the due date ($due) for the amount I gave you has passed. " +
                    "The total to settle today is ${s.totalDue.rupees()} and I'm holding $device. Please let me know when you can clear it 🙏$sign"
            else ->
                "Hi $name, just a reminder that your payment is due on $due. " +
                    "Total to settle: ${s.totalDue.rupees()} (principal ${s.principalOutstanding.rupees()} + interest ${s.interestDue.rupees()}). " +
                    "I'm holding $device until then 🙂$sign"
        }
        Tone.FIRM ->
            "Hi $name, your payment was due on $due. Amount to settle today: ${s.totalDue.rupees()}. " +
                "Interest keeps adding every day, so please clear this at the earliest or tell me when you'll pay.$sign"
        Tone.FINAL ->
            "Hi $name, this is a final reminder. The amount due is ${s.totalDue.rupees()} (due date was $due). " +
                "Please settle or reply within 2 days, otherwise I'll have to take this further regarding $device.$sign"
    }
}

fun openWhatsApp(context: Context, phone: String, text: String) {
    val uri = Uri.parse("https://wa.me/${intlPhone(phone)}?text=${Uri.encode(text)}")
    launch(context, Intent(Intent.ACTION_VIEW, uri))
}

fun openSms(context: Context, phone: String, text: String) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${phone.digitsOnly()}")).putExtra("sms_body", text)
    launch(context, i)
}

fun openDialer(context: Context, phone: String) =
    launch(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:${phone.digitsOnly()}")))

private fun launch(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Toast.makeText(context, "No app found to do that", Toast.LENGTH_SHORT).show()
    }
}
