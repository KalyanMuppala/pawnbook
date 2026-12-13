package app.pawnbook

import app.pawnbook.importer.ImportParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportParserTest {
    private val today = LocalDate.of(2026, 12, 13).toEpochDay()
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()

    @Test fun spreadsheetWithLooseHeaders() {
        val csv = """
            Friend Name,Mobile,Amount Given,Date,Due Date,Paid,Phone kept,Remarks
            Ravi Teja,+91 98765 43210,"5,000",12/11/2026,12/12/2026,500,iPhone 13,hostel C
            Arjun,9848012345,Rs 800,5 Dec 2026,,,
            ,,,,,,,
        """.trimIndent()
        val d = ImportParser.fromTable(csv, today, "old.csv")
        assertEquals(2, d.size)
        with(d[0]) {
            assertEquals("Ravi Teja", name); assertEquals("9876543210", phone); assertEquals(5000L, amount)
            assertEquals(day(2026, 11, 12), startDay); assertEquals(day(2026, 12, 12), dueDay); assertEquals(500L, paid)
            assertEquals("iPhone 13", device); assertTrue(missing.isEmpty())
        }
        assertEquals(listOf("due date"), d[1].missing)
        assertEquals(800L, d[1].amount)
    }

    @Test fun readsPawnBooksOwnExport() {
        val csv = "\"Loan\",\"Borrower\",\"Phone\",\"Status\",\"Given on\",\"Due on\",\"Amount lent\",\"Paid so far\",\"Device\"\n" +
            "\"#1\",\"Mohan Sai\",\"9000123456\",\"closed\",\"2026-11-03\",\"2026-12-03\",\"8000\",\"8800\",\"MacBook\""
        val d = ImportParser.fromTable(csv, today).single()
        assertEquals("Mohan Sai", d.name); assertEquals(8000L, d.amount); assertTrue(d.closed); assertEquals(8800L, d.paid)
    }

    @Test fun freeTextNotebookLines() {
        val notes = """
            Ravi 9876543210 took 5000 on 12/11/2026 due 12/12/2026 iPhone 11
            Karthik Rs 2,000 given 3 Dec — returned
            buy milk
        """.trimIndent()
        val d = ImportParser.fromText(notes, today)
        assertEquals(2, d.size)
        assertEquals("Ravi", d[0].name); assertEquals(5000L, d[0].amount); assertEquals("9876543210", d[0].phone)
        assertEquals(day(2026, 11, 12), d[0].startDay); assertEquals(day(2026, 12, 12), d[0].dueDay)
        assertEquals("iPhone 11", d[0].device)
        assertEquals("Karthik", d[1].name); assertEquals(2000L, d[1].amount); assertTrue(d[1].closed)
        assertEquals(day(2026, 12, 3), d[1].startDay)
    }

    @Test fun aiReplyIsParsedLeniently() {
        val reply = """Here you go:
            [{"name":"Sai Charan","phone":"9701234567","amount":800,"given_on":"2026-12-01","due_on":"","paid":0,"device":"AirPods","imei":"","hostel":"Block A","notes":"","closed":false},
             {"name":"","amount":100}]"""
        val d = ImportParser.fromAiJson(reply, today).single()
        assertEquals("Sai Charan", d.name); assertEquals(800L, d.amount); assertNull(d.dueDay); assertEquals("Block A", d.hostel)
        assertTrue(ImportParser.fromAiJson("sorry, nothing found", today).isEmpty())
    }

    @Test fun valuesAndDates() {
        assertEquals(1250L, ImportParser.money("₹1,250/-")); assertNull(ImportParser.money("—"))
        assertEquals("9876543210", ImportParser.phone("098765 43210")); assertEquals("", ImportParser.phone("123"))
        assertEquals(day(2026, 3, 5), ImportParser.date("05-03-2026", today)) // day first
        assertEquals(day(2026, 3, 5), ImportParser.date("5th March 2026", today))
        assertEquals(day(2026, 11, 2), ImportParser.date("46328", today)) // Excel serial
        assertEquals(day(2025, 12, 20), ImportParser.date("20 Dec", day(2025, 12, 25)))
        assertEquals(day(2025, 12, 20), ImportParser.date("20 Dec", LocalDate.of(2026, 1, 2).toEpochDay())) // just before New Year
    }
}
