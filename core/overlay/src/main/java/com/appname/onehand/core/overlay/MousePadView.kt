package com.appname.onehand.core.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import com.appname.onehand.core.model.MouseButton
import com.appname.onehand.core.model.MouseCommand
import com.appname.onehand.core.model.TouchPoint
import com.appname.onehand.core.model.TouchpadEngine

class MousePadColors(
    val surface: Int,
    val pad: Int,
    val outline: Int,
    val text: Int,
    val accent: Int,
    val onAccent: Int,
    val danger: Int,
)

interface MousePadListener {
    fun onCommands(commands: List<MouseCommand>)
    fun onButton(button: MouseButton, down: Boolean)
    fun onMoveWindow(dx: Float, dy: Float)
    fun onClose()
    fun onKeyboard()

    /** The pad's own Ctrl/Shift buttons changed; [meta] is the Android meta state to add to pointer events. */
    fun onModifiers(meta: Int) {}

    /** The corner grip was dragged: grow or shrink the window by this much (screen pixels). */
    fun onResizeWindow(dw: Float, dh: Float) {}
    fun onResizeEnd() {}

    /** The transparency button was tapped. */
    fun onOpacity() {}
}

/**
 * The touchpad window. It is one custom view that draws and handles everything:
 *
 * ```
 *  ⋮⋮⋮ drag me                          [X]
 *  ┌─────────────────────────────┐ ┌──┐
 *  │   touch area                │ │▲ │  scroll strip
 *  │                             │ │▼ │
 *  └─────────────────────────────┘ └──┘
 *  [ Left button ]  [ Right button ]
 * ```
 *
 * Each finger belongs to the zone it first touched. Only the fingers in the touch area go to the
 * [TouchpadEngine]; the buttons and the strip are handled here, so holding Left with one finger and
 * moving with another drags, as on a laptop.
 */
