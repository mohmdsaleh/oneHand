package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeSectorsTest {
    private val up = ActionRef.action("a")
    private val mid = ActionRef.action("b")
    private val down = ActionRef.action("c")
    private val three = listOf(SwipeSector(-90, -30, down), SwipeSector(-30, 30, mid), SwipeSector(30, 90, up))

    @Test fun angleOfStraightInwardIsZero() = assertEquals(0f, SwipeSectors.angleDeg(50f, 0f), 0.01f)

    @Test fun upwardSwipeIsPositive() = assertEquals(45f, SwipeSectors.angleDeg(50f, 50f), 0.01f)

    @Test fun findsTheRightSector() {
        assertEquals(up, SwipeSectors.find(three, 60f)?.action)
        assertEquals(mid, SwipeSectors.find(three, 0f)?.action)
        assertEquals(down, SwipeSectors.find(three, -60f)?.action)
    }

    @Test fun boundaryBelongsToTheUpperSector() = assertEquals(up, SwipeSectors.find(three, 30f)?.action)

    @Test fun straightUpAtTheTopIsStillInside() = assertEquals(up, SwipeSectors.find(three, 90f)?.action)

    @Test fun emptySectorsAreSkipped() = assertNull(SwipeSectors.find(listOf(SwipeSector(-90, 90)), 0f))

    @Test fun evenSplitCoversTheWholeHalfCircle() {
        val s = SwipeSectors.evenSplit(3)
        assertEquals(3, s.size)
        assertEquals(-90, s.first().fromDeg)
        assertEquals(90, s.last().toDeg)
        assertTrue(s.zipWithNext().all { (a, b) -> a.toDeg == b.fromDeg })
    }

    @Test fun sanitizeKeepsRangesValid() {
        val s = SwipeSectors.sanitized(listOf(SwipeSector(100, 5), SwipeSector(10, 10)))
        assertTrue(s.all { it.fromDeg in -90..89 && it.toDeg > it.fromDeg && it.toDeg <= 90 })
    }
}
