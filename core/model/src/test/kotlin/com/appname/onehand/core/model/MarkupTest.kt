package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class MarkupTest {
    private fun path(vararg corners: Pt, steps: Int = 20): List<Pt> =
        corners.toList().zipWithNext().flatMap { (a, b) ->
            (0 until steps).map { Pt(a.x + (b.x - a.x) * it / steps, a.y + (b.y - a.y) * it / steps) }
        } + corners.last()

    private fun kind(points: List<Pt>) = ShapeRecognizer.recognize(points, 20f)?.tool

    @Test
    fun recognizesHandDrawnShapes() {
        assertEquals(MarkTool.LINE, kind(path(Pt(0f, 0f), Pt(200f, 6f))))
        assertEquals(MarkTool.RECT, kind(path(Pt(0f, 0f), Pt(200f, 3f), Pt(198f, 100f), Pt(2f, 102f), Pt(1f, 4f))))
        assertEquals(MarkTool.TRIANGLE, kind(path(Pt(100f, 0f), Pt(200f, 160f), Pt(0f, 160f), Pt(98f, 3f))))
        val circle = (0..60).map { Pt(100 + 80 * cos(it * 0.104f), 100 + 80 * sin(it * 0.104f)) }
        assertEquals(MarkTool.OVAL, kind(circle))
        assertEquals(MarkTool.ARROW, kind(path(Pt(0f, 100f), Pt(200f, 100f), Pt(170f, 75f), Pt(200f, 100f), Pt(170f, 125f))))
    }

    @Test
    fun levelLineIsSnappedAndScribbleKept() {
        assertEquals(0f, ShapeRecognizer.recognize(path(Pt(0f, 0f), Pt(200f, 8f)), 20f)!!.to.y)
        assertNull(kind(path(Pt(0f, 0f), Pt(100f, 90f), Pt(20f, 100f), Pt(160f, 10f), Pt(180f, 120f))))
        assertNull(kind(path(Pt(0f, 0f), Pt(5f, 5f))))
    }

    @Test
    fun snapsAnglesAndSquares() {
        val end = MarkGeometry.snapAngle(Pt(0f, 0f), Pt(100f, 5f))
        assertEquals(0f, end.y, 0.01f)
        assertEquals(45f, MarkGeometry.heading(Pt(0f, 0f), Pt(10f, -10f)), 0.01f)
        assertEquals(Pt(-30f, 30f), MarkGeometry.square(Pt(0f, 0f), Pt(-30f, 10f)))
    }

    @Test
    fun draggingAnEndOfATurnedBoxKeepsTheOtherInPlace() {
        val box = Mark(MarkTool.RECT, listOf(Pt(0f, 0f), Pt(100f, 50f)), 0, 4f, angle = 90f)
        val fixed = MarkGeometry.rotate(box.points[0], box.center, 90f)
        val to = Pt(10f, 200f)
        val next = MarkGeometry.dragEnd(box, 1, to)
        val stillThere = MarkGeometry.rotate(next.points[0], next.center, 90f)
        val moved = MarkGeometry.rotate(next.points[1], next.center, 90f)
        assertEquals(fixed.x, stillThere.x, 0.01f)
        assertEquals(fixed.y, stillThere.y, 0.01f)
        assertEquals(to.x, moved.x, 0.01f)
        assertEquals(to.y, moved.y, 0.01f)
    }

    @Test
    fun touchFindsOutlineNotTheInside() {
        val box = Mark(MarkTool.RECT, listOf(Pt(0f, 0f), Pt(100f, 100f)), 0, 4f)
        assertTrue(MarkGeometry.hits(box, Pt(1f, 50f), 10f))
        assertFalse(MarkGeometry.hits(box, Pt(50f, 50f), 10f))
        assertTrue(MarkGeometry.hits(box.copy(filled = true), Pt(50f, 50f), 10f))
        assertTrue(MarkGeometry.hits(box.moved(200f, 0f), Pt(201f, 50f), 10f))
    }
}
