package com.appname.onehand.core.model

import kotlin.math.hypot
import kotlin.math.min

enum class MouseButton(val mask: Int) { LEFT(1), RIGHT(2), MIDDLE(4), BACK(8), FORWARD(16) }

/** One finger on the pad. */
data class TouchPoint(val id: Int, val x: Float, val y: Float)

/** What the pad asks the virtual mouse to do. */
sealed interface MouseCommand {
    /** Moves the pointer by this many pixels. */
    data class Move(val dx: Float, val dy: Float) : MouseCommand

    data class Down(val button: MouseButton) : MouseCommand
    data class Up(val button: MouseButton) : MouseCommand

    /** Wheel movement in notches: positive [v] = wheel up (content moves down), positive [h] = wheel right. */
    data class Scroll(val h: Float, val v: Float) : MouseCommand

    /** Pinch zoom as Ctrl + wheel: positive [notches] = zoom in. */
    data class Zoom(val notches: Float) : MouseCommand

    /** Three fingers swiped: switch app (left/right), Recents (up), Home (down). */
    data class Swipe(val dir: SwipeDir) : MouseCommand
}

/**
 * The gestures of a laptop touchpad, as a state machine that knows nothing about Android.
 *
 *  - one finger moves the pointer (small jitters below [slopPx] are ignored, so a tap doesn't nudge it);
 *  - a quick tap is a left click, two quick taps a double click;
 *  - tap and then touch again and move: a left drag, released when the finger lifts;
 *  - touch and hold without moving: the same drag (drag and drop with one finger);
 *  - two fingers moving scroll, pinching zooms (Ctrl + wheel), a quick two-finger tap is a right click
 *    and a quick three-finger tap a middle click.
 *
 * Feed it the fingers that are on the pad area. It answers with commands for the mouse.
 */
