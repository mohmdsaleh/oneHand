package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnipTest {
    @Test
    fun boxCanBeDrawnInAnyDirection() {
        val expected = SelBox(10f, 20f, 50f, 60f)
        assertEquals(expected, SnipGeometry.fromCorners(10f, 20f, 50f, 60f, 100f, 100f))
        assertEquals(expected, SnipGeometry.fromCorners(50f, 20f, 10f, 60f, 100f, 100f))
        assertEquals(expected, SnipGeometry.fromCorners(50f, 60f, 10f, 20f, 100f, 100f))
        assertEquals(SelBox(0f, 0f, 100f, 40f), SnipGeometry.fromCorners(130f, 40f, -5f, -9f, 100f, 100f))
    }

    @Test
    fun tapGoesFromSmallestToLargerAndAround() {
        val small = SelBox(10f, 10f, 40f, 40f)
        val card = SelBox(5f, 5f, 80f, 80f)
        val screen = SelBox(0f, 0f, 100f, 100f)
        val copy = SelBox(9f, 10f, 41f, 41f)
        val stack = SnipGeometry.targetsAt(listOf(screen, card, small, copy), 20f, 20f, 100f, 100f, 10f)
        assertEquals(listOf(small, card), stack)
        assertEquals(small, SnipGeometry.nextTarget(null, stack))
        assertEquals(card, SnipGeometry.nextTarget(small, stack))
        assertEquals(small, SnipGeometry.nextTarget(card, stack))
        assertNull(SnipGeometry.nextTarget(null, emptyList()))
    }

    @Test
    fun findsAPictureOnAPlainPage() {
        val w = 60
        val h = 80
        val white = -1
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x in 10..39 && y in 20..49) 0xFF303030.toInt() else white
        }
        val found = VisualBlocks.find(pixels, w, h)
        assertTrue(found.any { it.l <= 10f && it.t <= 20f && it.r >= 40f && it.b >= 50f && it.w < 36f && it.h < 36f })
        assertTrue(VisualBlocks.find(IntArray(w * h) { white }, w, h).isEmpty())
    }

    @Test
    fun picturesStackInAColumn() {
        val c = SnipGeometry.column(listOf(100 to 50, 60 to 40), gap = 10, maxHeight = 1000)
        assertEquals(100, c.width)
        assertEquals(100, c.height)
        assertEquals(listOf(0, 60), c.tops)
        assertEquals(50, SnipGeometry.column(listOf(100 to 50, 60 to 40), 10, 50).height)
    }

    @Test
    fun pinKeepsItsShapeWhateverTheZoom() {
        var w = 300f
        repeat(40) { w = PinSize.width(w * 1.1f, 1000, 500, 64, 1080, 2160) }
        assertEquals(1080f, w, 0.01f)
        assertEquals(540, PinSize.height(w, 1000, 500))
        // A tall picture is stopped by its height, and the width follows.
        val tall = PinSize.width(5000f, 500, 2000, 64, 1080, 2000)
        assertEquals(500f, tall, 0.01f)
        assertEquals(2000, PinSize.height(tall, 500, 2000))
    }
}
