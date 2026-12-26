package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PeekTest {
    @Test fun dragsOnlySidewaysAndDropsByHeight() {
        val state = PeekState()
        state.hold("a", 900f)
        state.move(880f, 100f, canDrag = true)
        assertFalse(state.dragging)
        state.move(500f, 100f, canDrag = true)
        assertEquals(PeekZone.SPLIT, state.zone(500f, 100f, 2000f, 100f))
        assertEquals(PeekZone.WINDOW, state.zone(500f, 1000f, 2000f, 100f))
        assertEquals(PeekZone.NONE, state.zone(500f, 1900f, 2000f, 100f))
        // Back over the list.
        assertEquals(PeekZone.NONE, state.zone(890f, 100f, 2000f, 100f))
    }
}
