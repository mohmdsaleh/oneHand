package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkShapesTest {
    @Test
    fun zigzagKeepsItsCorners() {
        val corners = listOf(Pt(0f, 0f), Pt(100f, 0f), Pt(100f, 100f), Pt(200f, 100f))
        val stroke = corners.zipWithNext().flatMap { (a, b) -> (0 until 20).map { Pt(a.x + (b.x - a.x) * it / 20f, a.y + (b.y - a.y) * it / 20f) } } + corners.last()
        assertEquals(corners, Polyline.fromStroke(stroke, 8f))
        assertEquals(3, Polyline.merge(listOf(Pt(0f, 0f), Pt(98f, 2f), Pt(100f, 0f), Pt(200f, 0f)), 1, 10f).size)
        assertEquals(Pt(50f, 0f), Polyline.middles(corners).first())
    }

    @Test
    fun tableKeepsWordsInPlace() {
        val small = TableCells.number(2, 2)
        var text = TableCells.set("", small, 3, "د")
        text = TableCells.set(text, small, 0, "أ")
        val wide = TableCells.number(2, 3)
        val grown = TableCells.cells(TableCells.resize(text, small, wide), wide)
        assertEquals(listOf("أ", "", "", "", "د", ""), grown)
        assertEquals(3, TableCells.rows(0))
    }
}
