package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.appname.onehand.core.model.Mark
import com.appname.onehand.core.model.MarkGeometry
import com.appname.onehand.core.model.MarkTool
import com.appname.onehand.core.model.Pt
import com.appname.onehand.core.model.ShapeRecognizer
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The drawing surface of the editor. The same code draws what is on screen and the exported picture, so both
 * always match. One finger draws, two fingers zoom and move.
 */
internal class MarkupView(context: Context, picture: Bitmap) : View(context) {
    private data class State(val base: Bitmap, val marks: List<Mark>)

    private var state = State(picture, emptyList())
    private val undoStack = ArrayList<State>()
    private val redoStack = ArrayList<State>()

    var tool = MarkTool.PEN
        set(value) { field = value; if (value != MarkTool.SELECT) selected = -1; invalidate(); onChange?.invoke() }
    var color = 0xFFE53935.toInt()
        set(value) { field = value; restyle { it.copy(color = withAlpha(value)) } }
    /** 1..40, turned into pixels of the picture. */
    var weight = 8f
        set(value) { field = value; restyle { it.copy(size = pixels(value)) } }
    var filled = false
        set(value) { field = value; restyle { it.copy(filled = value) } }
    var dashed = false
        set(value) { field = value; restyle { it.copy(dashed = value) } }
    var smartShapes = true
    /** A ruler: lines go in steps of 15 degrees and boxes come out square. */
    var snap = false
    /** 0.2..1, how solid what is drawn is. */
    var opacity = 1f
        set(value) { field = value; restyle { it.copy(color = withAlpha(it.color)) } }
    /** Where the picture was on the screen; the editor opens with it there. */
    var home: RectF? = null

    private fun withAlpha(c: Int): Int = (c and 0x00FFFFFF) or ((opacity * 255).toInt().coerceIn(0, 255) shl 24)

    var onChange: (() -> Unit)? = null
    /** Asks for words; the answer comes back through [putText]. */
    var onAskText: ((String, (String) -> Unit) -> Unit)? = null

    var selected = -1
        private set
    val canUndo get() = undoStack.isNotEmpty()
    val canRedo get() = redoStack.isNotEmpty()

    private var current: Mark? = null
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var gestureZoomed = false
    private var lastSpan = 0f
    private var lastMidX = 0f
    private var lastMidY = 0f
    private var down = Pt(0f, 0f)
    private var moving: Mark? = null
    private var erasedFrom: State? = null
    private var pixelated: Pair<Bitmap, Bitmap>? = null

    /** Which handle of the selected mark is held: 0 and 1 are its ends, 2 turns it. */
    private var handle = -1
    private var fingerX = 0f
    private var fingerY = 0f
    private var straightened = false
    private val holdStill = Runnable {
        val c = current ?: return@Runnable
        if (c.tool != MarkTool.PEN || c.points.size < 4) return@Runnable
        // The finger rested at the end of a stroke: tidy it now and keep adjusting its end.
        val shape = ShapeRecognizer.recognize(c.points, 30 * resources.displayMetrics.density / scale)
        current = if (shape != null) c.copy(tool = shape.tool, points = listOf(shape.from, shape.to))
        else c.copy(tool = MarkTool.LINE, points = listOf(c.points.first(), c.points.last()))
        straightened = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val unit: Float get() = max(state.base.width, state.base.height) / 1200f
    private fun pixels(w: Float) = max(1f, w * unit)

    private val scale: Float get() = if (width == 0) 1f else min(width.toFloat() / state.base.width, height.toFloat() / state.base.height) * zoom
    private val originX: Float get() = (width - state.base.width * scale) / 2f + panX
    private val originY: Float get() = (height - state.base.height * scale) / 2f + panY

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (oldw == 0) reset()
    }

