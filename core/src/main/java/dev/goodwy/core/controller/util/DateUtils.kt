package dev.goodwy.core.controller.util

import android.content.Context
import android.text.format.DateUtils
import dev.goodwy.core.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val HOUR_MINUTES = 60
const val DAY_MINUTES = 24 * HOUR_MINUTES
const val WEEK_MINUTES = DAY_MINUTES * 7
const val MONTH_MINUTES = DAY_MINUTES * 30
const val YEAR_MINUTES = DAY_MINUTES * 365

const val MINUTE_SECONDS = 60
const val HOUR_SECONDS = HOUR_MINUTES * 60
const val DAY_SECONDS = DAY_MINUTES * 60
const val WEEK_SECONDS = WEEK_MINUTES * 60
const val MONTH_SECONDS = MONTH_MINUTES * 60
const val YEAR_SECONDS = YEAR_MINUTES * 60

private val timeFormatCache = ThreadLocal<Pair<Boolean, DateFormat>>()

private fun isYesterday(timestamp: Long): Boolean {
    return DateUtils.isToday(timestamp + DateUtils.DAY_IN_MILLIS)
}

private fun isSameYear(timestamp1: Long, timestamp2: Long): Boolean {
    val cal1 = Calendar.getInstance().apply { timeInMillis = timestamp1 }
    val cal2 = Calendar.getInstance().apply { timeInMillis = timestamp2 }
    return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR)
}

private fun Context.getRelativeDay(timestamp: Long): String? {
    return when {
        DateUtils.isToday(timestamp) -> getString(R.string.today)
        isYesterday(timestamp) -> getString(R.string.yesterday)
        else -> null
    }
}

fun Context.formatDateHeader(timestamp: Long, includeDayOfWeek: Boolean = false): String {
    val relative = getRelativeDay(timestamp)
    if (relative != null) return relative

    val locale = Locale.getDefault()
    val hasSameYear = isSameYear(timestamp, System.currentTimeMillis())
    val skeleton = if (hasSameYear) "MMMMd" else "yMMMMd"
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton)

    val date = Date(timestamp)
    val datePart = SimpleDateFormat(pattern, locale).format(date)

    if (!includeDayOfWeek) return datePart

    val dayOfWeek = SimpleDateFormat("EEEE", locale).format(date)
    return "$datePart ($dayOfWeek)"
}

fun Context.formatTime(timestamp: Long): String {
    val is24 = android.text.format.DateFormat.is24HourFormat(this)
    var cached = timeFormatCache.get()
    if (cached == null || cached.first != is24) {
        cached = Pair(is24, android.text.format.DateFormat.getTimeFormat(this))
        timeFormatCache.set(cached)
    }
    return cached.second.format(Date(timestamp))
}

fun Context.formatDate(timestamp: Long, onlyTime: Boolean = false): String {
    val relative = getRelativeDay(timestamp)
    val isJustNow = isJustNow(timestamp)
    val time = isJustNow ?: formatTime(timestamp)
    return if (onlyTime) time
    else if (isJustNow != null) time
    else if (relative != null) "$relative, $time"
    else "${formatDateHeader(timestamp)}, $time"
}

private fun Context.isJustNow(timestamp: Long): String? {
    val now = System.currentTimeMillis()
    val diff = now - timestamp
    return when {
        diff < DateUtils.MINUTE_IN_MILLIS -> getString(R.string.just_now)
        else -> null
    }
}

fun formatDuration(durationSeconds: Long): String {
    return DateUtils.formatElapsedTime(durationSeconds)
}

fun Context.formatSecondsToShortTimeString(totalSeconds: Int): String {
    val days = totalSeconds / DAY_SECONDS
    val hours = (totalSeconds % DAY_SECONDS) / HOUR_SECONDS
    val minutes = (totalSeconds % HOUR_SECONDS) / MINUTE_SECONDS
    val seconds = totalSeconds % MINUTE_SECONDS
    val timesString = StringBuilder()
    if (days > 0) {
        val daysString = String.format(resources.getString(R.string.days_letter), days)
        timesString.append("$daysString ")
    }

    if (hours > 0) {
        val hoursString = String.format(resources.getString(R.string.hours_letter), hours)
        timesString.append("$hoursString ")
    }

    if (minutes > 0) {
        val minutesString = String.format(resources.getString(R.string.minutes_letter), minutes)
        timesString.append("$minutesString ")
    }

    if (seconds > 0) {
        val secondsString = String.format(resources.getString(R.string.seconds_letter), seconds)
        timesString.append(secondsString)
    }

    var result = timesString.toString().trim()
    if (result.isEmpty()) {
        result = String.format(resources.getString(R.string.minutes_letter), 0)
    }
    return result
}

/** Formats a ContactsContract event date (YYYY-MM-DD or --MM-DD) for the current locale. */
fun formatContactEventDate(
    rawDate: String,
    withYear: Boolean = true,
    showAge: Boolean = false
): String {
    val millis = stringToUtcMillis(rawDate) ?: return rawDate
    val hasYear = !rawDate.startsWith("--") && withYear

    val pattern = if (hasYear) {
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMMd")
    } else {
        android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMMd")
    }
    val formatted = SimpleDateFormat(pattern, Locale.getDefault()).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(millis))

    if (showAge && !rawDate.startsWith("--")) {
        val age = calculateAge(millis)
        if (age >= 0) return "$formatted ($age)"
    }
    return formatted
}

/** Returns age at the current UTC date, or -1 if the date is in the future. */
private fun calculateAge(birthMillis: Long): Int {
    val utc = TimeZone.getTimeZone("UTC")
    val today = Calendar.getInstance(utc)
    val birth = Calendar.getInstance(utc).apply { timeInMillis = birthMillis }

    var age = today.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
    val hadBirthdayThisYear =
        today.get(Calendar.DAY_OF_YEAR) >= birth.get(Calendar.DAY_OF_YEAR)
    if (!hadBirthdayThisYear) age--
    return if (age < 0) -1 else age
}

/** Parses an ISO ContactsContract date (YYYY-MM-DD or --MM-DD) into UTC midnight millis. */
fun stringToUtcMillis(dateString: String): Long? {
    if (dateString.isBlank()) return null
    return try {
        when {
            dateString.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(dateString)?.time
            }
            dateString.matches(Regex("--\\d{2}-\\d{2}")) -> {
                val datePart = dateString.substring(2)
                val year = Calendar.getInstance(TimeZone.getTimeZone("UTC")).get(Calendar.YEAR)
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse("$year-$datePart")?.time
            }
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}

/** Converts UTC midnight millis back to an ISO ContactsContract date string. */
fun utcMillisToString(dateMillis: Long?, originalFormat: String? = null): String {
    if (dateMillis == null) return ""
    val sdf = SimpleDateFormat(
        if (originalFormat?.startsWith("--") == true) "MM-dd" else "yyyy-MM-dd",
        Locale.US
    ).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val formatted = sdf.format(Date(dateMillis))
    return if (originalFormat?.startsWith("--") == true) "--$formatted" else formatted
}