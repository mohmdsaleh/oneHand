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

    @Test fun thirdBandSitsOutsideTheSecondAndOpensFromATile() {
        val g = PieGeometry.anchored(
            Edge.RIGHT, 1000f, 1000f, 2000f, 300f, 0.4f, 4, false, true, 20f, 80f, 3, false, false, ext2Reserve = true, ext3Reserve = true,
        )
        assertEquals(g.ring3Outer, g.outerExtent, 0.001f)
        val parent = ExtOwner.ring(1)
        val so = ExtOwner.sub(parent, 2, 4)
        assertTrue(ExtOwner.isSub(so)); assertFalse(ExtOwner.isRing(so))
        assertEquals(parent, ExtOwner.parentOf(so)); assertEquals(2, ExtOwner.tileOf(so)); assertEquals(4, ExtOwner.parentCount(so))
        assertEquals(2, ExtOwner.band(so))
        assertEquals(g.ring3Inner, g.extInner(so), 0.001f)
        // The third band is centered on the tile it grew out of.
        val c = g.extItemCenter(parent, 4, 2)
        val total = g.extPerItemDeg(3) * 3
        val start = g.extStart(so, 3)
        assertEquals(c.coerceIn(-90f + total / 2f, 90f - total / 2f), start + total / 2f, 0.01f)
        // A slice's tile fans out into the second band.
        assertEquals(1, ExtOwner.band(ExtOwner.sub(0, 1, 3)))
    }

    private fun bar(gap: Float) = PieGeometry.anchored(
        Edge.RIGHT, 1000f, 1000f, 2000f, 300f, 0.4f, 0, false, false, 20f, 80f, 0, true, false,
        sliderStyle = SliderStyle.VERTICAL, sliderEdgeGap = gap,
    )

    @Test fun aSliderOnlyHandleKeepsItsBarAtTheChosenDistanceFromTheEdge() {
        val near = bar(30f).lineRect(0)!!
        val far = bar(120f).lineRect(0)!!
        assertEquals(1000f - 30f, near.right, 0.5f)
        assertTrue(far.right < near.right)
        // Automatic: close to the edge, not a whole pie radius away.
        val auto = bar(-1f).lineRect(0)!!
        assertTrue(1000f - auto.right < 300f)
    }
}
