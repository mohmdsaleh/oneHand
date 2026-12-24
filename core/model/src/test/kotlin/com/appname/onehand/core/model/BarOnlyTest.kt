package com.appname.onehand.core.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A handle or a sector that shows only a bar must have something to draw. */
class BarOnlyTest {
    private fun geometry(v: AppSettings, edgeGap: Float = -1f) = PieGeometry(
        side = Edge.RIGHT, centerX = 1000f, centerY = 1000f, radius = 300f, holeFraction = 0.4f, sliceCount = v.slices.size,
        ringEnabled = v.outerRingEnabled, ringWidth = 100f, slidersEnabled = v.slidersEnabled,
        topSliderOn = v.topSlider != SliderTarget.NONE, bottomSliderOn = v.bottomSlider != SliderTarget.NONE,
        sliderStyle = v.sliderStyle, sliderEdgeGap = edgeGap,
    )

    private fun volume(s: AppSettings, look: QuickSliderLook? = null) = s.asSliderOnly(SliderTarget.MEDIA_VOLUME, SliderTarget.NONE, look)

    @Test fun theDefaultLookShowsSomething() {
        for (s in listOf(AppSettings(), AppSettings(pieTheme = PieThemeId.LIST))) {
            val v = volume(s, QuickSliderLook())
            assertTrue(v.slidersShown)
            assertTrue(v.pieTheme != PieThemeId.LIST)
            assertFalse(geometry(v).isEmpty)
            assertTrue(v.centerContent == CenterContent.NOTHING)
        }
    }

    @Test fun aChosenArcStillShows() {
        assertFalse(geometry(volume(AppSettings(), QuickSliderLook(custom = true, style = SliderStyle.ARC))).isEmpty)
    }

    @Test fun theBarCanBePutUnderTheFinger() {
        val hit = geometry(volume(AppSettings()), edgeGap = 400f).hitTest(1000f - 410f, 1000f)
        assertTrue("$hit", hit is PieHit.Slider)
    }
}
