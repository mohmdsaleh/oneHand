package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SizingTest {
    // A normal phone and an unfolded foldable (inner screen), both portrait.
    private val phone = Triple(1080, 2400, 3f)
    private val inner = Triple(1812, 2176, 2.5f)

    private fun px(dp: Float, density: Float) = dp * density

    @Test
    fun dpModeUsesTheNumberAsItIs() {
        val ctx = SizeContext(SizeUnit.DP, 1080f, 2400f, 3f)
        assertEquals(170f, ctx.dp(170), 0.001f)
        assertEquals(120f, ctx.edgeLengthDp(120), 0.001f)
    }

    @Test
    fun percentModeFollowsTheScreen() {
        // 47.2 % of a 360 dp short side is 170 dp; the same setting on the inner screen is much bigger.
        val outer = SizeContext(SizeUnit.PERCENT, 1080f, 2400f, 3f)
        val unfolded = SizeContext(SizeUnit.PERCENT, 1812f, 2176f, 2.5f)
        assertEquals(170f, outer.dp(472), 0.5f)
        assertTrue(unfolded.dp(472) > outer.dp(472) * 1.8f)
        // The handle length follows the height.
        assertEquals(960f / 3f, outer.edgeLengthDp(400), 0.01f)
    }

    @Test
    fun switchingTheUnitKeepsEverySizeOnThisScreen() {
        val base = AppSettings(pieSizeDp = 170).normalized()
        val second = base.handles[1].copy(lengthDp = 200, thicknessDp = 9, profile = base.handles[1].profile.copy(pieSizeDp = 210))
        val dp = base.copy(handles = listOf(base.handles[0], second))
        for ((w, h, d) in listOf(phone, inner)) {
            val pct = SizeConversion.convert(dp, SizeUnit.PERCENT, w, h, d)
            assertEquals(SizeUnit.PERCENT, pct.sizeUnit)
            val ctxPct = SizeContext.of(pct, w, h, d)
            val ctxDp = SizeContext.of(dp, w, h, d)
            for (i in dp.handles.indices) {
                val before = dp.handles[i]
                val after = pct.handles[i]
                assertEquals("length $i", ctxDp.edgeLengthDp(before.lengthDp), ctxPct.edgeLengthDp(after.lengthDp), 1.5f)
                assertEquals("thickness $i", ctxDp.dp(before.thicknessDp), ctxPct.dp(after.thicknessDp), 0.6f)
                assertEquals("pie $i", ctxDp.dp(before.profile.pieSizeDp), ctxPct.dp(after.profile.pieSizeDp), 1.5f)
                // Every theme of every handle, also the untouched ones, keeps its look.
                for (id in PieThemeId.entries) {
                    val b = dp.view(before.id).customization(id)
                    val a = pct.view(after.id).customization(id)
                    assertEquals("$i $id corner", ctxDp.dp(b.cornerDp), ctxPct.dp(a.cornerDp), 1.2f)
                    assertEquals("$i $id list width", ctxDp.dp(b.listWidthDp), ctxPct.dp(a.listWidthDp), 1.5f)
                    assertEquals("$i $id list height", ctxDp.dp(b.listHeightDp), ctxPct.dp(a.listHeightDp), 1.5f)
                }
            }
            assertEquals(ctxDp.dp(dp.mousePadWidthDp), ctxPct.dp(pct.mousePadWidthDp), 1.5f)
            assertEquals(ctxDp.dp(dp.mouseCursorSizeDp), ctxPct.dp(pct.mouseCursorSizeDp), 1f)
        }
    }

    @Test
    fun goingBackAndForthIsStable() {
        val (w, h, d) = phone
        val dp = AppSettings(pieSizeDp = 180).normalized()
        val back = SizeConversion.convert(SizeConversion.convert(dp, SizeUnit.PERCENT, w, h, d), SizeUnit.DP, w, h, d)
        assertEquals(SizeUnit.DP, back.sizeUnit)
        assertTrue(kotlin.math.abs(180 - back.view().pieSizeDp) <= 1)
        assertTrue(kotlin.math.abs(dp.handles[0].lengthDp - back.handles[0].lengthDp) <= 1)
    }

    @Test
    fun defaultsInPercentUseTheNominalScreen() {
        val dp = PieThemeDefaults.forTheme(PieThemeId.LIST, SizeUnit.DP)
        val pct = PieThemeDefaults.forTheme(PieThemeId.LIST, SizeUnit.PERCENT)
        assertNotEquals(dp.listWidthDp, pct.listWidthDp)
        // 190 dp of a 360 dp screen is 52.8 %, stored as tenths of a percent.
        assertEquals(528, pct.listWidthDp)
        // A percent setting without customizations uses those defaults.
        assertEquals(pct, AppSettings(sizeUnit = SizeUnit.PERCENT).normalized().view().customization(PieThemeId.LIST))
    }

    @Test
    fun convertingToTheSameUnitChangesNothing() {
        val s = AppSettings().normalized()
        assertEquals(s, SizeConversion.convert(s, SizeUnit.DP, 1080, 2400, 3f))
    }
}
