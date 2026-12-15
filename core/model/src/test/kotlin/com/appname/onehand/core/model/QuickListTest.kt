package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickListTest {
    @Test fun turnsRefsIntoListRowsWithoutExtras() {
        val refs = (1..15).map { ActionRef.action("a$it") }
        val q = AppSettings().asQuickList(refs)
        assertEquals(AppSettings.QUICK_LIST_MAX, q.slices.size)
        assertEquals(PieThemeId.LIST, q.pieTheme)
        assertTrue(q.ringButtons.isEmpty())
        assertEquals(SliderTarget.NONE, q.topSlider)
    }
}

class QuickViewsTest {
    @Test fun sliderOnlyViewHasNoSlices() {
        val v = AppSettings().asSliderOnly(SliderTarget.MEDIA_VOLUME, SliderTarget.NONE)
        assertTrue(v.slices.isEmpty())
        assertEquals(SliderTarget.MEDIA_VOLUME, v.topSlider)
        assertTrue(v.slidersEnabled)
    }

    @Test fun quickPieKeepsThemeAndCapsSlices() {
        val refs = (1..12).map { ActionRef.action("a$it") }
        val v = AppSettings(pieTheme = PieThemeId.GLASS).asQuickPie(refs)
        assertEquals(AppSettings.MAX_SLICES, v.slices.size)
        assertEquals(PieThemeId.GLASS, v.pieTheme)
    }

    @Test fun swipeRefFallsBackToOldRingField() {
        val h = HandleConfig(id = "h", name = "h", swipeRing = "r1")
        assertEquals(ActionRef.ring("r1"), h.swipeRef())
        assertTrue(HandleConfig(id = "h", name = "h", swipeAction = ActionRef.action(ActionIds.QUICK_VOLUME)).swipeIsQuickSlider())
    }
}
