package app.pawnbook.notify

import app.pawnbook.data.Channel
import app.pawnbook.data.LoanView
import app.pawnbook.data.MessageKind
import app.pawnbook.domain.DisplayStatus
import app.pawnbook.domain.InterestEngine
import app.pawnbook.util.fmtDay
import app.pawnbook.util.relativeDue
import app.pawnbook.util.rupees
import app.pawnbook.util.todayDay

enum class Tone(val label: String) { FRIENDLY("Friendly"), FIRM("Firm"), FINAL("Final notice") }

data class ComposedMessage(val subject: String, val body: String)

/**
 * Builds the messages sent to borrowers. Pure Kotlin, unit-tested.
 * Always pass the loan as it stands *after* the change, so balances are current.
 */
object MessageComposer {

    fun defaultTone(v: LoanView): Tone =
        if (v.summary.status == DisplayStatus.OVERDUE && v.summary.daysToDue <= -8) Tone.FIRM else Tone.FRIENDLY

    fun compose(
        kind: MessageKind,
        v: LoanView,
        lender: String,
        channel: Channel,
        amount: Long = 0,
        eventDay: Long = todayDay(),
        tone: Tone = defaultTone(v),
        today: Long = todayDay(),
    ): ComposedMessage {
        val sms = channel == Channel.SMS
        val s = v.summary
        val loan = v.loan
        val name = v.borrower.firstName
        val device = v.collateral
        val item = device?.shortTitle
        val sign = lender.trim().takeIf { it.isNotBlank() }?.let { if (sms) " - $it" else "\n— $it" }.orEmpty()
        val due = loan.dueDay.fmtDay()
        val on = if (eventDay == today) "today" else "on ${eventDay.fmtDay()}"
        val balance = "${s.totalDue.rupees()} (principal ${s.principalOutstanding.rupees()} + interest ${s.interestDue.rupees()})"

        val (subject, body) = when (kind) {
            MessageKind.LOAN_CREATED -> {
                val atDue = InterestEngine.summarize(loan, v.events, loan.dueDay).totalDue
                val rate = InterestEngine.describeRate(loan)
                val imei = device?.imei?.takeIf { it.length >= 4 }?.let { " (IMEI ending ${it.takeLast(4)})" }.orEmpty()
                "Loan details – ${s.totalLent.rupees()} (due $due)" to if (sms) {
                    "Hi $name, you've received ${s.totalLent.rupees()} from me on ${loan.startDay.fmtDay()}. Due date: $due " +
                        "(${atDue.rupees()} incl. interest of $rate)." +
                        (item?.let { " Your $it stays with me until then." } ?: "") + sign
                } else buildString {
                    append("Hi $name, here are the details of the money I gave you:\n\n")
                    append("• Amount: ${s.totalLent.rupees()} on ${loan.startDay.fmtDay()}\n")
                    append("• Due date: $due\n")
                    append("• Interest: $rate\n")
                    if (loan.penaltyPerDay > 0) append("• Late charge: ${loan.penaltyPerDay.rupees()} per day after the due date\n")
                    append("• To repay by the due date: ${atDue.rupees()}\n")
                    if (device != null) append("• Kept with me as security: ${device.title}$imei\n")
                    append("\n")
                    if (item != null) append("I'll return your $item once it's fully repaid. ")
                    append("Please keep this message for your records.")
                    append(sign)
                }
            }

            MessageKind.PAYMENT -> {
                val cleared = s.totalDue <= 0
                "Payment received – ${amount.rupees()}" to if (sms) {
                    if (cleared) "Hi $name, received ${amount.rupees()} $on, thank you. That clears the full amount" +
                        (item?.let { "; I'll return your $it" } ?: "") + ".$sign"
                    else "Hi $name, received ${amount.rupees()} $on, thank you. Balance: ${s.totalDue.rupees()}, due $due.$sign"
                } else {
                    "Hi $name, I've received ${amount.rupees()} $on. Thank you!\n\n" +
                        (if (cleared) "That clears the full amount." + (item?.let { " I'll return your $it." } ?: "")
                        else "Balance to settle: $balance\nDue date: $due") + sign
                }
            }

            MessageKind.TOPUP ->
                "Additional amount – ${amount.rupees()}" to if (sms) {
                    "Hi $name, gave you ${amount.rupees()} more $on. Total to repay now: ${s.totalDue.rupees()}, due $due.$sign"
                } else {
                    "Hi $name, I've given you another ${amount.rupees()} $on.\n\n" +
                        "You now owe $balance.\nDue date: $due$sign"
                }

            MessageKind.EXTENSION ->
                "New due date – $due" to if (sms) {
                    "Hi $name, as agreed your due date is now $due. Amount to settle today: ${s.totalDue.rupees()} (interest continues).$sign"
                } else {
                    "Hi $name, as agreed, your due date is now $due.\n\n" +
                        "Interest continues until it's repaid. The amount to settle today is ${s.totalDue.rupees()}.$sign"
                }

            MessageKind.SETTLED -> {
                val returned = device?.let { if (sms) ", and your $item has been returned" else ", and your ${it.title} has been returned" }.orEmpty()
                "Loan settled – thank you" to if (sms) {
                    "Hi $name, thanks! Your loan is fully settled (${s.totalPaid.rupees()} received)$returned.$sign"
                } else {
                    "Hi $name, thank you! Your loan is fully settled — ${s.totalPaid.rupees()} received in total$returned. 🙏$sign"
                }
            }

            MessageKind.REMINDER -> {
                val d = s.daysToDue
                "Payment reminder – ${s.totalDue.rupees()} due $due" to when {
                    d > 0 -> "Hi $name, a friendly reminder: ${s.totalDue.rupees()} is due on $due (${relativeDue(d)})." +
                        (item?.let { " I'm holding your $it until then." } ?: "") + sign
                    d == 0 -> "Hi $name, just a reminder that ${s.totalDue.rupees()} is due today." +
                        (item?.let { " Once it's paid you can collect your $it." } ?: "") + sign
                    else -> when (tone) {
                        Tone.FRIENDLY ->
                            "Hi $name, a gentle reminder that your payment was due on $due (${-d} day${if (d == -1) "" else "s"} ago). " +
                                "The amount to settle today is ${s.totalDue.rupees()}. Please let me know when you can pay${if (sms) "." else " 🙏"}$sign"
                        Tone.FIRM ->
                            "Hi $name, your payment was due on $due. Amount to settle today: ${s.totalDue.rupees()}. " +
                                "${if (loan.penaltyPerDay > 0) "Interest and late charges keep" else "Interest keeps"} adding up, so please clear it soon or tell me when you'll pay.$sign"
                        Tone.FINAL ->
                            "Hi $name, this is a final reminder. ${s.totalDue.rupees()} has been due since $due. " +
                                "Please settle it or reply within 2 days so we can sort this out${item?.let { " about your $it" } ?: ""}.$sign"
                    }
                }
            }
        }
        return ComposedMessage(subject, if (sms) smsSafe(body) else body)
    }

