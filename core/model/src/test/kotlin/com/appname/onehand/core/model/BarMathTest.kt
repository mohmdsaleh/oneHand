package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarMathTest {
    private fun box(look: QuickSliderLook, x: Float = 900f, y: Float = 1000f, index: Int = 0) =
        BarMath.box(look, 1000f, 2000f, 1f, true, x, y, index)

    @Test fun showsBesideTheFingerOnTheInnerSide() {
        val b = box(QuickSliderLook())
        assertEquals(844f, b.cx, 0.1f)
        assertEquals(1000f, b.cy, 0.1f)
        assertTrue(box(QuickSliderLook(), index = 1).cx < b.cx)
    }

    @Test fun aFixedBarIgnoresTheFinger() {
        val look = QuickSliderLook(custom = true, place = BarPlace.FIXED, xPercent = 50, yPercent = 25)
        assertEquals(box(look), box(look, 100f, 1900f))
        assertEquals(500f, box(look).cx, 0.1f)
        assertEquals(500f, box(look).cy, 0.1f)
    }

    @Test fun staysOnTheScreen() {
        val b = box(QuickSliderLook(custom = true, shiftDp = 300, lengthPercent = 400), y = 10f)
        assertTrue(b.top >= 0f && b.bottom <= 2000f)
    }

    @Test fun upAndRightRaiseTheValue() {
        val up = box(QuickSliderLook())
        assertEquals(0.75f, BarMath.value(0.5f, 0f, -55f, up, 100), 0.001f)
        assertEquals(1f, BarMath.value(0.5f, 0f, -55f, up, 300), 0.001f)
        val flat = box(QuickSliderLook(custom = true, style = SliderStyle.HORIZONTAL))
        assertEquals(0.25f, BarMath.value(0.5f, -55f, 0f, flat, 100), 0.001f)
    }
}
