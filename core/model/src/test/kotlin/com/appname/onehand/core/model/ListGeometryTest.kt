package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListGeometryTest {
    private fun geo(
        side: Edge = Edge.RIGHT, touchY: Float = 1000f, buttons: Int = 0, sliders: Boolean = false,
        stepButtons: Boolean = false, edgeDistance: Float = 120f, bottom: Boolean = sliders,
    ) = ListGeometry.anchored(
        side, touchY, 1080f, 2400f, width = 500f, rowHeight = 120f, gap = 16f, edgeDistance = edgeDistance,
        sliceCount = 7, buttonCount = buttons, showTopSlider = sliders, showBottomSlider = bottom, sliderButtons = stepButtons,
    )

    @Test
    fun everyRowIsHitInsideItsRectangle() {
        val g = geo()
        for (i in 0 until 7) {
            val r = g.rowRect(i)
            assertEquals(PieHit.Slice(i), g.hitTest(r.centerX, r.centerY))
        }
    }

    @Test
    fun theStripNextToTheEdgeIsDeadSoASwipeDoesNotLandOnAButton() {
        for (side in Edge.entries) {
            val g = geo(side)
            val y = g.rowRect(3).centerY
            // Where a finger is right after it swiped in from the edge.
            val xJustIn = if (side == Edge.RIGHT) g.centerX - 30f else g.centerX + 30f
            assertEquals("$side", PieHit.None, g.hitTest(xJustIn, y))
            // Only after it travels past the strip does it reach the row.
            val xOnRow = g.rowRect(3).centerX
            assertEquals(PieHit.Slice(3), g.hitTest(xOnRow, y))
        }
    }

    @Test
    fun theListSitsBesideTheStripOnBothEdges() {
        val right = geo(Edge.RIGHT)
        assertEquals(1080f - 120f - 500f, right.left, 0.01f)
        val left = geo(Edge.LEFT)
        assertEquals(120f, left.left, 0.01f)
    }

    @Test
    fun theListIsClampedOnScreenAndKeepsItsOrder() {
        val top = geo(touchY = 5f)
        assertTrue(top.rowRect(0).top >= 0f)
        val bottom = geo(touchY = 9999f)
        assertTrue(bottom.rowRect(6).bottom <= 2400f)
        assertTrue(top.rowRect(1).top > top.rowRect(0).bottom)
    }

    @Test
    fun buttonsAndSliderRowsFollowTheRowsWithoutOverlap() {
        val g = geo(buttons = 6, sliders = true, stepButtons = true)
        for (i in 0 until 6) {
            val r = g.buttonRect(i)
            assertEquals(PieHit.RingButton(i), g.hitTest(r.centerX, r.centerY))
        }
        val row = g.sliderRect(0)
        val (l, r) = g.sliderTrack(0)
        assertEquals(0.5f, (g.hitTest((l + r) / 2f, row.centerY) as PieHit.Slider).value, 0.01f)
        assertEquals(PieHit.SliderStep(true, true), g.hitTest(g.sliderPlusRect(0).centerX, row.centerY))
        assertEquals(PieHit.SliderStep(true, false), g.hitTest(g.sliderMinusRect(0).centerX, row.centerY))
        assertTrue(g.rowRect(6).bottom <= g.buttonRect(0).top)
        assertTrue(g.buttonRect(5).bottom <= g.sliderRect(0).top)
        assertTrue(g.sliderRect(0).bottom <= g.sliderRect(1).top)
    }

    @Test
    fun hidingTheButtonsAndSlidersShrinksTheList() {
        val full = geo(buttons = 6, sliders = true).totalHeight
        val rowsOnly = geo().totalHeight
        assertTrue(full > rowsOnly)
        assertEquals(7 * 120f + 6 * 16f, rowsOnly, 0.01f)
    }

    @Test
    fun sliderKeepsTheFingerWhileItStaysNearItsRow() {
        val g = geo(sliders = true)
        val row = g.sliderRect(0)
        val (l, r) = g.sliderTrack(0)
        assertEquals(1f, g.sliderCapture(true, r + 300f, row.centerY)!!, 0.001f)
        assertEquals(0f, g.sliderCapture(true, l - 300f, row.centerY)!!, 0.001f)
        assertNull(g.sliderCapture(true, (l + r) / 2f, row.centerY - 1000f))
    }

    @Test
    fun extensionColumnSitsBesideTheListAndStaysOpenOverTheGap() {
        val g = geo()
        val rect = g.extRect(3, 4, 2)
        assertEquals(2, g.extHitAt(rect.centerX, rect.centerY, 3, 4))
        assertTrue(rect.right < g.left)
        assertTrue(g.inExtZone(g.left - 4f, g.extRect(3, 4, 1).centerY, 3, 4))
        assertFalse(g.inExtZone(g.left + 100f, g.extRect(3, 4, 1).centerY - 900f, 3, 4))
    }

    @Test
    fun containsCoversTheStripTheListAndTheExtensionColumn() {
        val g = geo()
        assertTrue(g.contains(g.centerX - 10f, g.centerY, 16f))
        assertTrue(g.contains(g.left - 200f, g.centerY, 16f))
        assertFalse(g.contains(g.left - 1000f, g.centerY, 16f))
        assertFalse(g.contains(g.centerX - 10f, 0f, 16f))
    }

    @Test
    fun engineDoesNotSelectAnythingUntilTheFingerLeavesTheStrip() {
        val e = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 0, false, false, false) },
        )
        e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        e.onMove(1050f, 1000f, 10)
        assertEquals(GestureEngine.Phase.ACTIVE, e.phase)
        assertEquals(PieHit.None, e.hit)
        // Lifting here cancels instead of firing the row at the same height.
        assertEquals(GestureResult.Cancelled, e.onUp(1050f, 1000f, 20))
        e.onDown(Edge.RIGHT, 1075f, 1000f, 100)
        e.onMove(1050f, 1000f, 110)
        e.onMove(700f, 1000f, 120)
        assertTrue(e.hit is PieHit.Slice)
        assertTrue(e.onUp(700f, 1000f, 130) is GestureResult.Slice)
    }

    @Test
    fun buttonsAndSlidersStayReachableWhileAnExtensionIsOpen() {
        val e = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 6, true, true, false) },
            extensionCount = { if (it == 3) 4 else 0 },
        )
        e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        e.onMove(1050f, 1000f, 10)
        val g = e.geometry as ListGeometry
        // Hover a row that has an extension: its column opens.
        e.onMove(g.rowRect(3).centerX, g.rowRect(3).centerY, 20)
        assertEquals(3, e.extOwner)
        // Moving onto a round button selects it and the extension stays open.
        e.onMove(g.buttonRect(1).centerX, g.buttonRect(1).centerY, 30)
        assertEquals(PieHit.RingButton(1), e.hit)
        assertEquals(3, e.extOwner)
        // The same for a slider row.
        val row = g.sliderRect(0)
        e.onMove(row.centerX, row.centerY, 40)
        assertTrue(e.hit is PieHit.Slider)
        assertEquals(3, e.extOwner)
        // Another row without an extension closes it.
        e.onMove(g.rowRect(0).centerX, g.rowRect(0).centerY, 60)
        assertEquals(null, e.extOwner)
    }

    @Test
    fun aHiddenSliderLeavesNoGapAndNoHitArea() {
        val both = geo(sliders = true)
        val onlySecond = geo(sliders = false, bottom = true)
        assertTrue(onlySecond.totalHeight < both.totalHeight)
        // The one that is left takes the first position, and still answers as the second slider.
        val row = onlySecond.sliderRect(1)
        val (l, r) = onlySecond.sliderTrack(1)
        val hit = onlySecond.hitTest((l + r) / 2f, row.centerY) as PieHit.Slider
        assertEquals(false, hit.top)
        assertNull(onlySecond.sliderCapture(true, (l + r) / 2f, row.centerY))
        val none = geo(sliders = false, bottom = false)
        assertFalse(none.showSliders)
        assertEquals(7 * 120f + 6 * 16f, none.totalHeight, 0.01f)
    }

    @Test
    fun everyExtensionRowHasAnXAtItsRightEnd() {
        val g = geo()
        for (i in 0 until 4) {
            val row = g.extRect(3, 4, i)
            val x = g.extCloseRect(3, 4, i)
            assertTrue(x.left > row.centerX && x.right <= row.right && x.top >= row.top && x.bottom <= row.bottom)
            assertTrue(g.extCloseAt(x.centerX, x.centerY, 3, 4, i))
            assertFalse(g.extCloseAt(row.left + 10f, row.centerY, 3, 4, i))
        }
    }

    @Test
    fun theXOfARecentAppIsHitSeparatelyFromItsRow() {
        fun engine(closable: Boolean) = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 0, false, false, false) },
            extensionCount = { if (it == 3) 4 else 0 },
            extensionHold = { closable && it == 3 },
        )
        for (closable in listOf(true, false)) {
            val e = engine(closable)
            e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
            e.onMove(1050f, 1000f, 10)
            val g = e.geometry as ListGeometry
            e.onMove(g.rowRect(3).centerX, g.rowRect(3).centerY, 20)
            val row = g.extRect(3, 4, 1)
            // On the row's name: the app opens.
            e.onMove(row.left + 30f, row.centerY, 30)
            assertEquals(PieHit.Ext(1), e.hit)
            // On the X: only recent apps (closable) turn it into a close, other extensions stay plain tiles.
            val x = g.extCloseRect(3, 4, 1)
            e.onMove(x.centerX, x.centerY, 40)
            assertEquals(if (closable) PieHit.ExtClose(1) else PieHit.Ext(1), e.hit)
            val result = e.onUp(x.centerX, x.centerY, 50)
            assertEquals(if (closable) GestureResult.ExtensionClose(3, 1) else GestureResult.Extension(3, 1, false), result)
        }
    }

    @Test
    fun aListCanHoldOneRowOrNone() {
        fun list(rows: Int, buttons: Int = 0, sliders: Boolean = false) = ListGeometry.anchored(
            Edge.RIGHT, 1000f, 1080f, 2400f, 500f, 120f, 16f, 120f, rows, buttons, sliders, false, false,
        )
        val one = list(1)
        assertEquals(120f, one.totalHeight, 0.01f)
        assertEquals(PieHit.Slice(0), one.hitTest(one.rowRect(0).centerX, one.rowRect(0).centerY))
        assertTrue(!one.isEmpty)
        val none = list(0)
        assertTrue(none.isEmpty)
        assertEquals(PieHit.None, none.hitTest(500f, 1000f))
        assertTrue(!list(0, buttons = 2).isEmpty)
        assertTrue(!list(0, sliders = true).isEmpty)
    }

    @Test
    fun anEmptyMenuIsNeverOpenedByASwipe() {
        val pie = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> PieGeometry.anchored(side, y, 1000f, 2000f, 400f, 0.4f, 0, false, false, 20f, 100f, 0, false, false) },
        )
        pie.onDown(Edge.RIGHT, 995f, 1000f, 0)
        assertEquals(false, pie.onMove(900f, 1000f, 10))
        assertEquals(GestureEngine.Phase.IDLE, pie.phase)
        val list = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 0, 0, false, false, false) },
        )
        list.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        list.onMove(1000f, 1000f, 10)
        assertEquals(GestureEngine.Phase.IDLE, list.phase)
        assertEquals(GestureResult.None, list.onUp(1000f, 1000f, 20))
    }

    @Test
    fun aRowStaysSelectedUntilTheFingerIsClearlyPastItsEdge() {
        val g = ListGeometry.anchored(Edge.RIGHT, 1000f, 1080f, 2400f, 500f, 120f, 0f, 120f, 7, 0, false, false, false, stickyPercent = 30, deadZone = 0f)
        val r3 = g.rowRect(3)
        val y = r3.bottom + 10f // already inside row 4 by position
        assertEquals(PieHit.Slice(4), g.hitTest(r3.centerX, y))
        assertTrue(g.keepsHit(r3.centerX, y, PieHit.Slice(3)))
        assertFalse(g.keepsHit(r3.centerX, r3.bottom + 60f, PieHit.Slice(3)))
        assertFalse(geo().keepsHit(r3.centerX, y, PieHit.Slice(3)))
    }

    @Test
    fun aDeadStripBetweenRowsPicksNothing() {
        val g = ListGeometry.anchored(Edge.RIGHT, 1000f, 1080f, 2400f, 500f, 120f, 0f, 120f, 7, 0, false, false, false, deadZone = 20f)
        val r = g.rowRect(3)
        assertEquals(PieHit.None, g.hitTest(r.centerX, r.bottom - 5f))
        assertEquals(PieHit.Slice(3), g.hitTest(r.centerX, r.centerY))
    }

    @Test
    fun liftingTooSoonAfterReachingARowPicksNothing() {
        val e = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 0, false, false, false) },
            releaseGuardMs = { 150L },
        )
        e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        e.onMove(1050f, 1000f, 10)
        e.onMove(700f, 1000f, 1000)
        assertEquals(GestureResult.Cancelled, e.onUp(700f, 1000f, 1050))
        e.onDown(Edge.RIGHT, 1075f, 1000f, 2000)
        e.onMove(1050f, 1000f, 2010)
        e.onMove(700f, 1000f, 3000)
        assertTrue(e.onUp(700f, 1000f, 3300) is GestureResult.Slice)
    }

    @Test
    fun nothingIsPickedWhileTheOpeningLockRuns() {
        val e = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 0, false, false, false) },
            openLockMs = { 500L },
        )
        e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        e.onMove(1050f, 1000f, 10)
        e.onMove(700f, 1000f, 100)
        assertEquals(PieHit.None, e.hit)
        assertTrue(e.isLocked(300))
        assertEquals(GestureResult.Cancelled, e.onUp(700f, 1000f, 300))
        e.onDown(Edge.RIGHT, 1075f, 1000f, 1000)
        e.onMove(1050f, 1000f, 1010)
        e.onMove(700f, 1000f, 1100)
        assertTrue(e.refresh(1600))
        assertTrue(e.hit is PieHit.Slice)
        assertTrue(e.onUp(700f, 1000f, 1700) is GestureResult.Slice)
    }

    @Test
    fun holdingARecentAppTileInTheListDoesNotArmAClose() {
        val e = GestureEngine(
            activationPx = 20f,
            geometryFactory = { side, y -> ListGeometry.anchored(side, y, 1080f, 2400f, 500f, 120f, 16f, 120f, 7, 0, false, false, false) },
            extensionCount = { 4 },
            extensionHold = { true },
            holdDelayMs = { 100L },
        )
        e.onDown(Edge.RIGHT, 1075f, 1000f, 0)
        e.onMove(1050f, 1000f, 10)
        e.onMove(700f, 1000f, 20)
        assertEquals(false, e.onTick(5000))
        assertEquals(false, e.holdActive)
    }
}
