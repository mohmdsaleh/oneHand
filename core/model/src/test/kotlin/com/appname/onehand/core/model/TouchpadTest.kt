package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchpadTest {
    private fun engine(natural: Boolean = true, speed: Float = 1f) =
        TouchpadEngine(slopPx = 10f, scrollStepPx = 40f, speed = { speed }, scrollSpeed = { 1f }, natural = { natural })

    private fun p(x: Float, y: Float, id: Int = 0) = TouchPoint(id, x, y)

    private val click = listOf(MouseCommand.Down(MouseButton.LEFT), MouseCommand.Up(MouseButton.LEFT))

    @Test
    fun aQuickTapIsALeftClick() {
        val e = engine()
        assertEquals(emptyList<MouseCommand>(), e.onDown(0, listOf(p(100f, 100f))))
        assertEquals(emptyList<MouseCommand>(), e.onMove(20, listOf(p(103f, 102f))))
        assertEquals(click, e.onUp(80))
    }

    @Test
    fun aSlowTouchIsNotAClick() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f)))
        assertEquals(emptyList<MouseCommand>(), e.onUp(600))
    }

    @Test
    fun movingTheFingerMovesThePointerAfterTheSlop() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f)))
        // Inside the slop nothing moves, so a tap never nudges the pointer.
        assertEquals(emptyList<MouseCommand>(), e.onMove(10, listOf(p(104f, 100f))))
        // Past the slop the finger starts moving the pointer, in the same direction.
        e.onMove(20, listOf(p(130f, 100f)))
        val cmds = e.onMove(30, listOf(p(140f, 110f)))
        val move = cmds.single() as MouseCommand.Move
        assertTrue(move.dx > 0f && move.dy > 0f)
        assertEquals(move.dx, move.dy, 0.001f)
        // No click when the finger lifts after moving.
        assertEquals(emptyList<MouseCommand>(), e.onUp(60))
    }

    @Test
    fun pointerSpeedSettingScalesTheMovement() {
        fun travel(speed: Float): Float {
            val e = engine(speed = speed)
            e.onDown(0, listOf(p(0f, 0f)))
            e.onMove(10, listOf(p(30f, 0f)))
            return (e.onMove(20, listOf(p(36f, 0f))).single() as MouseCommand.Move).dx
        }
        assertTrue(travel(2f) > travel(1f) * 1.9f)
    }

    @Test
    fun fastMovementAcceleratesThePointer() {
        val e = engine()
        e.onDown(0, listOf(p(0f, 0f)))
        e.onMove(10, listOf(p(30f, 0f)))
        val slow = (e.onMove(20, listOf(p(32f, 0f))).single() as MouseCommand.Move).dx / 2f
        val fast = (e.onMove(30, listOf(p(92f, 0f))).single() as MouseCommand.Move).dx / 60f
        assertTrue(fast > slow)
    }

    @Test
    fun tapThenTouchAndMoveIsADrag() {
        val e = engine()
        e.onDown(0, listOf(p(50f, 50f)))
        assertEquals(click, e.onUp(60))
        // Touch again quickly: the button goes down and stays down while the finger moves.
        assertEquals(listOf(MouseCommand.Down(MouseButton.LEFT)), e.onDown(200, listOf(p(50f, 50f))))
        assertTrue(e.isDragging)
        val m = e.onMove(220, listOf(p(70f, 60f))).single() as MouseCommand.Move
        assertTrue(m.dx > 0f)
        assertEquals(listOf(MouseCommand.Up(MouseButton.LEFT)), e.onUp(400))
    }

    @Test
    fun twoTapsInARowAreADoubleClick() {
        val e = engine()
        val all = mutableListOf<MouseCommand>()
        all += e.onDown(0, listOf(p(10f, 10f))); all += e.onUp(50)
        all += e.onDown(150, listOf(p(10f, 10f))); all += e.onUp(200)
        assertEquals(click + click, all)
    }

    @Test
    fun aTapLongAfterTheLastOneIsASingleClick() {
        val e = engine()
        e.onDown(0, listOf(p(10f, 10f))); e.onUp(50)
        assertEquals(emptyList<MouseCommand>(), e.onDown(1000, listOf(p(10f, 10f))))
        assertEquals(click, e.onUp(1050))
    }

    @Test
    fun twoFingersMovingScroll() {
        val e = engine(natural = true)
        e.onDown(0, listOf(p(100f, 200f, 0)))
        e.onPointerChange(10, listOf(p(100f, 200f, 0), p(160f, 200f, 1)))
        e.onMove(20, listOf(p(100f, 180f, 0), p(160f, 180f, 1)))  // past the slop
        val up = e.onMove(30, listOf(p(100f, 140f, 0), p(160f, 140f, 1))).single() as MouseCommand.Scroll
        // Fingers moved up by 40 px = one notch; natural scrolling: content follows, so the wheel turns down.
        assertEquals(-1f, up.v, 0.001f)
        assertEquals(0f, up.h, 0.001f)
        // Classic direction is the opposite.
        val c = engine(natural = false)
        c.onDown(0, listOf(p(100f, 200f, 0)))
        c.onPointerChange(10, listOf(p(100f, 200f, 0), p(160f, 200f, 1)))
        c.onMove(20, listOf(p(100f, 180f, 0), p(160f, 180f, 1)))
        val classic = c.onMove(30, listOf(p(100f, 140f, 0), p(160f, 140f, 1))).single() as MouseCommand.Scroll
        assertEquals(1f, classic.v, 0.001f)
    }

    @Test
    fun twoFingersMovingSideways() {
        val e = engine(natural = true)
        e.onDown(0, listOf(p(100f, 200f, 0)))
        e.onPointerChange(10, listOf(p(100f, 200f, 0), p(160f, 200f, 1)))
        e.onMove(20, listOf(p(80f, 200f, 0), p(140f, 200f, 1)))
        val s = e.onMove(30, listOf(p(40f, 200f, 0), p(100f, 200f, 1))).single() as MouseCommand.Scroll
        assertEquals(1f, s.h, 0.001f) // fingers moved left, content moves left: wheel right
        assertEquals(0f, s.v, 0.001f)
    }

    @Test
    fun aQuickTwoFingerTapIsARightClick() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f, 0)))
        e.onPointerChange(20, listOf(p(100f, 100f, 0), p(150f, 100f, 1)))
        assertEquals(
            listOf(MouseCommand.Down(MouseButton.RIGHT), MouseCommand.Up(MouseButton.RIGHT)),
            e.onUp(120),
        )
    }

    @Test
    fun scrollingDoesNotEndInARightClickOrAJump() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f, 0)))
        e.onPointerChange(20, listOf(p(100f, 100f, 0), p(150f, 100f, 1)))
        e.onMove(40, listOf(p(100f, 60f, 0), p(150f, 60f, 1)))
        // One finger lifts: the pointer must not move while the other one is still down.
        e.onPointerChange(80, listOf(p(150f, 60f, 1)))
        assertEquals(emptyList<MouseCommand>(), e.onMove(90, listOf(p(190f, 30f, 1))))
        assertEquals(emptyList<MouseCommand>(), e.onUp(120))
    }

    @Test
    fun aSecondFingerDuringADragLetsGoOfTheButton() {
        val e = engine()
        e.onDown(0, listOf(p(0f, 0f))); e.onUp(40)
        e.onDown(100, listOf(p(0f, 0f)))
        assertEquals(
            listOf(MouseCommand.Up(MouseButton.LEFT)),
            e.onPointerChange(150, listOf(p(0f, 0f, 0), p(50f, 0f, 1))),
        )
    }

    @Test
    fun cancelReleasesAHeldButton() {
        val e = engine()
        e.onDown(0, listOf(p(0f, 0f))); e.onUp(40)
        e.onDown(100, listOf(p(0f, 0f)))
        assertEquals(listOf(MouseCommand.Up(MouseButton.LEFT)), e.onCancel())
        assertEquals(emptyList<MouseCommand>(), e.onCancel())
    }

    @Test
    fun holdingOneFingerStillStartsADragThatEndsOnLift() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f)))
        assertTrue(e.holdPending)
        assertEquals(emptyList<MouseCommand>(), e.onTick(200))
        assertEquals(listOf(MouseCommand.Down(MouseButton.LEFT)), e.onTick(500))
        assertTrue(e.isDragging)
        assertTrue(e.onMove(520, listOf(p(130f, 100f))).single() is MouseCommand.Move)
        assertEquals(listOf(MouseCommand.Up(MouseButton.LEFT)), e.onUp(800))
    }

    @Test
    fun aFingerThatMovedNeverStartsAHoldDrag() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f)))
        e.onMove(50, listOf(p(150f, 100f)))
        assertTrue(!e.holdPending)
        assertEquals(emptyList<MouseCommand>(), e.onTick(600))
    }

    @Test
    fun threeFingerTapIsAMiddleClickAndTwoIsARightClick() {
        val e = engine()
        e.onDown(0, listOf(p(0f, 0f, 0)))
        e.onPointerChange(10, listOf(p(0f, 0f, 0), p(50f, 0f, 1)))
        e.onPointerChange(20, listOf(p(0f, 0f, 0), p(50f, 0f, 1), p(100f, 0f, 2)))
        assertEquals(listOf(MouseCommand.Down(MouseButton.MIDDLE), MouseCommand.Up(MouseButton.MIDDLE)), e.onUp(100))
        e.onDown(1000, listOf(p(0f, 0f, 0)))
        e.onPointerChange(1010, listOf(p(0f, 0f, 0), p(50f, 0f, 1)))
        assertEquals(listOf(MouseCommand.Down(MouseButton.RIGHT), MouseCommand.Up(MouseButton.RIGHT)), e.onUp(1100))
    }

    @Test
    fun pinchingZoomsAndMovingTogetherScrolls() {
        val e = engine()
        e.onDown(0, listOf(p(100f, 100f, 0)))
        e.onPointerChange(10, listOf(p(100f, 100f, 0), p(160f, 100f, 1)))
        e.onMove(20, listOf(p(90f, 100f, 0), p(170f, 100f, 1))) // decides: spreading apart = pinch
        val z = e.onMove(30, listOf(p(60f, 100f, 0), p(200f, 100f, 1)))
        assertTrue((z.single() as MouseCommand.Zoom).notches > 0f)
        e.onUp(100)

        e.onDown(1000, listOf(p(100f, 100f, 0)))
        e.onPointerChange(1010, listOf(p(100f, 100f, 0), p(160f, 100f, 1)))
        e.onMove(1020, listOf(p(100f, 140f, 0), p(160f, 140f, 1)))
        val s = e.onMove(1030, listOf(p(100f, 190f, 0), p(160f, 190f, 1)))
        assertTrue(s.single() is MouseCommand.Scroll)
    }

    @Test
    fun cornerTapsClickOtherButtons() {
        val e = TouchpadEngine(slopPx = 10f, scrollStepPx = 40f, cornerButton = { x, y -> if (x > 90f && y > 90f) MouseButton.RIGHT else null })
        e.onDown(0, listOf(p(95f, 95f)))
        assertEquals(listOf(MouseCommand.Down(MouseButton.RIGHT), MouseCommand.Up(MouseButton.RIGHT)), e.onUp(50))
        e.onDown(100, listOf(p(10f, 10f)))
        assertEquals(click, e.onUp(150))
    }

    @Test
    fun threeFingersSwipeOncePerGesture() {
        val e = TouchpadEngine(slopPx = 10f, scrollStepPx = 40f)
        e.onDown(0, listOf(p(100f, 100f, 0)))
        e.onPointerChange(10, listOf(p(100f, 100f, 0), p(150f, 100f, 1)))
        e.onPointerChange(20, listOf(p(100f, 100f, 0), p(150f, 100f, 1), p(200f, 100f, 2)))
        e.onMove(30, listOf(p(130f, 100f, 0), p(180f, 100f, 1), p(230f, 100f, 2)))
        val cmds = e.onMove(40, listOf(p(300f, 100f, 0), p(350f, 100f, 1), p(400f, 100f, 2)))
        assertEquals(listOf(MouseCommand.Swipe(SwipeDir.RIGHT)), cmds)
        assertEquals(emptyList<MouseCommand>(), e.onMove(50, listOf(p(500f, 100f, 0), p(550f, 100f, 1), p(600f, 100f, 2))))
        assertEquals(emptyList<MouseCommand>(), e.onUp(100))
    }

    @Test
    fun withTapToClickOffATapDoesNothingButCornerTapsStillClick() {
        val off = TouchpadEngine(slopPx = 10f, scrollStepPx = 40f, tapToClick = { false }, cornerButton = { x, _ -> if (x > 200f) MouseButton.RIGHT else null })
        off.onDown(0, listOf(p(100f, 100f)))
        assertEquals(emptyList<MouseCommand>(), off.onUp(80))
        off.onDown(200, listOf(p(250f, 100f)))
        assertEquals(listOf(MouseCommand.Down(MouseButton.RIGHT), MouseCommand.Up(MouseButton.RIGHT)), off.onUp(260))
    }

    @Test
    fun accelerationOfZeroKeepsThePointerLinear() {
        fun gain(accel: Float): Float {
            val e = TouchpadEngine(slopPx = 10f, scrollStepPx = 40f, acceleration = { accel })
            e.onDown(0, listOf(p(0f, 0f)))
            e.onMove(10, listOf(p(30f, 0f)))
            return (e.onMove(20, listOf(p(90f, 0f))).single() as MouseCommand.Move).dx / 60f
        }
        assertEquals(1f, gain(0f), 0.001f)
        assertTrue(gain(1f) > gain(0.3f))
    }
}
