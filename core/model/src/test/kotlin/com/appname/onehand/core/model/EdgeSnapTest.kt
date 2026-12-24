package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeSnapTest {
    private val picture = SelBox(100f, 200f, 400f, 500f)

    private fun snap(box: SelBox, g: BoxGrab) = EdgeSnap.snap(box, g, listOf(picture), 10f, 1000f, 2000f)

    @Test
    fun closeSidesStickAndFarOnesStay() {
        assertEquals(SelBox(100f, 200f, 400f, 530f), snap(SelBox(106f, 195f, 393f, 530f), BoxGrab.NONE))
    }

    @Test
    fun onlyTheHeldSidesMove() {
        assertEquals(SelBox(106f, 195f, 400f, 500f), snap(SelBox(106f, 195f, 393f, 494f), BoxGrab.BR))
    }

    @Test
    fun movingKeepsTheSize() {
        assertEquals(SelBox(100f, 200f, 200f, 300f), snap(SelBox(104f, 203f, 204f, 303f), BoxGrab.MOVE))
    }
}
