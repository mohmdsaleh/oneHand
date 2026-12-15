package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class GridLayoutTest {
    private fun a(id: String, span: Int = 1) = ActionRef.action(id).copy(span = span)

    @Test fun spansTakeColumnsAndDividersEndRows() {
        val refs = listOf(a("x"), a("y", 2), a("z"), a(ActionIds.GRID_DIVIDER), a("w"))
        val rows = GridLayout.rows(refs, refs.indices.toList(), 3)
        assertEquals(listOf(listOf(0, 1), listOf(2), listOf(3), listOf(4)), rows)
    }

    @Test fun widgetAloneInRow() {
        val refs = listOf(a("x"), a(ActionIds.GRID_W_CLOCK), a("y"))
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), GridLayout.rows(refs, refs.indices.toList(), 4))
    }

    @Test fun wideItemWrapsWhenItDoesNotFit() {
        val refs = listOf(a("x"), a("y"), a("z", 3))
        assertEquals(listOf(listOf(0, 1), listOf(2)), GridLayout.rows(refs, refs.indices.toList(), 3))
    }
}

class GridFreeTest {
    @Test fun autoPositionIsReadingOrder() {
        assertEquals(0f to 0f, GridFree.autoXY(0, 4, 60))
        assertEquals(68f to 0f, GridFree.autoXY(1, 4, 60))
        assertEquals(0f to 68f, GridFree.autoXY(4, 4, 60))
    }

    @Test fun fractionRoundTrips() {
        val r = ActionRef.action("x").withPos(0.5f, 0.25f)
        val (x, y) = GridFree.xy(r, 0, 4, 60, 300f, 200f)
        val (fx, fy) = GridFree.fraction(x, y, 60, 300f, 200f)
        assertEquals(0.5f, fx, 0.001f)
        assertEquals(0.25f, fy, 0.001f)
    }
}

class GridSnapTest {
    @Test fun snapsToGrid() {
        assertEquals(16f, GridFree.snap(13f, 8, emptyList()).first, 0.001f)
    }

    @Test fun edgeBeatsGridAndReportsGuide() {
        val (v, guide) = GridFree.snap(51f, 8, listOf(50f))
        assertEquals(50f, v, 0.001f)
        assertEquals(50f, guide)
    }

    @Test fun noSnapWhenOff() {
        assertEquals(13f, GridFree.snap(13f, 0, listOf(40f)).first, 0.001f)
    }
}
