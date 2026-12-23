package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeldPointTest {
    private val box = SelBox(10f, 20f, 110f, 220f)

    @Test
    fun cornersAndEdgesGiveTheSpotToEnlarge() {
        assertEquals(10f to 20f, SelectionBox.held(box, BoxGrab.TL, 0f, 0f))
        assertEquals(110f to 220f, SelectionBox.held(box, BoxGrab.BR, 0f, 0f))
        assertEquals(10f to 90f, SelectionBox.held(box, BoxGrab.L, 4f, 90f))
        assertEquals(110f to 20f, SelectionBox.held(box, BoxGrab.T, 500f, 0f))
        assertNull(SelectionBox.held(box, BoxGrab.MOVE, 50f, 50f))
    }
}
