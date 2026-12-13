package app.pawnbook

import app.pawnbook.ai.QuestionFacts
import app.pawnbook.domain.InterestEngine
import app.pawnbook.domain.InterestPolicy
import app.pawnbook.util.rupees
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class QuestionFactsTest {
    private val today = T.TODAY // Monday 8 Dec 2025
    private fun days(q: String) = QuestionFacts.dates(q, today).map { it.day - today }
    private fun date(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay() - today

    @Test fun todayIsAMonday() = assertEquals(DayOfWeek.MONDAY, LocalDate.ofEpochDay(today).dayOfWeek)

    @Test fun relativePhrases() {
        assertEquals(listOf(4L), days("How much will Mohan owe next Friday?"))
        assertEquals(listOf(4L), days("what about friday"))
        assertEquals(listOf(7L), days("and on monday?")) // today is Monday → the next one
        assertEquals(listOf(1L), days("can he pay tomorrow"))
        assertEquals(listOf(2L), days("day after tomorrow"))
        assertEquals(listOf(10L), days("what if he pays in 10 days"))
        assertEquals(listOf(14L), days("after 2 weeks"))
        assertEquals(listOf(7L), days("next week"))
        assertEquals(listOf(23L), days("by the end of the month")) // 31 Dec
        assertEquals(listOf(0L), days("how much does he owe now"))
    }

    @Test fun explicitDates() {
        assertEquals(listOf(date(2025, 12, 18)), days("on 18 Dec"))
        assertEquals(listOf(date(2025, 12, 18)), days("on 18th of december"))
        assertEquals(listOf(date(2025, 12, 18)), days("by dec 18"))
        assertEquals(listOf(date(2025, 12, 18)), days("on 18/12"))
        assertEquals(listOf(date(2026, 1, 5)), days("on 5 jan")) // already past this year → next January
        assertEquals(listOf(date(2026, 2, 1)), days("1-2-2026"))
        assertEquals(listOf(date(2026, 3, 9)), days("2026-03-09"))
    }

    @Test fun ignoresThingsThatAreNotDates() {
        assertTrue(days("is 2.5% per month too much?").isEmpty())
        assertTrue(days("lend for 10-12 days").isEmpty())
        assertTrue(days("how much did I earn this month").isEmpty())
        assertTrue(days("who should I follow up with?").isEmpty())
        assertTrue(days("do you know who is late").isEmpty())
    }

    @Test fun hypotheticalLoans() {
        assertEquals(QuestionFacts.Hypothetical(2000, 20), QuestionFacts.hypothetical("If I lend ₹2,000 for 20 days, how much interest?"))
        assertEquals(QuestionFacts.Hypothetical(500, 14), QuestionFacts.hypothetical("give Ravi 500 for 2 weeks"))
        assertEquals(QuestionFacts.Hypothetical(5000, 30), QuestionFacts.hypothetical("what about ₹5000 for a month"))
        assertNull(QuestionFacts.hypothetical("who owes me the most?"))
    }

    @Test fun precomputesTheExactAmount() {
        val loans = T.portfolio()
        val facts = QuestionFacts.build("How much will Mohan owe next Friday?", loans, InterestPolicy(), today)!!
        val v = loans.first { it.loan.id == 1L }
        val expected = InterestEngine.summarize(v.loan, v.events, today + 4).totalDue
        assertEquals(9080, expected) // ₹8,000 + ₹800 interest + 14 days × ₹20 late
        assertTrue(facts, facts.contains("\"next friday\" = Fri 12 Dec 2025."))
        assertTrue(facts, facts.contains("Loan #1 Mohan Sai — to settle today: principal ₹8,000 + interest ₹800 + late charges ₹200 = ₹9,000."))
        assertTrue(facts, facts.contains("to settle on Fri 12 Dec 2025 (if nothing more is paid): principal ₹8,000 + interest ₹800 + late charges ₹280 = ${expected.rupees()}."))
    }

    @Test fun quotesHypotheticalLoansAndPortfolioTotals() {
        val loans = T.portfolio()
        val q = QuestionFacts.build("If I lend ₹2,000 for 20 days, how much interest will I earn?", loans, InterestPolicy(), today)!!
        assertTrue(q, q.contains("interest ₹200, total to repay ₹2,200"))
        val all = QuestionFacts.build("How much would I collect if everyone paid by the end of the month?", loans, InterestPolicy(), today)!!
        assertTrue(all, all.contains("If every open loan were settled on Wed 31 Dec 2025:"))
        assertNull(QuestionFacts.build("Who is the most reliable borrower?", loans, InterestPolicy(), today))
    }
}