    /**
     * Keeps SMS in the GSM-7 alphabet where possible (160 characters per part instead of 70):
     * replaces ₹, bullets, dashes and curly quotes, and drops emoji. Letters in other scripts
     * (e.g. a name typed in Telugu) are kept.
     */
    fun smsSafe(text: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when {
                cp == '₹'.code -> sb.append("Rs ")
                cp == '•'.code -> sb.append('-')
                cp == '—'.code || cp == '–'.code -> sb.append('-')
                cp == '‘'.code || cp == '’'.code -> sb.append('\'')
                cp == '“'.code || cp == '”'.code -> sb.append('"')
                cp == '…'.code -> sb.append("...")
                cp == '\n'.code || cp == '\r'.code -> sb.append('\n')
                cp in 0x20..0x7E -> sb.appendCodePoint(cp)
                cp in GSM_EXTRA -> sb.appendCodePoint(cp)
                Character.isLetterOrDigit(cp) -> sb.appendCodePoint(cp)
                // Vowel signs in Indic scripts are combining marks; keep them so names stay intact.
                // Variation selectors (left behind by emoji) are dropped.
                cp !in 0xFE00..0xFE0F && Character.getType(cp).let {
                    it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt()
                } -> sb.appendCodePoint(cp)
                else -> Unit // emoji and other symbols
            }
        }
        return sb.toString().replace(Regex(" {2,}"), " ").replace(Regex(" +([.,;:!?])"), "$1").trim()
    }

    private val GSM_EXTRA = "£¥èéùìòÇØøÅåΔΦΓΛΩΠΨΣΘΞÆæßÉÄÖÑÜ§¿äöñüà¡€".map { it.code }.toSet()
}

/** When a borrower gets an automatic SMS reminder: 3 days before, on the due date, then 1, 4, 7… days late (up to 60). */
object BorrowerReminderPolicy {
    fun shouldRemind(daysToDue: Int): Boolean =
        daysToDue == 3 || daysToDue == 0 || (daysToDue < 0 && -daysToDue <= 60 && (-daysToDue - 1) % 3 == 0)
}
