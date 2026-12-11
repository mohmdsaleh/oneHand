package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HandleGesturesTest {
    private val slop = 20f

    @Test
    fun shortStillTouchIsATapAndLongOneIsALongPress() {
        assertEquals(HandleGesture.TAP, HandleGestureClassifier.classify(2f, 3f, 120, slop))
        assertEquals(HandleGesture.LONG_PRESS, HandleGestureClassifier.classify(2f, 3f, 600, slop))
    }

    @Test
    fun verticalMovementIsASwipeUpOrDown() {
        assertEquals(HandleGesture.SWIPE_UP, HandleGestureClassifier.classify(5f, -80f, 200, slop))
        assertEquals(HandleGesture.SWIPE_DOWN, HandleGestureClassifier.classify(-5f, 80f, 900, slop))
    }

    @Test
    fun sidewaysMovementBelongsToThePie() {
        assertNull(HandleGestureClassifier.classify(-90f, 10f, 200, slop))
        assertNull(HandleGestureClassifier.classify(40f, 30f, 200, slop))
    }

    @Test
    fun doubleTapNeedsAQuickSecondTap() {
        assertTrue(HandleGestureClassifier.isDoubleTap(1000, 1250))
        assertFalse(HandleGestureClassifier.isDoubleTap(1000, 1400))
        assertFalse(HandleGestureClassifier.isDoubleTap(null, 1000))
    }

    @Test
    fun gesturesCanBeSetAndRead() {
        val ref = ActionRef.action(ActionIds.SCREENSHOT)
        val g = HandleGestures().with(HandleGesture.DOUBLE_TAP, ref)
        assertEquals(ref, g[HandleGesture.DOUBLE_TAP])
        assertTrue(g.any)
        assertFalse(HandleGestures().any)
    }
}
