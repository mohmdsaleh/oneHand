package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinResizeTest {
    @Test fun edgesGrowTheWayTheyArePulled() {
        val corner = PinResize.edges(2f, 3f, 400f, 200f, 20f)
        assertTrue(corner.left && corner.top)
        assertFalse(corner.right || corner.bottom)
        assertFalse(PinResize.edges(200f, 100f, 400f, 200f, 20f).any)
        assertEquals(450f, PinResize.width(400f, 0.5f, corner, -50f, 0f), 0.01f)
        val bottom = PinResize.edges(200f, 199f, 400f, 200f, 20f)
        assertEquals(500f, PinResize.width(400f, 0.5f, bottom, 0f, 50f), 0.01f)
    }
}
