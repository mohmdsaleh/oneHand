package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarPlacementTest {
    private fun clear(y: Float, bar: Float, vararg rows: Float) = rows.all { it + 30 <= y || it - 30 >= y + bar }

    @Test
    fun underTheSelectionWhenThereIsRoom() {
        assertEquals(530f, BarPlacement.place(100f, 500f, 300f, 2000f, 30f, 60f), 0.1f)
    }

    @Test
    fun aTallSelectionKeepsItsDotsFree() {
        val y = BarPlacement.place(100f, 1950f, 350f, 2000f, 30f, 60f)
        assertTrue(clear(y, 350f, 100f, 1025f, 1950f))
        val whole = BarPlacement.place(0f, 2000f, 350f, 2000f, 30f, 60f)
        assertTrue(clear(whole, 350f, 0f, 1000f, 2000f))
    }

    @Test
    fun staysOnTheScreenWhenNothingFits() {
        val y = BarPlacement.place(0f, 600f, 500f, 600f, 30f, 20f)
        assertTrue(y >= 20f && y <= 80f)
    }
}
