package app.pawnbook

import app.pawnbook.data.Channel
import app.pawnbook.data.EventType
import app.pawnbook.data.LoanEvent
import app.pawnbook.data.LoanStatus
import app.pawnbook.data.MessageKind
import app.pawnbook.notify.BorrowerReminderPolicy
import app.pawnbook.notify.MessageComposer
import app.pawnbook.notify.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageComposerTest {
    private val ravi = T.borrower(1, "Ravi Teja")

    private fun gsm7(text: String) = text.all { it.code in 0x20..0x7E || it == '\n' }

    @Test fun loanCreatedHasTermsDeviceAndSignature() {
        val loan = T.loan(1, 1, 5000, startAgo = 0, dueIn = 30)
        val v = T.view(loan, ravi, T.phone())
        val m = MessageComposer.compose(MessageKind.LOAN_CREATED, v, "Jagan", Channel.WHATSAPP, 5000, today = T.TODAY)
        assertTrue(m.body, m.body.contains("₹5,000"))
        assertTrue(m.body.contains("₹5,500")) // repay by the due date: 1 month at ₹10 per ₹100
        assertTrue(m.body.contains("Apple iPhone 13"))
        assertTrue(m.body.contains("IMEI ending 3809"))
        assertTrue(m.body.endsWith("— Jagan"))
        assertTrue(m.subject.startsWith("Loan details"))
    }

    @Test fun smsIsShortAndGsmSafe() {
        val loan = T.loan(1, 1, 5000, startAgo = 30, dueIn = 0)
        val v = T.view(loan, ravi, T.phone(), listOf(T.pay(1, 3000, 0)))
        val m = MessageComposer.compose(MessageKind.PAYMENT, v, "Jagan", Channel.SMS, 3000, eventDay = T.TODAY, today = T.TODAY)
        assertTrue(m.body, gsm7(m.body))
        assertTrue(m.body, m.body.contains("Rs 3,000"))
        assertTrue(m.body, m.body.contains("Balance: Rs 2,500"))
        assertTrue(m.body.length <= 160)
        assertTrue(m.body.endsWith("- Jagan"))
    }

    @Test fun paymentThatClearsEverythingSaysSo() {
        val loan = T.loan(1, 1, 5000, startAgo = 30, dueIn = 0)
        val v = T.view(loan, ravi, T.phone(), listOf(T.pay(1, 5500, 0)))
        val m = MessageComposer.compose(MessageKind.PAYMENT, v, "", Channel.WHATSAPP, 5500, eventDay = T.TODAY, today = T.TODAY)
        assertTrue(m.body, m.body.contains("clears the full amount"))
        assertTrue(m.body.contains("return your iPhone 13"))
        assertFalse(m.body.contains("—")) // no signature when the lender has no name
    }

    @Test fun settledMentionsDeviceReturned() {
        val loan = T.loan(1, 1, 3000, startAgo = 20, dueIn = 10, status = LoanStatus.CLOSED, closedAgo = 0)
        val events = listOf(T.pay(1, 3300, 0), LoanEvent(id = 9, loanId = 1, type = EventType.CLOSED, day = T.TODAY))
        val m = MessageComposer.compose(MessageKind.SETTLED, T.view(loan, ravi, T.phone(), events), "Jagan", Channel.SMS, 3300, today = T.TODAY)
        assertTrue(m.body, m.body.contains("fully settled (Rs 3,300 received), and your iPhone 13 has been returned"))
        assertTrue(gsm7(m.body))
    }

    @Test fun reminderWordingFollowsTheDueDate() {
        val soon = T.view(T.loan(1, 1, 5000, startAgo = 27, dueIn = 3), ravi, T.phone())
        assertTrue(MessageComposer.compose(MessageKind.REMINDER, soon, "", Channel.WHATSAPP, today = T.TODAY).body.contains("in 3 days"))
        val today = T.view(T.loan(1, 1, 5000, startAgo = 30, dueIn = 0), ravi, T.phone())
        assertTrue(MessageComposer.compose(MessageKind.REMINDER, today, "", Channel.WHATSAPP, today = T.TODAY).body.contains("due today"))
        val late = T.view(T.loan(1, 1, 5000, startAgo = 40, dueIn = -10), ravi, T.phone())
        assertEquals(Tone.FIRM, MessageComposer.defaultTone(late))
        val firm = MessageComposer.compose(MessageKind.REMINDER, late, "", Channel.WHATSAPP, tone = Tone.FIRM, today = T.TODAY).body
        assertTrue(firm, firm.contains("Amount to settle today: ₹6,000"))
    }

    @Test fun smsSafeKeepsIndianNamesAndDropsEmoji() {
        assertEquals("Hi రవి, thanks! Rs 500 - done", MessageComposer.smsSafe("Hi రవి, thanks! 🙏 ₹500 — done"))
        assertEquals("नमस्ते", MessageComposer.smsSafe("नमस्ते"))
        assertEquals("- one\n- two", MessageComposer.smsSafe("• one\n• two"))
    }

    @Test fun borrowerReminderSchedule() {
        val yes = listOf(3, 0, -1, -4, -7, -58)
        val no = listOf(5, 2, 1, -2, -3, -5, -61)
        yes.forEach { assertTrue("day $it", BorrowerReminderPolicy.shouldRemind(it)) }
        no.forEach { assertFalse("day $it", BorrowerReminderPolicy.shouldRemind(it)) }
    }
}