class TouchpadEngine(
    private val slopPx: Float,
    /** Finger travel that equals one wheel notch. */
    private val scrollStepPx: Float,
    private val tapMs: Long = 250L,
    private val doubleTapMs: Long = 300L,
    /** Holding one finger still this long starts a drag. */
    val holdMs: Long = 450L,
    /** Change in finger distance that equals one zoom notch. */
    private val zoomStepPx: Float = scrollStepPx * 1.5f,
    /** Finger travel of a three-finger swipe. */
    private val swipePx: Float = scrollStepPx * 3f,
    /** A quick tap at ([x],[y]) of the pad clicks this button instead of the left one (corner taps). */
    private val cornerButton: (Float, Float) -> MouseButton? = { _, _ -> null },
    private val threeFingerSwipe: () -> Boolean = { true },
    private val speed: () -> Float = { 1f },
    private val scrollSpeed: () -> Float = { 1f },
    /** Content follows the fingers, as on a phone. */
    private val natural: () -> Boolean = { true },
    /** 0..1: how much a fast finger speeds the pointer up. */
    private val acceleration: () -> Float = { 0.6f },
    /** Off: a tap does not click (corner taps and two-finger taps still do). */
    private val tapToClick: () -> Boolean = { true },
) {
    private enum class Mode { IDLE, POINTER, DRAG, SCROLL, SCROLL_END }

    private var mode = Mode.IDLE
    private var lastX = 0f
    private var lastY = 0f
    private var startX = 0f
    private var startY = 0f
    private var startTime = 0L
    private var moved = false
    private var lastTapUp = -1L

    private var twoStart = 0L
    private var twoMoved = false
    private var centerX = 0f
    private var centerY = 0f
    private var startCenterX = 0f
    private var startCenterY = 0f
    private var maxFingers = 0
    private var startDist = 0f
    private var lastDist = 0f
    private var zooming = false
    private var swiped = false

    val isDragging: Boolean get() = mode == Mode.DRAG

    /** One finger is down and still: a [onTick] at [holdMs] after the touch will start a drag. */
    val holdPending: Boolean get() = mode == Mode.POINTER && !moved

    /** Call [holdMs] after the first finger touched. A finger that is still down and hasn't moved starts a drag. */
    fun onTick(time: Long): List<MouseCommand> {
        if (!holdPending || time - startTime < holdMs) return emptyList()
        mode = Mode.DRAG
        lastTapUp = -1L
        return listOf(MouseCommand.Down(MouseButton.LEFT))
    }

    /** The first finger touched the pad. */
    fun onDown(time: Long, points: List<TouchPoint>): List<MouseCommand> {
        val p = points.first()
        startX = p.x; startY = p.y; lastX = p.x; lastY = p.y
        startTime = time
        moved = false
        if (lastTapUp >= 0 && time - lastTapUp <= doubleTapMs) {
            // Tap, then touch again: the press is held until the finger lifts, so moving drags.
            mode = Mode.DRAG
            lastTapUp = -1L
            return listOf(MouseCommand.Down(MouseButton.LEFT))
        }
        mode = Mode.POINTER
        maxFingers = 1
        return emptyList()
    }

    /** A finger was added or lifted while others stay down. [points] are the fingers now on the pad. */
    fun onPointerChange(time: Long, points: List<TouchPoint>): List<MouseCommand> {
        if (mode == Mode.IDLE) return emptyList()
        if (points.size >= 2) {
            if (mode == Mode.SCROLL || mode == Mode.SCROLL_END) {
                updateCenter(points)
                maxFingers = maxOf(maxFingers, points.size)
                return emptyList()
            }
            val release = if (mode == Mode.DRAG) listOf(MouseCommand.Up(MouseButton.LEFT)) else emptyList()
            mode = Mode.SCROLL
            twoStart = time
            twoMoved = false
            zooming = false
            swiped = false
            maxFingers = points.size
            lastTapUp = -1L
            updateCenter(points)
            startDist = distance(points); lastDist = startDist
            startCenterX = centerX; startCenterY = centerY
            return release
        }
        if (points.size == 1) {
            if (mode == Mode.SCROLL) mode = Mode.SCROLL_END // wait for the other finger so the pointer doesn't jump
            val p = points.first()
            lastX = p.x; lastY = p.y
        }
        return emptyList()
    }

    fun onMove(time: Long, points: List<TouchPoint>): List<MouseCommand> {
        when (mode) {
            Mode.POINTER, Mode.DRAG -> {
                val p = points.firstOrNull() ?: return emptyList()
                val dx = p.x - lastX
                val dy = p.y - lastY
                lastX = p.x; lastY = p.y
                if (mode == Mode.POINTER && !moved) {
                    if (hypot(p.x - startX, p.y - startY) <= slopPx) return emptyList()
                    moved = true // from here on the finger is moving the pointer, not tapping
                    return emptyList()
                }
                moved = true
                if (dx == 0f && dy == 0f) return emptyList()
                val gain = speed() * (1f + min(hypot(dx, dy) / ACCEL_PX, 1.5f) * acceleration())
                return listOf(MouseCommand.Move(dx * gain, dy * gain))
            }

            Mode.SCROLL -> {
                if (points.size < 2) return emptyList()
                val oldX = centerX
                val oldY = centerY
                updateCenter(points)
                if (!twoMoved) {
                    val travel = hypot(centerX - startCenterX, centerY - startCenterY)
                    val spread = kotlin.math.abs(distance(points) - startDist)
                    if (travel <= slopPx && spread <= slopPx) return emptyList()
                    twoMoved = true
                    // Fingers moving apart or together more than they travel together: a pinch.
                    zooming = points.size == 2 && spread > travel * 1.2f
                    lastDist = distance(points)
                    return emptyList()
                }
                if (maxFingers >= 3) {
                    if (!threeFingerSwipe() || swiped) return emptyList()
                    val sx = centerX - startCenterX
                    val sy = centerY - startCenterY
                    if (maxOf(kotlin.math.abs(sx), kotlin.math.abs(sy)) < swipePx) return emptyList()
                    swiped = true
                    val dir = if (kotlin.math.abs(sx) >= kotlin.math.abs(sy)) (if (sx > 0) SwipeDir.RIGHT else SwipeDir.LEFT) else (if (sy > 0) SwipeDir.DOWN else SwipeDir.UP)
                    return listOf(MouseCommand.Swipe(dir))
                }
                if (zooming) {
                    val dist = distance(points)
                    val notches = (dist - lastDist) / zoomStepPx
                    if (kotlin.math.abs(notches) < 0.25f) return emptyList()
                    lastDist = dist
                    return listOf(MouseCommand.Zoom(notches))
                }
                val dx = centerX - oldX
                val dy = centerY - oldY
                val k = scrollSpeed() / scrollStepPx
                val v = (if (natural()) dy else -dy) * k
                val h = (if (natural()) -dx else dx) * k
                return if (v == 0f && h == 0f) emptyList() else listOf(MouseCommand.Scroll(h, v))
            }

            Mode.SCROLL_END, Mode.IDLE -> return emptyList()
        }
    }

    /** Every finger lifted. */
    fun onUp(time: Long): List<MouseCommand> {
        val out = mutableListOf<MouseCommand>()
        when (mode) {
            Mode.POINTER -> {
                if (!moved && time - startTime <= tapMs) {
                    val corner = cornerButton(startX, startY)
                    if (corner != null || tapToClick()) {
                        val b = corner ?: MouseButton.LEFT
                        out += MouseCommand.Down(b)
                        out += MouseCommand.Up(b)
                    }
                    lastTapUp = if (corner == null && tapToClick()) time else -1L
                } else {
                    lastTapUp = -1L
                }
            }

            Mode.DRAG -> {
                out += MouseCommand.Up(MouseButton.LEFT)
                lastTapUp = -1L
            }

            Mode.SCROLL, Mode.SCROLL_END -> {
                if (!twoMoved && time - twoStart <= tapMs) {
                    val b = if (maxFingers >= 3) MouseButton.MIDDLE else MouseButton.RIGHT
                    out += MouseCommand.Down(b)
                    out += MouseCommand.Up(b)
                }
                lastTapUp = -1L
            }

            Mode.IDLE -> Unit
        }
        mode = Mode.IDLE
        return out
    }

    fun onCancel(): List<MouseCommand> {
        val out = if (mode == Mode.DRAG) listOf(MouseCommand.Up(MouseButton.LEFT)) else emptyList()
        mode = Mode.IDLE
        lastTapUp = -1L
        return out
    }

    private fun distance(points: List<TouchPoint>): Float =
        if (points.size < 2) 0f else hypot(points[0].x - points[1].x, points[0].y - points[1].y)

    private fun updateCenter(points: List<TouchPoint>) {
        centerX = points.sumOf { it.x.toDouble() }.toFloat() / points.size
        centerY = points.sumOf { it.y.toDouble() }.toFloat() / points.size
    }

    companion object {
        /** Finger speed (px per event) at which the pointer starts to accelerate. */
        const val ACCEL_PX = 24f
    }
}
