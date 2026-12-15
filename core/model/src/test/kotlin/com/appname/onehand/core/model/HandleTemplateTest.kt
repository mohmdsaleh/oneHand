package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleTemplateTest {
    private var n = 0
    private fun build(t: HandleTemplate) = HandleTemplates.build(t, "h1", "H", Edge.RIGHT, 50) { "r${n++}" }

    @Test fun volumeIsSliderOnly() {
        val r = build(HandleTemplate.VOLUME)
        assertTrue(r.handle.swipeIsQuickSlider())
        assertTrue(r.rings.isEmpty())
    }

    @Test fun nestedPointsAtOuterWhichHoldsInner() {
        val r = build(HandleTemplate.NESTED)
        assertEquals(2, r.rings.size)
        val (inner, outer) = r.rings
        assertEquals(outer.id, r.handle.swipeRef().id)
        assertTrue(outer.items.any { it.kind == ActionKind.RING && it.id == inner.id })
    }

    @Test fun gridIsGridRing() {
        val r = build(HandleTemplate.GRID)
        assertEquals(RingLook.GRID, r.rings.single().look)
    }

    @Test fun quickSliderLookPlacesSingleBar() {
        val look = QuickSliderLook(custom = true, atTop = false, lengthPercent = 200, thicknessPercent = 150, color = 0xFFFF0000)
        val v = AppSettings().asSliderOnly(SliderTarget.MEDIA_VOLUME, SliderTarget.NONE, look)
        assertEquals(SliderTarget.NONE, v.topSlider)
        assertEquals(SliderTarget.MEDIA_VOLUME, v.bottomSlider)
        assertEquals(200, v.sliderLineLengthPercent)
        assertEquals(150, v.sliderThicknessPercent)
        assertEquals(0xFFFF0000, v.customization().highlightColor)
    }

    @Test fun quickTargetsCoverNewBars() {
        assertEquals(SliderTarget.COLOR_TEMP, ActionIds.quickTargets(ActionIds.QUICK_COLOR_TEMP).first)
        assertEquals(SliderTarget.FONT_SCALE, ActionIds.quickTargets(ActionIds.QUICK_FONT).first)
    }
}
