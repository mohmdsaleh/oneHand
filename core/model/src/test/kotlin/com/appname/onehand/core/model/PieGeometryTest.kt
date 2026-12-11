package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PieGeometryTest {
    private fun geo(
        side: Edge = Edge.RIGHT,
        count: Int = 7,
        ring: Boolean = false,
        flick: Boolean = false,
        fill: Boolean = false,
        sliders: Boolean = true,
    ) = PieGeometry(
        side = side, centerX = if (side == Edge.RIGHT) 1000f else 0f, centerY = 1000f,
        radius = 400f, holeFraction = 0.4f, sliceCount = count, fillEdge = fill,
        ringEnabled = ring, ringGap = 20f, ringWidth = 100f, ringButtonCount = 6,
        slidersEnabled = sliders, flick = flick,
    )

    @Test
    fun sevenSlicesCoverTheHalfDisc() {
        val g = geo()
        assertEquals(180f / 7f, g.perSliceDeg, 0.001f)
        assertEquals(-90f, g.sliceStart(0), 0.001f)
        assertEquals(90f, g.sliceEnd(6), 0.001f)
    }

    @Test
    fun fewSlicesAreCappedUnlessFillEdge() {
        assertEquals(30f, geo(count = 3).perSliceDeg, 0.001f)
        assertEquals(60f, geo(count = 3, fill = true).perSliceDeg, 0.001f)
    }

    @Test
    fun straightInwardHitsMiddleSliceOnBothEdges() {
        assertEquals(PieHit.Slice(3), geo(Edge.RIGHT).hitTest(700f, 1000f))
        assertEquals(PieHit.Slice(3), geo(Edge.LEFT).hitTest(300f, 1000f))
    }

    @Test
    fun topAndBottomSlices() {
        val g = geo()
        // Up and slightly inward → first slice (top).
        assertEquals(PieHit.Slice(0), g.hitTest(980f, 700f))
        assertEquals(PieHit.Slice(6), g.hitTest(980f, 1300f))
    }

    @Test
    fun holeIsDeadZoneUnlessFlick() {
        assertEquals(PieHit.None, geo().hitTest(900f, 1000f))
        assertEquals(PieHit.Slice(3), geo(flick = true).hitTest(880f, 1000f))
    }

    @Test
    fun overshootLandsOnlyWithFlick() {
        assertEquals(PieHit.None, geo().hitTest(200f, 1000f))
        assertEquals(PieHit.Slice(3), geo(flick = true).hitTest(200f, 1000f))
    }

    @Test
    fun ringButtonsAndSliders() {
        val g = geo(ring = true)
        val (bx, by) = g.pointAt(g.buttonCenter(2), g.ringInner + 50f)
        assertEquals(PieHit.RingButton(2), g.hitTest(bx, by))
        val (tx, ty) = g.pointAt(g.sliderAngle(true, 0.75f), g.ringInner + 50f)
        val hit = g.hitTest(tx, ty)
        assertTrue(hit is PieHit.Slider && hit.top)
        assertEquals(0.75f, (hit as PieHit.Slider).value, 0.01f)
        val (sx, sy) = g.pointAt(g.sliderAngle(false, 0.25f), g.ringInner + 50f)
        val bottom = g.hitTest(sx, sy) as PieHit.Slider
        assertEquals(false, bottom.top)
        assertEquals(0.25f, bottom.value, 0.01f)
    }

    @Test
    fun sliderValueRoundTrips() {
        val g = geo(ring = true)
        for (v in listOf(0f, 0.3f, 0.5f, 1f)) {
            assertEquals(v, g.sliderValue(true, g.sliderAngle(true, v)), 0.0001f)
            assertEquals(v, g.sliderValue(false, g.sliderAngle(false, v)), 0.0001f)
        }
    }

    @Test
    fun anchoredClampsToScreen() {
        val g = PieGeometry.anchored(
            Edge.LEFT, 10f, 1080f, 2400f, 400f, 0.4f, 7, false,
            true, 20f, 100f, 6, true, false,
        )
        assertEquals(520f, g.centerY, 0.001f)
        assertEquals(0f, g.centerX, 0.001f)
    }

    @Test
    fun behindTheEdgeIsNone() {
        assertEquals(PieHit.None, geo(Edge.LEFT).hitTest(-50f, 1000f))
    }

    @Test
    fun sliderCapsNeverTouchButtonsOrTheScreenEdge() {
        val g = geo(ring = true)
        val mid = g.ringInner + g.ringWidth / 2f
        val capPx = g.ringWidth * 0.25f // half of the 0.5 stroke the renderer draws
        fun arc(deg: Float) = Math.toRadians(deg.toDouble()).toFloat() * mid
        // Caps stay inside the half disc.
        assertTrue(g.topSliderStart - g.sliderCapDeg >= -90f - 0.01f)
        assertTrue(g.bottomSliderEnd + g.sliderCapDeg <= 90f + 0.01f)
        // Between a slider end and the first/last button there is room for the cap.
        assertTrue(arc(g.buttonsStart - g.topSliderEnd) > capPx)
        assertTrue(arc(g.bottomSliderStart - g.buttonsEnd) > capPx)
        // Sliders and buttons never overlap in angle.
        assertTrue(g.topSliderEnd < g.buttonsStart)
        assertTrue(g.buttonsEnd < g.bottomSliderStart)
    }

    private fun ringGeo(layout: SliderLayout, length: Int = 20, buttons: Boolean = false) = PieGeometry(
        side = Edge.RIGHT, centerX = 1000f, centerY = 1000f, radius = 400f, holeFraction = 0.4f, sliceCount = 7,
        ringEnabled = true, ringGap = 20f, ringWidth = 100f, ringButtonCount = 6, slidersEnabled = true,
        sliderLayout = layout, sliderLengthPercent = length, sliderButtons = buttons,
    )

    @Test
    fun splitPutsOneSliderAtEachEndOfTheRing() {
        val g = ringGeo(SliderLayout.SPLIT)
        assertTrue(g.sliderEnd(true) < g.buttonsStart)
        assertTrue(g.buttonsEnd < g.sliderStart(false))
        assertTrue(g.sliderStart(true) - g.sliderCapDeg >= -90.01f)
        assertTrue(g.sliderEnd(false) + g.sliderCapDeg <= 90.01f)
        assertTrue(!g.slidersStacked)
    }

    @Test
    fun bothOnTopStacksTheSlidersInTwoLanesOverTheSameArc() {
        val g = ringGeo(SliderLayout.BOTH_TOP)
        assertTrue(g.slidersStacked)
        // Same angles, different lanes: the first slider is the outer lane, so it looks higher.
        assertEquals(g.sliderStart(true), g.sliderStart(false), 0.001f)
        assertEquals(g.sliderEnd(true), g.sliderEnd(false), 0.001f)
        assertTrue(g.sliderRadius(true) > g.sliderRadius(false))
        // The lanes sit inside the ring and don't touch each other.
        val half = g.sliderStroke / 2f
        assertTrue(g.sliderRadius(true) + g.sliderStrokeActive / 2f <= g.ringOuter + 0.01f)
        assertTrue(g.sliderRadius(false) - g.sliderStrokeActive / 2f >= g.ringInner - 0.01f)
        assertTrue(g.sliderRadius(true) - half > g.sliderRadius(false) + half)
        // At the top of the ring, clear of the buttons which get everything below.
        assertTrue(g.sliderStart(true) - g.sliderCapDeg >= -90.01f)
        assertTrue(g.sliderEnd(true) < g.buttonsStart)
        assertTrue(g.buttonsEnd <= 90f)
        assertTrue(g.perButtonDeg > 8f)
    }

    @Test
    fun bothAtTheBottomStacksThemAtTheBottomAndTheFirstOneStaysOnTop() {
        val g = ringGeo(SliderLayout.BOTH_BOTTOM)
        assertTrue(g.slidersStacked)
        assertEquals(g.sliderStart(true), g.sliderStart(false), 0.001f)
        // At the bottom of the screen "above" means closer to the pie, so the first slider is the inner lane.
        assertTrue(g.sliderRadius(true) < g.sliderRadius(false))
        assertTrue(g.sliderEnd(true) + g.sliderCapDeg <= 90.01f)
        assertTrue(g.buttonsEnd < g.sliderStart(true))
        assertTrue(g.buttonsStart >= -90f)
    }

    @Test
    fun everyLayoutHitsTheRightSliderInItsLane() {
        for (layout in SliderLayout.entries) {
            val g = ringGeo(layout)
            for (top in listOf(true, false)) {
                val (x, y) = g.pointAt(g.sliderAngle(top, 0.6f), g.sliderRadius(top))
                val hit = g.hitTest(x, y) as PieHit.Slider
                assertEquals("$layout $top", top, hit.top)
                assertEquals(0.6f, hit.value, 0.02f)
            }
        }
    }

    @Test
    fun sliderLengthSettingChangesTheArcWithinLimits() {
        val short = ringGeo(SliderLayout.SPLIT, 12).sliderSpanDeg
        val long = ringGeo(SliderLayout.SPLIT, 40).sliderSpanDeg
        assertTrue(long > short)
        // Even at 100 % the sliders never swallow the whole ring.
        for (layout in SliderLayout.entries) assertTrue(ringGeo(layout, 100).perButtonDeg > 4f)
    }

    @Test
    fun plusAndMinusButtonsSitAtTheEndsOfEachLane() {
        for (layout in SliderLayout.entries) {
            val g = ringGeo(layout, 30, buttons = true)
            assertTrue(g.sliderStepDeg > 0f)
            for (top in listOf(true, false)) {
                val r = g.sliderRadius(top)
                val (px, py) = g.pointAt(g.stepButtonAngle(top, true), r)
                assertEquals("$layout plus $top", PieHit.SliderStep(top, true), g.hitTest(px, py))
                val (mx, my) = g.pointAt(g.stepButtonAngle(top, false), r)
                assertEquals("$layout minus $top", PieHit.SliderStep(top, false), g.hitTest(mx, my))
                assertEquals(0f, g.sliderValue(top, g.sliderAngle(top, 0f)), 0.001f)
                assertEquals(1f, g.sliderValue(top, g.sliderAngle(top, 1f)), 0.001f)
                val (tx, ty) = g.pointAt(g.sliderAngle(top, 0.5f), r)
                assertEquals(0.5f, (g.hitTest(tx, ty) as PieHit.Slider).value, 0.02f)
            }
        }
    }

    private fun noneGeo(layout: SliderLayout, top: Boolean, bottom: Boolean) = ringGeo(layout).copy(topSliderOn = top, bottomSliderOn = bottom)

    @Test
    fun hiddenSlidersGiveTheirSpaceToTheButtons() {
        for (layout in SliderLayout.entries) {
            val both = noneGeo(layout, true, true)
            val one = noneGeo(layout, true, false)
            val none = noneGeo(layout, false, false)
            // A lone slider is drawn slightly thicker than a stacked one, so allow a fraction of a degree.
            assertTrue("$layout one", one.perButtonDeg >= both.perButtonDeg - 0.5f)
            assertTrue("$layout none", none.perButtonDeg >= one.perButtonDeg - 0.01f)
            assertEquals(0f, none.sliderSpanDeg, 0f)
        }
        // With the bottom slider hidden in the split layout, the buttons run to the bottom of the ring.
        val split = noneGeo(SliderLayout.SPLIT, true, false)
        assertTrue(split.buttonsEnd > 80f)
        assertTrue(split.buttonsStart > -90f && split.buttonsStart < 0f)
    }

    @Test
    fun aHiddenSliderCannotBeHitAndALoneOneIsNotStacked() {
        val g = noneGeo(SliderLayout.BOTH_TOP, true, false)
        assertTrue(!g.slidersStacked)
        assertTrue(g.sliderOn(true) && !g.sliderOn(false))
        val (x, y) = g.pointAt(g.sliderAngle(true, 0.4f), g.sliderRadius(true))
        assertEquals(PieHit.Slider(true, 0.4f), (g.hitTest(x, y) as PieHit.Slider).let { PieHit.Slider(it.top, Math.round(it.value * 10) / 10f) })
        // The spot where the second slider would be is a ring button or nothing, never a slider.
        val (bx, by) = g.pointAt(g.buttonCenter(g.ringButtonCount / 2), g.ringInner + g.ringWidth / 2f)
        assertTrue(g.hitTest(bx, by) !is PieHit.Slider)
    }

    private fun straight(
        style: SliderStyle, layout: SliderLayout = SliderLayout.SPLIT, buttons: Boolean = false,
        top: Boolean = true, bottom: Boolean = true, thickness: Int = 100, length: Int = 100,
    ) = PieGeometry(
        side = Edge.RIGHT, centerX = 1000f, centerY = 1200f, radius = 400f, holeFraction = 0.4f, sliceCount = 7,
        ringEnabled = true, ringGap = 20f, ringWidth = 100f, ringButtonCount = 6, slidersEnabled = true,
        sliderLayout = layout, sliderButtons = buttons, topSliderOn = top, bottomSliderOn = bottom,
        sliderStyle = style, sliderLinePercent = length, sliderThicknessPercent = thickness,
    )

    @Test
    fun straightSlidersLeaveTheWholeRingToTheButtons() {
        for (style in listOf(SliderStyle.VERTICAL, SliderStyle.HORIZONTAL)) {
            val g = straight(style)
            assertTrue(g.slidersStraight)
            assertEquals(0f, g.sliderSpanDeg, 0f)
            // No arc takes room: the buttons run over the full ring.
            val arc = ringGeo(SliderLayout.SPLIT)
            assertTrue(g.perButtonDeg > arc.perButtonDeg)
        }
    }

    @Test
    fun horizontalBarsSitAboveAndBelowThePieStartingAtTheEdge() {
        val g = straight(SliderStyle.HORIZONTAL)
        val first = g.lineRect(0)!!
        val second = g.lineRect(1)!!
        assertTrue(first.bottom < g.centerY - g.outerExtent)
        assertTrue(second.top > g.centerY + g.outerExtent)
        // They start at the screen edge and run inwards by the length setting.
        assertTrue(first.right < 1000f && first.right > 1000f - 60f)
        assertEquals(g.lineLength, first.width, 0.5f)
        // Both on top: stacked, the first one higher; both below: the first one nearer the pie.
        val top = straight(SliderStyle.HORIZONTAL, SliderLayout.BOTH_TOP)
        assertTrue(top.lineRect(0)!!.bottom < top.lineRect(1)!!.top)
        assertTrue(top.lineRect(1)!!.bottom < top.centerY - top.outerExtent)
        val bottom = straight(SliderStyle.HORIZONTAL, SliderLayout.BOTH_BOTTOM)
        assertTrue(bottom.lineRect(0)!!.bottom < bottom.lineRect(1)!!.top)
        assertTrue(bottom.lineRect(0)!!.top > bottom.centerY + bottom.outerExtent)
    }

    @Test
    fun verticalBarsStandBesideThePie() {
        val g = straight(SliderStyle.VERTICAL)
        val a = g.lineRect(0)!!
        val b = g.lineRect(1)!!
        assertTrue(a.right < 1000f - g.outerExtent)
        assertTrue(b.right < a.left)
        assertEquals(g.lineLength, a.height, 0.5f)
        // Centered, or lined up with the top or the bottom of the pie.
        assertEquals(g.centerY, a.centerY, 0.5f)
        assertEquals(g.centerY - g.outerExtent, straight(SliderStyle.VERTICAL, SliderLayout.BOTH_TOP).lineRect(0)!!.top, 0.5f)
        assertEquals(g.centerY + g.outerExtent, straight(SliderStyle.VERTICAL, SliderLayout.BOTH_BOTTOM).lineRect(0)!!.bottom, 0.5f)
    }

    @Test
    fun straightSlidersReadTheirValueAlongTheBar() {
        val h = straight(SliderStyle.HORIZONTAL)
        val r = h.lineRect(0)!!
        val (a, b) = h.lineTrack(0)!!
        assertEquals(PieHit.Slider(true, 0.25f), (h.hitTest(a + (b - a) * 0.25f, r.centerY) as PieHit.Slider).let { PieHit.Slider(it.top, Math.round(it.value * 100) / 100f) })
        assertEquals(1f, h.lineValue(0, b + 500f, r.centerY), 0f)
        assertEquals(0f, h.lineValue(0, a - 500f, r.centerY), 0f)
        // Vertical bars grow upwards.
        val v = straight(SliderStyle.VERTICAL)
        val vr = v.lineRect(1)!!
        val (va, vb) = v.lineTrack(1)!!
        val hit = v.hitTest(vr.centerX, va + (vb - va) * 0.25f) as PieHit.Slider
        assertEquals(false, hit.top)
        assertEquals(0.75f, hit.value, 0.01f)
    }

    @Test
    fun straightSliderStepButtonsAreAtTheEndsOfTheBar() {
        for (style in listOf(SliderStyle.HORIZONTAL, SliderStyle.VERTICAL)) {
            val g = straight(style, buttons = true)
            assertTrue(g.lineStepSize > 0f)
            for (slot in 0..1) {
                val first = slot == 0
                val (px, py) = g.lineStepCenter(slot, true)!!
                assertEquals("$style plus", PieHit.SliderStep(first, true), g.hitTest(px, py))
                val (mx, my) = g.lineStepCenter(slot, false)!!
                assertEquals("$style minus", PieHit.SliderStep(first, false), g.hitTest(mx, my))
                // The track in between still gives values.
                val (a, b) = g.lineTrack(slot)!!
                val r = g.lineRect(slot)!!
                val hit = if (style == SliderStyle.HORIZONTAL) g.hitTest((a + b) / 2f, r.centerY) else g.hitTest(r.centerX, (a + b) / 2f)
                assertEquals(0.5f, (hit as PieHit.Slider).value, 0.02f)
            }
        }
    }

    @Test
    fun thicknessAndLengthSettingsChangeTheBars() {
        val thin = straight(SliderStyle.HORIZONTAL, thickness = 60)
        val thick = straight(SliderStyle.HORIZONTAL, thickness = 160)
        assertTrue(thick.lineRect(0)!!.height > thin.lineRect(0)!!.height * 2f)
        assertTrue(straight(SliderStyle.HORIZONTAL, length = 200).lineLength > straight(SliderStyle.HORIZONTAL, length = 60).lineLength * 3f)
        // Arc sliders get thicker too, but never wider than the ring allows.
        val arcThin = ringGeo(SliderLayout.SPLIT).copy(sliderThicknessPercent = 60)
        val arcThick = ringGeo(SliderLayout.SPLIT).copy(sliderThicknessPercent = 200)
        assertTrue(arcThick.sliderStroke > arcThin.sliderStroke)
        assertTrue(arcThick.sliderStrokeActive <= arcThick.ringWidth)
        // The caps still fit: no overlap with the first button.
        assertTrue(arcThick.sliderEnd(true) < arcThick.buttonsStart)
    }

    @Test
    fun theBarsAreKeptOnScreenWithThePie() {
        for (style in listOf(SliderStyle.HORIZONTAL, SliderStyle.VERTICAL)) {
            for (layout in SliderLayout.entries) {
                for (touch in listOf(10f, 1200f, 2390f)) {
                    val g = PieGeometry.anchored(
                        Edge.RIGHT, touch, 1080f, 2400f, 400f, 0.4f, 7, false, true, 20f, 100f, 6, true, false,
                        sliderLayout = layout, sliderStyle = style,
                    )
                    assertTrue("$style $layout $touch above", g.centerY - g.extentAbove >= -0.5f)
                    assertTrue("$style $layout $touch below", g.centerY + g.extentBelow <= 2400.5f)
                    for (slot in 0..1) {
                        val r = g.lineRect(slot) ?: continue
                        assertTrue(r.top >= -0.5f && r.bottom <= 2400.5f)
                    }
                }
            }
        }
    }

    @Test
    fun aHiddenStraightSliderHasNoBarAndNoHitArea() {
        val g = straight(SliderStyle.HORIZONTAL, top = true, bottom = false)
        assertTrue(g.lineRect(1) == null)
        val second = straight(SliderStyle.HORIZONTAL, top = false, bottom = true).lineRect(1)!!
        val hit = straight(SliderStyle.HORIZONTAL, top = true, bottom = false).hitTest(second.centerX, second.centerY)
        assertTrue(hit !is PieHit.Slider)
        assertTrue(straight(SliderStyle.HORIZONTAL, top = false, bottom = false).lineRect(0) == null)
    }

    private fun pie(slices: Int, ring: Boolean = false, buttons: Int = 0, sliders: Boolean = false) = PieGeometry(
        side = Edge.RIGHT, centerX = 1000f, centerY = 1000f, radius = 400f, holeFraction = 0.4f, sliceCount = slices,
        ringEnabled = ring, ringGap = 20f, ringWidth = 100f, ringButtonCount = buttons, slidersEnabled = sliders,
    )

    @Test
    fun aPieCanHoldOneSliceOrNone() {
        val one = pie(1)
        assertTrue(!one.isEmpty)
        assertEquals(PieHit.Slice(0), one.hitTest(700f, 1000f))
        // One slice is as wide as any other, and the whole half disc when "fill the edge" is on.
        assertEquals(30f, one.perSliceDeg, 0.001f)
        assertEquals(180f, one.copy(fillEdge = true).perSliceDeg, 0.001f)
        assertEquals(PieHit.Slice(0), one.copy(fillEdge = true).hitTest(800f, 800f))
        val none = pie(0)
        assertTrue(none.isEmpty)
        assertEquals(PieHit.None, none.hitTest(700f, 1000f))
        // Buttons or sliders alone are enough to have something to show.
        assertTrue(!pie(0, ring = true, buttons = 3).isEmpty)
        assertTrue(!pie(0, ring = true, sliders = true).isEmpty)
        assertTrue(pie(0, ring = false, buttons = 3).isEmpty)
        assertTrue(!pie(0).copy(slidersEnabled = true, sliderStyle = SliderStyle.HORIZONTAL).isEmpty)
    }
}
