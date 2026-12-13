package app.pawnbook.util

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val inFmt: NumberFormat = NumberFormat.getIntegerInstance(Locale("en", "IN"))
private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
private val shortFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)

fun Long.rupees(): String = (if (this < 0) "-₹" else "₹") + inFmt.format(kotlin.math.abs(this))

fun todayDay(): Long = LocalDate.now().toEpochDay()
fun dayToDate(day: Long): LocalDate = LocalDate.ofEpochDay(day)
fun Long.fmtDay(): String = dayToDate(this).format(dateFmt)
fun Long.fmtDayShort(): String = dayToDate(this).format(shortFmt)

/** "in 3 days", "today", "5 days overdue" */
fun relativeDue(daysToDue: Int): String = when {
    daysToDue > 1 -> "in $daysToDue days"
    daysToDue == 1 -> "tomorrow"
    daysToDue == 0 -> "today"
    daysToDue == -1 -> "1 day overdue"
    else -> "${-daysToDue} days overdue"
}

fun String.digitsOnly(): String = filter { it.isDigit() }
