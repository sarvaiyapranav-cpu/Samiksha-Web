package com.example.util

import java.util.Calendar
import java.util.Locale

/**
 * Pure Gregorian calendar date (YYYY-MM-DD) compatible with API 24+ without desugaring.
 * Uses Howard Hinnant's civil-from-days / days-from-civil algorithms for exact date arithmetic.
 */
data class JournalDate(
    val year: Int,
    val month: Int,
    val day: Int
) : Comparable<JournalDate> {

    override fun compareTo(other: JournalDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun toIsoString(): String =
        String.format(Locale.US, "%04d-%02d-%02d", year, month, day)

    fun toEpochDay(): Long {
        val y = year.toLong() - if (month <= 2) 1L else 0L
        val era = (if (y >= 0) y else y - 399L) / 400L
        val yoe = y - era * 400L
        val m = month.toLong()
        val doy = (153L * (m + if (m > 2) -3L else 9L) + 2L) / 5L + day.toLong() - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era * 146097L + doe - 719468L
    }

    fun plusDays(days: Int): JournalDate = fromEpochDay(toEpochDay() + days.toLong())

    fun minusDays(days: Int): JournalDate = plusDays(-days)

    fun toUtcMidnightMillis(): Long = toEpochDay() * MILLIS_PER_DAY

    /** Returns 0 = Sun, 1 = Mon, ..., 6 = Sat */
    fun dayOfWeekIndex(): Int {
        // 1970-01-01 (epochDay 0) was Thursday (4)
        val mod = ((toEpochDay() + 4L) % 7L + 7L) % 7L
        return mod.toInt()
    }

    fun shortDayOfWeek(): String = SHORT_WEEKDAYS[dayOfWeekIndex()]

    fun fullDayOfWeek(): String = FULL_WEEKDAYS[dayOfWeekIndex()]

    fun shortMonthName(): String = SHORT_MONTHS[(month - 1).coerceIn(0, 11)]

    fun fullMonthName(): String = FULL_MONTHS[(month - 1).coerceIn(0, 11)]

    fun shortMonthDay(): String = "${shortMonthName()} $day"

    fun compactAxisLabel(): String = "${shortMonthName().take(3)} $day"

    fun fullEditorialDate(): String = "${fullDayOfWeek()}, ${shortMonthName()} $day, $year"

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000L

        private val SHORT_WEEKDAYS = arrayOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        private val FULL_WEEKDAYS = arrayOf(
            "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
        )
        private val SHORT_MONTHS = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
        )
        private val FULL_MONTHS = arrayOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )

        fun today(): JournalDate {
            val cal = Calendar.getInstance()
            return JournalDate(
                year = cal.get(Calendar.YEAR),
                month = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun fromEpochDay(epochDay: Long): JournalDate {
            val z = epochDay + 719468L
            val era = (if (z >= 0) z else z - 146096L) / 146097L
            val doe = z - era * 146097L
            val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
            val y = yoe + era * 400L
            val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
            val mp = (5L * doy + 2L) / 153L
            val d = doy - (153L * mp + 2L) / 5L + 1L
            val m = mp + if (mp < 10L) 3L else -9L
            val finalYear = y + if (m <= 2L) 1L else 0L
            return JournalDate(finalYear.toInt(), m.toInt(), d.toInt())
        }

        fun fromUtcMidnightMillis(millis: Long): JournalDate {
            val epochDay = Math.floorDiv(millis, MILLIS_PER_DAY)
            return fromEpochDay(epochDay)
        }

        fun parse(iso: String): JournalDate {
            val parts = iso.split("-")
            if (parts.size != 3) return today()
            val y = parts[0].toIntOrNull() ?: return today()
            val m = parts[1].toIntOrNull() ?: return today()
            val d = parts[2].toIntOrNull() ?: return today()
            return JournalDate(y, m, d)
        }

        fun rangeList(start: JournalDate, end: JournalDate): List<JournalDate> {
            val startDay = start.toEpochDay()
            val endDay = end.toEpochDay()
            if (endDay < startDay) return emptyList()
            return (startDay..endDay).map { fromEpochDay(it) }
        }

        fun formatRangeLabel(start: JournalDate, end: JournalDate): String {
            return when {
                start.year == end.year && start.month == end.month ->
                    "${start.shortMonthName()} ${start.day} – ${end.day}, ${end.year}"
                start.year == end.year ->
                    "${start.shortMonthName()} ${start.day} – ${end.shortMonthName()} ${end.day}, ${end.year}"
                else ->
                    "${start.shortMonthName()} ${start.day}, ${start.year} – ${end.shortMonthName()} ${end.day}, ${end.year}"
            }
        }
    }
}
