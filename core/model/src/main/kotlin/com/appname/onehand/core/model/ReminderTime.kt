package com.appname.onehand.core.model

import java.util.Calendar
import java.util.TimeZone

/** Times for reminders set at a clock time ("today 9 pm"). */
object ReminderTime {
    /** The next moment the clock shows [hour]:[minute] after [now]: today if still ahead, otherwise tomorrow. */
    fun nextAt(now: Long, hour: Int, minute: Int, zone: TimeZone = TimeZone.getDefault()): Long {
        val c = Calendar.getInstance(zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Whole minutes left until [due], rounded up, at least 1. */
    fun minutesLeft(due: Long, now: Long): Int = ((due - now + 59_999) / 60_000).toInt().coerceAtLeast(1)
}
