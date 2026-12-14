package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondRingTest {
    private fun geo(second: Boolean) = PieGeometry.anchored(
        Edge.RIGHT, 1000f, 1000f, 2000f, 300f, 0.4f, 4, false, true, 20f, 80f, 3, false, false, ext2Reserve = second,
    )

    @Test fun secondBandSitsOutsideTheFirstRing() {
        val g = geo(true)
        assertTrue(g.ring2Inner >= g.ringOuter)
        assertEquals(g.ring2Outer, g.outerExtent, 0.001f)
        assertEquals(g.ringOuter, geo(false).outerExtent, 0.001f)
    }

    @Test fun ringButtonExtensionIsHitInTheSecondBandOnly() {
        val g = geo(true)
        val owner = ExtOwner.ring(1)
        val theta = g.extItemCenter(owner, 3, 1)
        val mid = (g.ring2Inner + g.ring2Outer) / 2f
        val rad = Math.toRadians(theta.toDouble())
        // Right edge: the pie opens to the left of centerX.
        val x = g.centerX - (mid * Math.cos(rad)).toFloat()
        val y = g.centerY + (mid * Math.sin(rad)).toFloat()
        assertNotNull(g.extHitAt(x, y, owner, 3))
        val ringMid = (g.ringInner + g.ringOuter) / 2f
        val x2 = g.centerX - (ringMid * Math.cos(rad)).toFloat()
        val y2 = g.centerY + (ringMid * Math.sin(rad)).toFloat()
        assertNull(g.extHitAt(x2, y2, owner, 3))
        assertFalse(g.extInner(owner) == g.extInner(0))
    }
}