    /** Puts the picture back where it came from, made larger when it is too small to draw on comfortably. */
    fun reset() {
        if (width == 0) return
        val bw = state.base.width.toFloat()
        val bh = state.base.height.toFloat()
        val fit = min(width / bw, height * 0.62f / bh)
        val from = home
        var wanted = from?.let { it.width() / bw } ?: fit
        val comfortable = min(fit, width * 0.75f / bw)
        var centred = from == null
        if (wanted < comfortable) { wanted = comfortable; centred = true }
        val base = min(width / bw, height / bh)
        zoom = wanted / base
        panX = if (centred || from == null) 0f else from.centerX() - width / 2f
        panY = if (centred || from == null) 0f else from.centerY() - height / 2f
        // A long screenshot opens at readable width, showing its beginning; two fingers move down it.
        if (from == null && bh > bw * 2.6f) {
            val readable = width * 0.8f / bw
            zoom = readable / base
            panY = 130 * resources.displayMetrics.density - (height - bh * readable) / 2f
        }
        invalidate()
    }

    private fun toPicture(x: Float, y: Float) = Pt((x - originX) / scale, (y - originY) / scale)

    private fun commit(next: State, from: State = state) {
        undoStack.add(from)
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
        state = next
        invalidate()
        onChange?.invoke()
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.add(state)
        state = previous
        selected = -1
        invalidate()
        onChange?.invoke()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(state)
        state = next
        selected = -1
        invalidate()
        onChange?.invoke()
    }

    private fun restyle(change: (Mark) -> Mark) {
        val m = state.marks.getOrNull(selected) ?: return
        val next = change(m)
        if (next != m) commit(state.copy(marks = state.marks.toMutableList().also { it[selected] = next }))
    }

    fun deleteSelected() {
        if (selected !in state.marks.indices) return
        val gone = selected
        selected = -1
        commit(state.copy(marks = state.marks.filterIndexed { i, _ -> i != gone }))
    }

    fun duplicateSelected() {
        val m = state.marks.getOrNull(selected) ?: return
        val step = 24 * unit
        selected = state.marks.size
        commit(state.copy(marks = state.marks + m.moved(step, step)))
    }

    fun clearAll() {
        if (state.marks.isEmpty()) return
        selected = -1
        commit(state.copy(marks = emptyList()))
    }

    /** The picture with everything on it. */
    fun export(): Bitmap {
        val out = Bitmap.createBitmap(state.base.width, state.base.height, Bitmap.Config.ARGB_8888)
        drawAll(Canvas(out), state.marks, -1)
        return out
    }

    fun rotate() {
        val flat = export()
        val turned = Bitmap.createBitmap(flat, 0, 0, flat.width, flat.height, Matrix().apply { postRotate(90f) }, true)
        replaceBase(turned)
    }

