package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureEngineTest {
    private val events = mutableListOf<String>()
    private val listener = object : GestureListener {
        override fun onOpen(geometry: PieLayout) { events += "open" }
        override fun onHitChanged(hit: PieHit, previous: PieHit) { events += "hit:$hit" }
        override fun onHoldEngaged(sliceIndex: Int) { events += "hold:$sliceIndex" }
        override fun onClose() { events += "close" }
    }

    private fun engine(
        ring: Boolean = false,
        hold: Boolean = true,
        ext: Map<Int, Int> = emptyMap(),
    ) = GestureEngine(
        activationPx = 20f,
        geometryFactory = { side, y ->
            PieGeometry.anchored(
                side, y, 1000f, 2000f, 400f, 0.4f, 7, false, ring, 20f, 100f, 6, true, false,
                extReserve = ext.isNotEmpty(),
            )
        },
        hasHoldAction = { hold },
        holdDelayMs = { 500L },
        listener = listener,
        extensionCount = { ext[it] ?: 0 },
        extensionHold = { ext.containsKey(it) },
    )

    @Test
    fun tapWithoutMovingDoesNothing() {
        val e = engine()
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        assertEquals(GestureResult.None, e.onUp(995f, 1000f, 50))
        assertTrue(events.isEmpty())
    }

    @Test
    fun swipeSelectsAndReleases() {
        val e = engine()
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(960f, 1000f, 10)
        assertEquals(GestureEngine.Phase.ACTIVE, e.phase)
        e.onMove(700f, 1000f, 20)
        assertEquals(PieHit.Slice(3), e.hit)
        assertEquals(GestureResult.Slice(3, false), e.onUp(700f, 1000f, 100))
        assertEquals("close", events.last())
    }

    @Test
    fun returningToEdgeCancels() {
        val e = engine()
        e.onDown(Edge.LEFT, 5f, 1000f, 0)
        e.onMove(300f, 1000f, 10)
        e.onMove(3f, 1000f, 20)
        assertEquals(GestureResult.Cancelled, e.onUp(3f, 1000f, 30))
    }

    @Test
    fun restingEngagesHold() {
        val e = engine()
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        assertEquals(false, e.onTick(300))
        assertEquals(true, e.onTick(600))
        assertTrue(events.contains("hold:3"))
        assertEquals(GestureResult.Slice(3, true), e.onUp(700f, 1000f, 700))
    }

    @Test
    fun noHoldWithoutHoldAction() {
        val e = engine(hold = false)
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        assertEquals(false, e.onTick(2000))
        assertEquals(GestureResult.Slice(3, false), e.onUp(700f, 1000f, 2000))
    }

    @Test
    fun sliderCapturesAlongArc() {
        val e = engine(ring = true)
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(900f, 1000f, 5)
        val g = e.geometry as PieGeometry
        val (x1, y1) = g.pointAt(g.sliderAngle(true, 0.2f), g.ringInner + 50f)
        e.onMove(x1, y1, 10)
        assertTrue(e.hit is PieHit.Slider)
        // Drift slightly outside the ring band: still captured.
        val (x2, y2) = g.pointAt(g.sliderAngle(true, 0.9f), g.ringOuter + 150f)
        e.onMove(x2, y2, 20)
        val r = e.onUp(x2, y2, 30)
        assertTrue(r is GestureResult.SliderReleased)
        assertEquals(0.9f, (r as GestureResult.SliderReleased).value, 0.02f)
    }

    @Test
    fun verticalDragIsIgnored() {
        val e = engine()
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(994f, 1200f, 10)
        assertEquals(GestureEngine.Phase.IDLE, e.phase)
    }

    @Test
    fun extensionOpensOnHoverAndSelectsTiles() {
        val e = engine(ext = mapOf(3 to 4))
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        assertEquals(PieHit.Slice(3), e.hit)
        assertEquals(3, e.extOwner)
        val g = e.geometry as PieGeometry
        val (x, y) = g.pointAt(g.extItemCenter(3, 4, 2), g.ringInner + g.ringWidth / 2f)
        e.onMove(x, y, 20)
        assertEquals(PieHit.Ext(2), e.hit)
        assertEquals(3, e.extOwner)
        assertEquals(GestureResult.Extension(3, 2, false), e.onUp(x, y, 30))
    }

    @Test
    fun extensionClosesWhenAnotherSliceIsHovered() {
        val e = engine(ext = mapOf(3 to 4))
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        assertEquals(3, e.extOwner)
        e.onMove(800f, 800f, 20)
        assertEquals(null, e.extOwner)
    }

    @Test
    fun restingOnAnExtensionTileEngagesHold() {
        val e = engine(ext = mapOf(3 to 3))
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        val g = e.geometry as PieGeometry
        val (x, y) = g.pointAt(g.extItemCenter(3, 3, 1), g.ringInner + g.ringWidth / 2f)
        e.onMove(x, y, 20)
        assertEquals(true, e.onTick(700))
        assertEquals(GestureResult.Extension(3, 1, true), e.onUp(x, y, 710))
    }

    @Test
    fun resumeReopensAnOpenPie() {
        val e = engine()
        e.onDown(Edge.RIGHT, 995f, 1000f, 0)
        e.onMove(700f, 1000f, 10)
        val g = e.geometry as PieGeometry
        e.cancel()
        e.resume(Edge.RIGHT, g, null, 700f, 1000f, 100)
        assertEquals(GestureEngine.Phase.ACTIVE, e.phase)
        assertEquals(GestureResult.Slice(3, false), e.onUp(700f, 1000f, 120))
    }
}
