package dev.goodwy.rphone.controller.util

import dev.goodwy.rphone.R

enum class BusyDuration(val label: Int, private val minutes: Int) {
    HALF_HOUR(R.string.busy_half_hour, 30),
    ONE_HOUR(R.string.busy_one_hour, 60),
    TWO_HOURS(R.string.busy_two_hours, 120),
    INDEFINITE(R.string.busy_indefinite, 0);

    fun endTime(now: Long): Long = if (minutes == 0) 0L else now + minutes * 60_000L
}

// Null means off. Existing installations have no deadline and stay on until disabled.
internal fun isBusyAt(end: Long?, now: Long): Boolean =
    end != null && (end == 0L || end > now)