    /** A soft coloured border around the picture, for sharing. */
    fun addFrame() {
        val flat = export()
        val pad = max(flat.width, flat.height) / 18
        val out = Bitmap.createBitmap(flat.width + pad * 2, flat.height + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, out.width.toFloat(), out.height.toFloat(), 0xFF7F7FD5.toInt(), 0xFF86E3CE.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), p)
        val area = RectF(pad.toFloat(), pad.toFloat(), (pad + flat.width).toFloat(), (pad + flat.height).toFloat())
        val round = Path().apply { addRoundRect(area, pad / 2f, pad / 2f, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(round)
        canvas.drawBitmap(flat, null, area, p.apply { shader = null })
        canvas.restore()
        replaceBase(out)
    }

    private fun replaceBase(next: Bitmap) {
        selected = -1
        home = null
        commit(State(next, emptyList()))
        reset()
    }

    private fun crop(a: Pt, b: Pt) {
        val flat = export()
        val l = min(a.x, b.x).toInt().coerceIn(0, flat.width - 1)
        val t = min(a.y, b.y).toInt().coerceIn(0, flat.height - 1)
        val w = (max(a.x, b.x).toInt() - l).coerceAtMost(flat.width - l)
        val h = (max(a.y, b.y).toInt() - t).coerceAtMost(flat.height - t)
        if (w < 16 || h < 16) return
        replaceBase(Bitmap.createBitmap(flat, l, t, w, h))
    }

    private fun newMark(at: Pt) = Mark(tool, listOf(at, at), withAlpha(color), pixels(weight), filled, dashed)

    private fun hit(p: Pt): Int {
        val slop = 16 * resources.displayMetrics.density / scale
        for (i in state.marks.indices.reversed()) {
            val m = state.marks[i]
            val on = if (m.tool == MarkTool.TEXT) {
                val q = MarkGeometry.rotate(p, pivot(m), -m.angle)
                textBounds(m).apply { inset(-slop, -slop) }.contains(q.x, q.y)
            } else MarkGeometry.hits(m, p, slop)
            if (on) return i
        }
        return -1
    }

    fun putText(at: Pt, words: String) {
        if (words.isBlank()) return
        commit(state.copy(marks = state.marks + Mark(MarkTool.TEXT, listOf(at), withAlpha(color), pixels(weight), filled, text = words)))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount >= 2) {
            val mx = (event.getX(0) + event.getX(1)) / 2f
            val my = (event.getY(0) + event.getY(1)) / 2f
            val span = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
            if (event.actionMasked == MotionEvent.ACTION_MOVE && lastSpan > 0f) {
                zoom = (zoom * span / lastSpan).coerceIn(0.2f, 10f)
                panX += mx - lastMidX
                panY += my - lastMidY
                invalidate()
            }
            // A second finger means zooming, not drawing: what the first one had moved goes back.
            erasedFrom?.let { state = it }
            erasedFrom = null
            current = null
            moving = null
            handle = -1
            removeCallbacks(holdStill)
            gestureZoomed = true
            lastSpan = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) 0f else span
            lastMidX = mx
            lastMidY = my
            return true
        }
        lastSpan = 0f
        val p = toPicture(event.x, event.y)
        fingerX = event.x
        fingerY = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureZoomed = false
                straightened = false
                down = p
                when (tool) {
                    MarkTool.SELECT -> {
                        handle = handleAt(event.x, event.y)
                        if (handle < 0) selected = hit(p)
                        moving = state.marks.getOrNull(selected)
                        erasedFrom = state
                        onChange?.invoke()
                    }
                    MarkTool.ERASER -> { erasedFrom = state; erase(p) }
                    MarkTool.TEXT, MarkTool.NUMBER -> Unit
                    else -> current = newMark(p)
                }
            }
            MotionEvent.ACTION_MOVE -> if (!gestureZoomed) {
                val m = moving
                val c = current
                if (tool == MarkTool.SELECT && m != null) {
                    val next = when (handle) {
                        0, 1 -> MarkGeometry.dragEnd(m, handle, if (snap) constrained(m.tool, m.points[1 - handle], p) else p)
                        2 -> {
                            var turn = -MarkGeometry.heading(m.center, p) + 90f
                            val stepped = kotlin.math.round(turn / 15f) * 15f
                            // Level positions catch the finger even without the ruler.
                            if (snap || kotlin.math.abs(turn - stepped) < 3f) turn = stepped
                            m.copy(angle = (turn + 360f) % 360f)
                        }
                        else -> m.moved(p.x - down.x, p.y - down.y)
                    }
                    state = state.copy(marks = state.marks.toMutableList().also { it[selected] = next })
                } else if (tool == MarkTool.ERASER) {
                    erase(p)
                } else if (c != null) {
                    val free = c.tool == MarkTool.PEN || c.tool == MarkTool.MARKER
                    val first = c.points.first()
                    val end = if (!free && (snap || straightened)) constrained(c.tool, first, p, snap) else p
                    current = c.copy(points = if (free) c.points + p else listOf(first, end))
                    if (c.tool == MarkTool.PEN) {
                        val last = c.points.last()
                        if (hypot(p.x - last.x, p.y - last.y) * scale > 3 * resources.displayMetrics.density) {
                            removeCallbacks(holdStill)
                            postDelayed(holdStill, 500)
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> { removeCallbacks(holdStill); finishStroke(p); handle = -1 }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(holdStill); current = null; moving = null; handle = -1 }
        }
        invalidate()
        return true
    }

    private fun constrained(tool: MarkTool, from: Pt, to: Pt, apply: Boolean = true): Pt = if (!apply) to else when (tool) {
        MarkTool.LINE, MarkTool.ARROW, MarkTool.DOUBLE_ARROW, MarkTool.CURVE -> MarkGeometry.snapAngle(from, to)
        MarkTool.RECT, MarkTool.ROUND_RECT, MarkTool.OVAL, MarkTool.TRIANGLE, MarkTool.STAR -> MarkGeometry.square(from, to)
        else -> to
    }

    private fun turnable(m: Mark) = m.tool != MarkTool.BLUR && m.tool != MarkTool.SPOTLIGHT && m.tool != MarkTool.NUMBER

    private fun ended(m: Mark) = m.points.size == 2 && m.tool != MarkTool.PEN && m.tool != MarkTool.MARKER

    private fun areaOf(m: Mark): RectF = if (m.tool == MarkTool.TEXT) textBounds(m) else RectF(
        m.points.minOf { it.x }, m.points.minOf { it.y }, m.points.maxOf { it.x }, m.points.maxOf { it.y },
    )

    private fun pivot(m: Mark): Pt = areaOf(m).let { if (m.tool == MarkTool.TEXT) Pt(it.centerX(), it.centerY()) else m.center }

    /** Picture positions of the handles of a mark: its ends, and the knob that turns it. */
    private fun handles(m: Mark): List<Pt?> {
        val middle = pivot(m)
        fun turned(p: Pt) = MarkGeometry.rotate(p, middle, m.angle)
        val area = areaOf(m)
        val knob = if (turnable(m)) turned(Pt(area.centerX(), area.top - 36 * resources.displayMetrics.density / scale)) else null
        return listOf(
            if (ended(m)) turned(m.points[0]) else null,
            if (ended(m)) turned(m.points[1]) else null,
            knob,
        )
    }

    private fun handleAt(x: Float, y: Float): Int {
        val m = state.marks.getOrNull(selected) ?: return -1
        val reach = 24 * resources.displayMetrics.density
        return handles(m).indexOfFirst { h -> h != null && hypot(originX + h.x * scale - x, originY + h.y * scale - y) <= reach }
    }

    private fun erase(p: Pt) {
        val i = hit(p)
        if (i >= 0) state = state.copy(marks = state.marks.filterIndexed { k, _ -> k != i })
    }

    private fun finishStroke(p: Pt) {
        val before = erasedFrom
        erasedFrom = null
        val c = current
        current = null
        val tapped = hypot(p.x - down.x, p.y - down.y) * scale < 12 * resources.displayMetrics.density
        if (gestureZoomed) { moving = null; return }
        when (tool) {
            MarkTool.SELECT -> {
                val was = moving
                moving = null
                if (before != null && before.marks != state.marks && !tapped) commit(state, before)
                else if (tapped && was?.tool == MarkTool.TEXT) {
                    val index = selected
                    onAskText?.invoke(was.text) { words ->
                        if (words.isNotBlank() && index in state.marks.indices) {
                            commit(state.copy(marks = state.marks.toMutableList().also { it[index] = it[index].copy(text = words) }))
                        }
                    }
                }
            }
            MarkTool.ERASER -> if (before != null && before.marks != state.marks) commit(state, before)
            MarkTool.TEXT -> onAskText?.invoke("") { putText(down, it) }
            MarkTool.NUMBER -> {
                val next = (state.marks.filter { it.tool == MarkTool.NUMBER }.maxOfOrNull { it.number } ?: 0) + 1
                commit(state.copy(marks = state.marks + Mark(MarkTool.NUMBER, listOf(p), withAlpha(color), pixels(weight), number = next)))
            }
            MarkTool.CROP -> if (c != null && !tapped) crop(c.points.first(), c.points.last())
            else -> if (c != null && !tapped) {
                var done: Mark = c
                if (c.tool == MarkTool.PEN && smartShapes && !straightened) {
                    ShapeRecognizer.recognize(c.points, 30 * resources.displayMetrics.density / scale)?.let {
                        done = c.copy(tool = it.tool, points = listOf(it.from, it.to))
                    }
                }
                commit(state.copy(marks = state.marks + done))
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xC4101014.toInt())
        canvas.save()
        canvas.translate(originX, originY)
        canvas.scale(scale, scale)
        val c = current
        drawAll(canvas, if (c != null && c.tool != MarkTool.CROP) state.marks + c else state.marks, selected)
        if (c != null && c.tool == MarkTool.CROP) {
            val area = rectOf(c)
            canvas.save()
            canvas.clipOutRect(area)
            canvas.drawColor(0x99000000.toInt())
            canvas.restore()
            outline(canvas, area)
        }
        canvas.restore()
        drawHandles(canvas)
        drawReadout(canvas)
    }

    private fun drawHandles(canvas: Canvas) {
        if (tool != MarkTool.SELECT) return
        val m = state.marks.getOrNull(selected) ?: return
        val d = resources.displayMetrics.density
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        handles(m).forEachIndexed { i, h ->
            if (h == null) return@forEachIndexed
            val x = originX + h.x * scale
            val y = originY + h.y * scale
            p.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(x, y, 11 * d, p)
            p.color = if (i == 2) 0xFFFF9100.toInt() else 0xFF2979FF.toInt()
            canvas.drawCircle(x, y, 7.5f * d, p)
        }
    }

    /** While dragging: the angle of a line, the size of a box, the turn of a mark. */
    private fun drawReadout(canvas: Canvas) {
        val c = current
        val turned = if (handle == 2) state.marks.getOrNull(selected) else null
        val words = when {
            turned != null -> "${turned.angle.toInt()}°"
            c == null || c.points.size < 2 -> return
            c.tool == MarkTool.LINE || c.tool == MarkTool.ARROW || c.tool == MarkTool.DOUBLE_ARROW || c.tool == MarkTool.CURVE ->
                "${kotlin.math.round(MarkGeometry.heading(c.points.first(), c.points.last())).toInt() % 360}°"
            c.tool == MarkTool.PEN || c.tool == MarkTool.MARKER -> return
            else -> "${kotlin.math.abs(c.points.last().x - c.points.first().x).toInt()} × ${kotlin.math.abs(c.points.last().y - c.points.first().y).toInt()}"
        }
        val d = resources.displayMetrics.density
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = 15 * d
        val w = p.measureText(words) + 20 * d
        val left = (fingerX - w / 2f).coerceIn(0f, max(0f, width - w))
        val top = (fingerY - 72 * d).coerceAtLeast(0f)
        p.color = 0xE6000000.toInt()
        canvas.drawRoundRect(RectF(left, top, left + w, top + 28 * d), 14 * d, 14 * d, p)
        p.color = 0xFFFFFFFF.toInt()
        canvas.drawText(words, left + 10 * d, top + 19 * d, p)
    }

    private fun outline(canvas: Canvas, area: RectF) {
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.color = 0xFF40C4FF.toInt()
        paint.strokeWidth = 3f / scale * resources.displayMetrics.density / 2f
        paint.pathEffect = DashPathEffect(floatArrayOf(14f / scale, 10f / scale), 0f)
        canvas.drawRect(area, paint)
        paint.pathEffect = null
    }

    private fun rectOf(m: Mark): RectF {
        val a = m.points.first()
        val b = m.points.last()
        return RectF(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
    }

    private fun textPaint(m: Mark) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = m.size * 3f + 14f * unit
        typeface = Typeface.DEFAULT_BOLD
        color = m.color
    }

    private fun textBounds(m: Mark): RectF {
        val p = textPaint(m)
        val lines = m.text.split('\n')
        val a = m.points.first()
        val width = lines.maxOf { p.measureText(it) }
        // The point is where the middle of the first line starts.
        val top = a.y - p.textSize * 0.6f
        return RectF(a.x, top, a.x + width, top + p.textSize * 1.25f * lines.size)
    }

    private fun drawAll(canvas: Canvas, marks: List<Mark>, chosen: Int) {
        val base = state.base
        paint.reset()
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        canvas.drawBitmap(base, 0f, 0f, paint)
        // Hidden parts first, so lines drawn over them stay sharp.
        marks.filter { it.tool == MarkTool.BLUR }.forEach { drawBlur(canvas, base, rectOf(it)) }
        val lights = marks.filter { it.tool == MarkTool.SPOTLIGHT }
        if (lights.isNotEmpty()) {
            canvas.save()
            lights.forEach { canvas.clipOutRect(rectOf(it)) }
            canvas.drawColor(0x99000000.toInt())
            canvas.restore()
        }
        marks.forEach { turned(canvas, it) { draw(canvas, it) } }
        marks.getOrNull(chosen)?.let { m ->
            val area = areaOf(m)
            area.inset(-m.size - 6 * unit, -m.size - 6 * unit)
            turned(canvas, m) { outline(canvas, area) }
        }
    }

    private fun turned(canvas: Canvas, m: Mark, block: () -> Unit) {
        if (m.angle == 0f || !turnable(m) || m.points.isEmpty()) { block(); return }
        val middle = pivot(m)
        canvas.save()
        canvas.rotate(m.angle, middle.x, middle.y)
        block()
        canvas.restore()
    }

    private fun drawBlur(canvas: Canvas, base: Bitmap, area: RectF) {
        val cached = pixelated?.takeIf { it.first === base }?.second ?: run {
            val step = max(8, max(base.width, base.height) / 60)
            Bitmap.createScaledBitmap(base, max(1, base.width / step), max(1, base.height / step), true).also { pixelated = base to it }
        }
        val k = cached.width.toFloat() / base.width
        val j = cached.height.toFloat() / base.height
        val from = Rect((area.left * k).toInt(), (area.top * j).toInt(), (area.right * k).toInt() + 1, (area.bottom * j).toInt() + 1)
        canvas.save()
        canvas.clipRect(area)
        paint.isFilterBitmap = false
        canvas.drawBitmap(cached, from, RectF(from.left / k, from.top / j, from.right / k, from.bottom / j), paint)
        paint.isFilterBitmap = true
        canvas.restore()
    }

    private fun draw(canvas: Canvas, m: Mark) {
        if (m.tool == MarkTool.BLUR || m.tool == MarkTool.SPOTLIGHT || m.points.isEmpty()) return
        val a = m.points.first()
        val b = m.points.last()
        paint.reset()
        paint.isAntiAlias = true
        paint.color = m.color
        paint.strokeWidth = m.size
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.style = if (m.filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        if (m.dashed) paint.pathEffect = DashPathEffect(floatArrayOf(m.size * 3, m.size * 2), 0f)
        when (m.tool) {
            MarkTool.PEN, MarkTool.MARKER -> {
                paint.style = Paint.Style.STROKE
                if (m.tool == MarkTool.MARKER) {
                    paint.color = (m.color and 0x00FFFFFF) or ((m.color ushr 24) / 3 shl 24)
                    paint.strokeWidth = m.size * 3.5f
                    paint.strokeCap = Paint.Cap.SQUARE
                }
                val path = Path()
                path.moveTo(a.x, a.y)
                // Smooth the stroke by curving through the middle of each pair of points.
                for (i in 1 until m.points.size) {
                    val p = m.points[i - 1]
                    val q = m.points[i]
                    path.quadTo(p.x, p.y, (p.x + q.x) / 2f, (p.y + q.y) / 2f)
                }
                path.lineTo(b.x, b.y)
                canvas.drawPath(path, paint)
            }
            MarkTool.LINE -> canvas.drawLine(a.x, a.y, b.x, b.y, paint)
            MarkTool.ARROW -> { canvas.drawLine(a.x, a.y, b.x, b.y, paint); head(canvas, a, b, m) }
            MarkTool.DOUBLE_ARROW -> { canvas.drawLine(a.x, a.y, b.x, b.y, paint); head(canvas, a, b, m); head(canvas, b, a, m) }
            MarkTool.CURVE -> {
                val c = MarkGeometry.curveControl(a, b)
                paint.style = Paint.Style.STROKE
                canvas.drawPath(Path().apply { moveTo(a.x, a.y); quadTo(c.x, c.y, b.x, b.y) }, paint)
                head(canvas, c, b, m)
            }
            MarkTool.RECT -> canvas.drawRect(rectOf(m), paint)
            MarkTool.ROUND_RECT -> rectOf(m).let { val r = min(it.width(), it.height()) * 0.2f; canvas.drawRoundRect(it, r, r, paint) }
            MarkTool.OVAL -> canvas.drawOval(rectOf(m), paint)
            MarkTool.TRIANGLE -> rectOf(m).let { r ->
                canvas.drawPath(Path().apply { moveTo(r.centerX(), r.top); lineTo(r.right, r.bottom); lineTo(r.left, r.bottom); close() }, paint)
            }
            MarkTool.STAR -> rectOf(m).let { r ->
                val path = Path()
                for (i in 0 until 10) {
                    val angle = (-Math.PI / 2 + i * Math.PI / 5).toFloat()
                    val k = if (i % 2 == 0) 1f else 0.42f
                    val x = r.centerX() + cos(angle) * r.width() / 2f * k
                    val y = r.centerY() + sin(angle) * r.height() / 2f * k
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
            MarkTool.TEXT -> {
                val p = textPaint(m)
                if (m.filled) {
                    // A label: white or black words on a box of the chosen colour.
                    val box = textBounds(m).apply { inset(-p.textSize * 0.3f, -p.textSize * 0.15f) }
                    canvas.drawRoundRect(box, p.textSize * 0.3f, p.textSize * 0.3f, p)
                    p.color = contrast(m.color)
                } else {
                    p.setShadowLayer(p.textSize * 0.08f, 0f, 0f, contrast(m.color))
                }
                m.text.split('\n').forEachIndexed { i, line -> canvas.drawText(line, a.x, a.y + p.textSize * (0.33f + 1.25f * i), p) }
            }
            MarkTool.NUMBER -> {
                val radius = m.size * 2f + 14f * unit
                paint.style = Paint.Style.FILL
                paint.pathEffect = null
                canvas.drawCircle(a.x, a.y, radius, paint)
                paint.color = contrast(m.color)
                paint.textSize = radius * 1.15f
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = Typeface.DEFAULT_BOLD
                canvas.drawText(m.number.toString(), a.x, a.y + radius * 0.4f, paint)
                paint.textAlign = Paint.Align.LEFT
            }
            else -> Unit
        }
    }

    private fun head(canvas: Canvas, from: Pt, tip: Pt, m: Mark) {
        val length = min(m.size * 4f + 10f * unit, hypot(tip.x - from.x, tip.y - from.y) * 0.6f)
        val (l, r) = MarkGeometry.arrowHead(from, tip, length)
        val dashes = paint.pathEffect
        val style = paint.style
        paint.pathEffect = null
        paint.style = Paint.Style.FILL_AND_STROKE
        canvas.drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(r.x, r.y); close() }, paint)
        paint.pathEffect = dashes
        paint.style = style
    }

    private fun contrast(c: Int): Int {
        val light = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
        return if (light > 150) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
}