@SuppressLint("ViewConstructor")
class MousePadView(
    context: Context,
    private val colors: MousePadColors,
    private val labels: Labels,
    private val listener: MousePadListener,
    speed: () -> Float,
    private val scrollSpeed: () -> Float,
    private val natural: () -> Boolean,
    private val cornerTaps: () -> Boolean = { false },
    private val threeFingerSwipe: () -> Boolean = { true },
    acceleration: () -> Float = { 0.6f },
    tapToClick: () -> Boolean = { true },
    private val haptics: () -> Boolean = { true },
    private val showSideRow: Boolean = true,
) : View(context) {
    class Labels(
        val left: String, val right: String, val hint: String, val close: String,
        val middle: String = "M", val lock: String = "Lock", val keys: String = "Keys",
        val back: String = "Back", val forward: String = "Fwd",
    )

    private enum class Zone { HEADER, CLOSE, PAD, STRIP, HSTRIP, BACK, FORWARD, LEFT, MIDDLE, RIGHT, LOCK, KEYS, CTRL, SHIFT, OPACITY, RESIZE }

    private val d = resources.displayMetrics.density
    private val scrollStepPx = 36f * d
    private val engine = TouchpadEngine(
        slopPx = 8f * d, scrollStepPx = scrollStepPx, speed = speed, scrollSpeed = scrollSpeed, natural = natural,
        threeFingerSwipe = threeFingerSwipe, acceleration = acceleration, tapToClick = tapToClick,
        cornerButton = { x, y ->
            if (!cornerTaps() || padRect.width() <= 0f) null else {
                val rx = (x - padRect.left) / padRect.width()
                val ry = (y - padRect.top) / padRect.height()
                when {
                    rx > 0.78f && ry > 0.72f -> MouseButton.RIGHT
                    rx > 0.78f && ry < 0.28f -> MouseButton.MIDDLE
                    else -> null
                }
            }
        },
    )

    private val zones = HashMap<Int, Zone>()
    private val padIds = ArrayList<Int>()
    private var closeHeld = false
    private var leftHeld = false
    private var rightHeld = false
    private var middleHeld = false
    private var locked = false
    private var keysHeld = false
    private var ctrlOn = false
    private var shiftOn = false
    private val opacityRect = RectF()
    private val resizeRect = RectF()
    private var resizeId = -1
    private var opacityHeld = false
    private val ctrlRect = RectF()
    private val shiftRect = RectF()
    private var headerId = -1
    private var dragX = 0f
    private var dragY = 0f
    private var stripId = -1
    private var stripY = 0f
    private var hStripId = -1
    private var hStripX = 0f
    private var backHeld = false
    private var forwardHeld = false

    private val header = RectF()
    private val closeRect = RectF()
    private val padRect = RectF()
    private val stripRect = RectF()
    private val leftRect = RectF()
    private val rightRect = RectF()
    private val middleRect = RectF()
    private val lockRect = RectF()
    private val keysRect = RectF()
    private val hStripRect = RectF()
    private val backRect = RectF()
    private val forwardRect = RectF()
    private val holdTick = Runnable {
        val cmds = engine.onTick(android.os.SystemClock.uptimeMillis())
        if (cmds.isNotEmpty()) { if (haptics()) performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); emit(cmds) }
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val chevron = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        contentDescription = labels.hint
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val m = 8f * d
        val hh = 40f * d
        val bh = 48f * d
        val sw = 34f * d
        header.set(0f, 0f, w.toFloat(), hh)
        closeRect.set(w - hh, 0f, w.toFloat(), hh)
        val hs = if (showSideRow) 26f * d else 0f
        padRect.set(m, hh, w - m * 2 - sw, h - bh - m - hs - 4f * d)
        stripRect.set(w - m - sw, hh, w - m, h - bh - m - hs - 4f * d)
        val hsTop = h - bh - m - hs
        if (showSideRow) {
            backRect.set(m, hsTop, m + 48f * d, hsTop + hs)
            forwardRect.set(w - m - 48f * d, hsTop, w - m, hsTop + hs)
            hStripRect.set(backRect.right + 6f * d, hsTop, forwardRect.left - 6f * d, hsTop + hs)
        }
        // Ctrl and Shift are narrow, then Left (wide), Middle and Right (wide), so the row stays easy to hit.
        val unit = (w - m * 6) / 7f
        ctrlRect.set(m, h - bh, m + unit, h - m)
        shiftRect.set(ctrlRect.right + m, h - bh, ctrlRect.right + m + unit, h - m)
        leftRect.set(shiftRect.right + m, h - bh, shiftRect.right + m + unit * 2, h - m)
        middleRect.set(leftRect.right + m, h - bh, leftRect.right + m + unit, h - m)
        rightRect.set(middleRect.right + m, h - bh, w - m, h - m)
        val pillH = 26f * d
        val top = (hh - pillH) / 2f
        lockRect.set(m + 4f * d, top, m + 4f * d + 56f * d, top + pillH)
        keysRect.set(lockRect.right + 5f * d, top, lockRect.right + 5f * d + 56f * d, top + pillH)
        opacityRect.set(keysRect.right + 5f * d, top, keysRect.right + 5f * d + 30f * d, top + pillH)
        resizeRect.set(w - 26f * d, h - 26f * d, w.toFloat(), h.toFloat())
    }

    // ------------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val corner = 22f * d
        paint.style = Paint.Style.FILL
        paint.color = colors.surface
        canvas.drawRoundRect(0f, 0f, w, h, corner, corner, paint)
        stroke.color = colors.outline
        stroke.strokeWidth = 1.2f * d
        canvas.drawRoundRect(0.6f * d, 0.6f * d, w - 0.6f * d, h - 0.6f * d, corner, corner, stroke)

        // Grip: three dots, the handle for moving the window.
        paint.color = colors.outline
        for (i in -1..1) canvas.drawCircle(w / 2f + i * 9f * d, header.centerY(), 2.2f * d, paint)

        // Drag lock and keyboard buttons.
        drawPill(canvas, lockRect, labels.lock, locked)
        drawPill(canvas, keysRect, labels.keys, keysHeld)
        drawPill(canvas, opacityRect, "◐", opacityHeld)

        // Close button.
        val cr = 13f * d
        paint.color = if (closeHeld) colors.danger else colors.pad
        canvas.drawCircle(closeRect.centerX(), closeRect.centerY(), cr, paint)
        stroke.color = if (closeHeld) colors.onAccent else colors.text
        stroke.strokeWidth = 2f * d
        val a = 4.5f * d
        canvas.drawLine(closeRect.centerX() - a, closeRect.centerY() - a, closeRect.centerX() + a, closeRect.centerY() + a, stroke)
        canvas.drawLine(closeRect.centerX() - a, closeRect.centerY() + a, closeRect.centerX() + a, closeRect.centerY() - a, stroke)

        // Touch area.
        paint.color = colors.pad
        canvas.drawRoundRect(padRect, 16f * d, 16f * d, paint)
        text.color = colors.outline
        text.textSize = 13f * d
        canvas.drawText(labels.hint, padRect.centerX(), padRect.centerY() + 5f * d, text)

        // Scroll strip with two chevrons.
        paint.color = colors.pad
        canvas.drawRoundRect(stripRect, 16f * d, 16f * d, paint)
        stroke.color = colors.outline
        stroke.strokeWidth = 2.2f * d
        stroke.strokeJoin = Paint.Join.ROUND
        drawChevron(canvas, stripRect.centerX(), stripRect.top + 20f * d, up = true)
        drawChevron(canvas, stripRect.centerX(), stripRect.bottom - 20f * d, up = false)

        // Horizontal scroll strip with the side buttons (browser back and forward) at its ends.
        if (showSideRow) {
            paint.color = colors.pad
            canvas.drawRoundRect(hStripRect, hStripRect.height() / 2f, hStripRect.height() / 2f, paint)
            text.color = colors.outline
            text.textSize = 11f * d
            canvas.drawText("◀  ▶", hStripRect.centerX(), hStripRect.centerY() + 4f * d, text)
            drawPill(canvas, backRect, "◀ ${labels.back}", backHeld)
            drawPill(canvas, forwardRect, "${labels.forward} ▶", forwardHeld)
        }

        // Buttons.
        drawButton(canvas, ctrlRect, "Ctrl", ctrlOn)
        drawButton(canvas, shiftRect, "⇧", shiftOn)
        drawMouseButton(canvas, leftRect, 0, leftHeld || locked)
        drawMouseButton(canvas, middleRect, 1, middleHeld)
        drawMouseButton(canvas, rightRect, 2, rightHeld)
        // Resize grip in the bottom corner.
        text.color = colors.outline
        text.textSize = 13f * d
        canvas.drawText("◢", w - 9f * d, h - 5f * d, text)
    }

    private fun drawChevron(canvas: Canvas, cx: Float, cy: Float, up: Boolean) {
        val w = 7f * d
        val hh = 4f * d
        chevron.reset()
        if (up) {
            chevron.moveTo(cx - w, cy + hh); chevron.lineTo(cx, cy - hh); chevron.lineTo(cx + w, cy + hh)
        } else {
            chevron.moveTo(cx - w, cy - hh); chevron.lineTo(cx, cy + hh); chevron.lineTo(cx + w, cy - hh)
        }
        canvas.drawPath(chevron, stroke)
    }

    private fun drawPill(canvas: Canvas, r: RectF, label: String, on: Boolean) {
        paint.color = if (on) colors.accent else colors.pad
        canvas.drawRoundRect(r, r.height() / 2f, r.height() / 2f, paint)
        text.color = if (on) colors.onAccent else colors.text
        text.textSize = 11f * d
        canvas.drawText(label, r.centerX(), r.centerY() + 4f * d, text)
    }

    private val body = RectF()
    private val region = RectF()

    /** A small mouse with the pressed part filled: [part] 0 = left button, 1 = wheel, 2 = right button. */
    private fun drawMouseButton(canvas: Canvas, r: RectF, part: Int, held: Boolean) {
        paint.color = if (held) colors.accent else colors.pad
        canvas.drawRoundRect(r, 14f * d, 14f * d, paint)
        val fg = if (held) colors.onAccent else colors.text
        val bw = 15f * d
        val bh = 22f * d
        body.set(r.centerX() - bw / 2f, r.centerY() - bh / 2f, r.centerX() + bw / 2f, r.centerY() + bh / 2f)
        val split = body.top + bh * 0.42f
        paint.color = fg
        canvas.save()
        when (part) {
            0 -> region.set(body.left, body.top, body.centerX(), split)
            2 -> region.set(body.centerX(), body.top, body.right, split)
            else -> region.set(body.centerX() - 1.8f * d, body.top + 2f * d, body.centerX() + 1.8f * d, split - 2f * d)
        }
        if (part == 1) canvas.drawRoundRect(region, 2f * d, 2f * d, paint)
        else {
            canvas.clipRect(region)
            canvas.drawRoundRect(body, bw / 2f, bw / 2f, paint)
        }
        canvas.restore()
        stroke.color = fg
        stroke.strokeWidth = 1.6f * d
        canvas.drawRoundRect(body, bw / 2f, bw / 2f, stroke)
        canvas.drawLine(body.left, split, body.right, split, stroke)
        canvas.drawLine(body.centerX(), body.top, body.centerX(), split, stroke)
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String, held: Boolean) {
        paint.color = if (held) colors.accent else colors.pad
        canvas.drawRoundRect(r, 14f * d, 14f * d, paint)
        text.color = if (held) colors.onAccent else colors.text
        text.textSize = 14f * d
        canvas.drawText(label, r.centerX(), r.centerY() + 5f * d, text)
    }

    // ------------------------------------------------------------------ touch

    private fun zoneAt(x: Float, y: Float): Zone? = when {
        resizeRect.contains(x, y) -> Zone.RESIZE
        closeRect.contains(x, y) -> Zone.CLOSE
        opacityRect.contains(x, y) -> Zone.OPACITY
        lockRect.contains(x, y) -> Zone.LOCK
        keysRect.contains(x, y) -> Zone.KEYS
        backRect.contains(x, y) -> Zone.BACK
        forwardRect.contains(x, y) -> Zone.FORWARD
        hStripRect.contains(x, y) -> Zone.HSTRIP
        header.contains(x, y) -> Zone.HEADER
        ctrlRect.contains(x, y) -> Zone.CTRL
        shiftRect.contains(x, y) -> Zone.SHIFT
        leftRect.contains(x, y) -> Zone.LEFT
        middleRect.contains(x, y) -> Zone.MIDDLE
        rightRect.contains(x, y) -> Zone.RIGHT
        stripRect.contains(x, y) -> Zone.STRIP
        padRect.contains(x, y) -> Zone.PAD
        else -> Zone.PAD // the margins count as pad, so a finger just outside the area still moves the pointer
    }

    private fun padPoints(e: MotionEvent): List<TouchPoint> = padIds.mapNotNull { id ->
        val i = e.findPointerIndex(id)
        if (i >= 0) TouchPoint(id, e.getX(i), e.getY(i)) else null
    }

    private fun emit(commands: List<MouseCommand>) {
        if (commands.isEmpty()) return
        listener.onCommands(commands)
        if (commands.any { it is MouseCommand.Up }) clearModifiers()
    }

    private fun publishModifiers() {
        listener.onModifiers((if (ctrlOn) 0x1000 or 0x2000 else 0) or (if (shiftOn) 0x1 or 0x40 else 0))
        invalidate()
    }

    /** Ctrl and Shift on the pad are used up by the next click. */
    private fun clearModifiers() {
        if (!ctrlOn && !shiftOn) return
        ctrlOn = false; shiftOn = false
        publishModifiers()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        // A pointer that is itself injected and lands on this window is not ours to handle.
        if (e.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE && (e.source and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
            return true
        }
        val time = e.eventTime
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> pointerDown(e, e.actionIndex, time)
            MotionEvent.ACTION_MOVE -> pointerMove(e, time)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> pointerUp(e, e.actionIndex, time)
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun pointerDown(e: MotionEvent, index: Int, time: Long) {
        val id = e.getPointerId(index)
        val zone = zoneAt(e.getX(index), e.getY(index)) ?: return
        zones[id] = zone
        when (zone) {
            Zone.CLOSE -> { closeHeld = true; invalidate() }
            Zone.HEADER -> { headerId = id; dragX = e.rawX; dragY = e.rawY }
            Zone.PAD -> {
                padIds += id
                val pts = padPoints(e)
                emit(if (padIds.size == 1) engine.onDown(time, pts) else engine.onPointerChange(time, pts))
                removeCallbacks(holdTick)
                if (engine.holdPending) postDelayed(holdTick, engine.holdMs)
            }
            Zone.STRIP -> { stripId = id; stripY = e.getY(index) }
            Zone.HSTRIP -> { hStripId = id; hStripX = e.getX(index) }
            Zone.BACK -> { backHeld = true; listener.onButton(MouseButton.BACK, true); invalidate() }
            Zone.FORWARD -> { forwardHeld = true; listener.onButton(MouseButton.FORWARD, true); invalidate() }
            Zone.LEFT -> { leftHeld = true; if (!locked) listener.onButton(MouseButton.LEFT, true); invalidate() }
            Zone.MIDDLE -> { middleHeld = true; listener.onButton(MouseButton.MIDDLE, true); invalidate() }
            Zone.RIGHT -> { rightHeld = true; listener.onButton(MouseButton.RIGHT, true); invalidate() }
            Zone.LOCK -> {
                // Drag lock: the left button stays pressed until this is tapped again, so a drag can be done in steps.
                locked = !locked
                listener.onButton(MouseButton.LEFT, locked)
                invalidate()
            }
            Zone.KEYS -> { keysHeld = true; invalidate() }
            Zone.RESIZE -> { resizeId = id; dragX = e.rawX; dragY = e.rawY }
            Zone.OPACITY -> { opacityHeld = true; invalidate() }
            Zone.CTRL -> { ctrlOn = !ctrlOn; publishModifiers() }
            Zone.SHIFT -> { shiftOn = !shiftOn; publishModifiers() }
        }
    }

    private fun pointerMove(e: MotionEvent, time: Long) {
        if (headerId >= 0 && e.findPointerIndex(headerId) == 0) {
            listener.onMoveWindow(e.rawX - dragX, e.rawY - dragY)
            dragX = e.rawX
            dragY = e.rawY
        }
        if (resizeId >= 0) {
            val i = e.findPointerIndex(resizeId)
            if (i >= 0) {
                listener.onResizeWindow(e.rawX - dragX, e.rawY - dragY)
                dragX = e.rawX
                dragY = e.rawY
            }
        }
        if (stripId >= 0) {
            val i = e.findPointerIndex(stripId)
            if (i >= 0) {
                val dy = e.getY(i) - stripY
                stripY = e.getY(i)
                val k = scrollSpeed() / scrollStepPx
                val v = (if (natural()) dy else -dy) * k
                if (v != 0f) listener.onCommands(listOf(MouseCommand.Scroll(0f, v)))
            }
        }
        if (hStripId >= 0) {
            val i = e.findPointerIndex(hStripId)
            if (i >= 0) {
                val dx = e.getX(i) - hStripX
                hStripX = e.getX(i)
                val k = scrollSpeed() / scrollStepPx
                val hh = (if (natural()) -dx else dx) * k
                if (hh != 0f) listener.onCommands(listOf(MouseCommand.Scroll(hh, 0f)))
            }
        }
        if (padIds.isNotEmpty()) emit(engine.onMove(time, padPoints(e)))
    }

    private fun pointerUp(e: MotionEvent, index: Int, time: Long) {
        val id = e.getPointerId(index)
        val zone = zones.remove(id) ?: return
        when (zone) {
            Zone.CLOSE -> {
                val inside = closeRect.contains(e.getX(index), e.getY(index))
                closeHeld = false
                invalidate()
                if (inside) listener.onClose()
            }
            Zone.HEADER -> headerId = -1
            Zone.PAD -> {
                removeCallbacks(holdTick)
                padIds.remove(id)
                if (padIds.isEmpty()) emit(engine.onUp(time)) else emit(engine.onPointerChange(time, padPoints(e)))
            }
            Zone.STRIP -> stripId = -1
            Zone.HSTRIP -> hStripId = -1
            Zone.BACK -> { backHeld = false; listener.onButton(MouseButton.BACK, false); invalidate() }
            Zone.FORWARD -> { forwardHeld = false; listener.onButton(MouseButton.FORWARD, false); invalidate() }
            Zone.LEFT -> { leftHeld = false; if (!locked) listener.onButton(MouseButton.LEFT, false); clearModifiers(); invalidate() }
            Zone.MIDDLE -> { middleHeld = false; listener.onButton(MouseButton.MIDDLE, false); clearModifiers(); invalidate() }
            Zone.RIGHT -> { rightHeld = false; listener.onButton(MouseButton.RIGHT, false); clearModifiers(); invalidate() }
            Zone.RESIZE -> { resizeId = -1; listener.onResizeEnd() }
            Zone.OPACITY -> { opacityHeld = false; invalidate(); if (opacityRect.contains(e.getX(index), e.getY(index))) listener.onOpacity() }
            Zone.LOCK, Zone.CTRL, Zone.SHIFT -> Unit
            Zone.KEYS -> { keysHeld = false; invalidate(); if (keysRect.contains(e.getX(index), e.getY(index))) listener.onKeyboard() }
        }
    }

    private fun cancelAll() {
        removeCallbacks(holdTick)
        emit(engine.onCancel())
        if (leftHeld || locked) listener.onButton(MouseButton.LEFT, false)
        if (rightHeld) listener.onButton(MouseButton.RIGHT, false)
        if (middleHeld) listener.onButton(MouseButton.MIDDLE, false)
        if (backHeld) listener.onButton(MouseButton.BACK, false)
        if (forwardHeld) listener.onButton(MouseButton.FORWARD, false)
        backHeld = false; forwardHeld = false; hStripId = -1
        locked = false; keysHeld = false; middleHeld = false
        if (ctrlOn || shiftOn) { ctrlOn = false; shiftOn = false; listener.onModifiers(0) }
        leftHeld = false; rightHeld = false; closeHeld = false
        headerId = -1; stripId = -1; resizeId = -1; opacityHeld = false
        zones.clear(); padIds.clear()
        invalidate()
    }

    /** Lets go of anything still held, used when the pad closes in the middle of a touch. */
    fun release() = cancelAll()
}
