package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ReminderTimeTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private fun at(h: Int, m: Int, day: Int = 10): Long = Calendar.getInstance(utc).apply {
        clear(); set(2026, Calendar.MARCH, day, h, m, 0)
    }.timeInMillis

    @Test fun laterTodayStaysToday() {
        assertEquals(at(21, 0), ReminderTime.nextAt(at(8, 30), 21, 0, utc))
    }

    @Test fun passedTimeMovesToTomorrow() {
        assertEquals(at(7, 0, 11), ReminderTime.nextAt(at(8, 30), 7, 0, utc))
    }

    @Test fun exactNowMovesToTomorrow() {
        assertTrue(ReminderTime.nextAt(at(9, 0), 9, 0, utc) > at(9, 0))
    }

    @Test fun minutesLeftRoundsUp() {
        assertEquals(1, ReminderTime.minutesLeft(20_000, 0))
        assertEquals(2, ReminderTime.minutesLeft(61_000, 0))
    }
}
