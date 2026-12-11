package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeScheduleTest {
    private fun dark(minutes: Int, from: Int = 20 * 60, to: Int = 7 * 60) =
        ThemeSchedule.isDark(ThemeMode.SCHEDULE, from, to, minutes, systemDark = false)

    @Test
    fun scheduleWrapsPastMidnight() {
        assertTrue(dark(22 * 60))
        assertTrue(dark(2 * 60))
        assertFalse(dark(12 * 60))
        assertFalse(dark(7 * 60))
        assertTrue(dark(20 * 60))
    }

    @Test
    fun scheduleWithinOneDayAndEmptyRange() {
        assertTrue(dark(13 * 60, from = 12 * 60, to = 14 * 60))
        assertFalse(dark(15 * 60, from = 12 * 60, to = 14 * 60))
        assertFalse(dark(5, from = 600, to = 600))
    }

    @Test
    fun otherModesIgnoreTheClock() {
        assertTrue(ThemeSchedule.isDark(ThemeMode.DARK, 0, 0, 0, false))
        assertFalse(ThemeSchedule.isDark(ThemeMode.LIGHT, 0, 0, 0, true))
        assertTrue(ThemeSchedule.isDark(ThemeMode.SYSTEM, 0, 0, 0, true))
    }

    @Test
    fun bounceStartsAtZeroEndsAtOneAndOvershoots() {
        assertEquals(0f, ThemeSchedule.bounce(0f), 1e-3f)
        assertEquals(1f, ThemeSchedule.bounce(1f), 1e-3f)
        assertTrue((1..9).any { ThemeSchedule.bounce(it / 10f) > 1f })
    }

    @Test
    fun everyThemeHasDefaults() {
        PieThemeId.entries.forEach { assertTrue(PieThemeDefaults.forTheme(it).holePercent in 20..60) }
    }
}
