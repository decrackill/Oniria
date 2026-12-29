package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val spanishLocale = Locale("es", "ES")

private fun threadLocalFormat(pattern: String): ThreadLocal<SimpleDateFormat> =
    object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat(pattern, spanishLocale)
    }

private val threadLocalCalendar = object : ThreadLocal<Calendar>() {
    override fun initialValue(): Calendar = Calendar.getInstance()
}

private val monthYearFormatter = threadLocalFormat("MMMM yyyy")
private val shortMonthYearFormatter = threadLocalFormat("MMM yy")
private val cardDateFormatter = threadLocalFormat("d MMM · HH:mm")
private val fullDateFormatter = threadLocalFormat("EEEE, d 'de' MMMM 'de' yyyy · HH:mm")
private val dateOnlyFormatter = threadLocalFormat("d 'de' MMMM 'de' yyyy")
private val shortDateFormatter = threadLocalFormat("dd/MM/yyyy")
private val timeOnlyFormatter = threadLocalFormat("HH:mm")
private val shortTimestampFormatter = threadLocalFormat("dd/MM/yyyy HH:mm")

private inline fun <T> withCalendar(block: Calendar.() -> T): T {
    val cal = threadLocalCalendar.get() ?: Calendar.getInstance()
    return cal.block()
}

data class DayKey(
    val year: Int,
    val month: Int, // 0-based (Calendar.JANUARY = 0)
    val day: Int
)

fun dayKeyFromMillis(epochMillis: Long): DayKey = withCalendar {
    timeInMillis = epochMillis
    DayKey(
        year = get(Calendar.YEAR),
        month = get(Calendar.MONTH),
        day = get(Calendar.DAY_OF_MONTH)
    )
}

fun startOfDayMillis(epochMillis: Long): Long = withCalendar {
    timeInMillis = epochMillis
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
    timeInMillis
}

fun endOfDayMillis(epochMillis: Long): Long = withCalendar {
    timeInMillis = epochMillis
    set(Calendar.HOUR_OF_DAY, 23)
    set(Calendar.MINUTE, 59)
    set(Calendar.SECOND, 59)
    set(Calendar.MILLISECOND, 999)
    timeInMillis
}

fun millisForDay(dayKey: DayKey, hour: Int = 7, minute: Int = 30): Long = withCalendar {
    clear()
    set(dayKey.year, dayKey.month, dayKey.day, hour, minute, 0)
    timeInMillis
}

fun formatMonthYearEs(year: Int, month: Int): String {
    val date = withCalendar {
        clear()
        set(year, month, 1)
        time
    }
    val formatter = monthYearFormatter.get() ?: SimpleDateFormat("MMMM yyyy", spanishLocale)
    val raw = formatter.format(date)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(spanishLocale) else it.toString() }
}

fun formatShortMonthYearEs(year: Int, month: Int): String {
    val date = withCalendar {
        clear()
        set(year, month, 1)
        time
    }
    val formatter = shortMonthYearFormatter.get() ?: SimpleDateFormat("MMM yy", spanishLocale)
    val raw = formatter.format(date).replace(".", "")
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(spanishLocale) else it.toString() }
}

fun formatDayKeyEs(dayKey: DayKey): String {
    return formatDateOnly(millisForDay(dayKey))
}

fun formatDreamCardDate(epochMillis: Long): String {
    val formatter = cardDateFormatter.get() ?: SimpleDateFormat("d MMM · HH:mm", spanishLocale)
    return formatter.format(Date(epochMillis)).replace(".", "")
}

fun formatDreamFullDate(epochMillis: Long): String {
    val formatter = fullDateFormatter.get() ?: SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy · HH:mm", spanishLocale)
    val raw = formatter.format(Date(epochMillis))
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(spanishLocale) else it.toString() }
}

fun formatDateOnly(epochMillis: Long): String {
    val formatter = dateOnlyFormatter.get() ?: SimpleDateFormat("d 'de' MMMM 'de' yyyy", spanishLocale)
    return formatter.format(Date(epochMillis))
}

fun formatShortDate(epochMillis: Long): String {
    val formatter = shortDateFormatter.get() ?: SimpleDateFormat("dd/MM/yyyy", spanishLocale)
    return formatter.format(Date(epochMillis))
}

fun formatTimeOnly(epochMillis: Long): String {
    val formatter = timeOnlyFormatter.get() ?: SimpleDateFormat("HH:mm", spanishLocale)
    return formatter.format(Date(epochMillis))
}

fun formatShortTimestamp(epochMillis: Long): String {
    val formatter = shortTimestampFormatter.get() ?: SimpleDateFormat("dd/MM/yyyy HH:mm", spanishLocale)
    return formatter.format(Date(epochMillis))
}
