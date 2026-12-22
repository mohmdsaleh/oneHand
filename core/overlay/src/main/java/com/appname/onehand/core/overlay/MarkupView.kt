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
        set(value) { field = value; restyle { it.copy(color = value) } }
    /** 1..40, turned into pixels of the picture. */
    var weight = 8f
        set(value) { field = value; restyle { it.copy(size = pixels(value)) } }
    var filled = false
        set(value) { field = value; restyle { it.copy(filled = value) } }
    var dashed = false
        set(value) { field = value; restyle { it.copy(dashed = value) } }
    var smartShapes = true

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

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private val unit: Float get() = max(state.base.width, state.base.height) / 1200f
    private fun pixels(w: Float) = max(1f, w * unit)

    private val scale: Float get() = if (width == 0) 1f else min(width.toFloat() / state.base.width, height.toFloat() / state.base.height) * zoom
    private val originX: Float get() = (width - state.base.width * scale) / 2f + panX
    private val originY: Float get() = (height - state.base.height * scale) / 2f + panY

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
        zoom = 1f; panX = 0f; panY = 0f
        commit(State(next, emptyList()))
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

    private fun newMark(at: Pt) = Mark(tool, listOf(at, at), color, pixels(weight), filled, dashed)

    private fun hit(p: Pt): Int {
        val slop = 16 * resources.displayMetrics.density / scale
        for (i in state.marks.indices.reversed()) {
            val m = state.marks[i]
            val on = if (m.tool == MarkTool.TEXT) textBounds(m).apply { inset(-slop, -slop) }.contains(p.x, p.y) else MarkGeometry.hits(m, p, slop)
            if (on) return i
        }
        return -1
    }

    fun putText(at: Pt, words: String) {
        if (words.isBlank()) return
        commit(state.copy(marks = state.marks + Mark(MarkTool.TEXT, listOf(at), color, pixels(weight), filled, text = words)))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.pointerCount >= 2) {
            val mx = (event.getX(0) + event.getX(1)) / 2f
            val my = (event.getY(0) + event.getY(1)) / 2f
            val span = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
            if (event.actionMasked == MotionEvent.ACTION_MOVE && lastSpan > 0f) {
                zoom = (zoom * span / lastSpan).coerceIn(1f, 8f)
                panX = if (zoom == 1f) 0f else panX + mx - lastMidX
                panY = if (zoom == 1f) 0f else panY + my - lastMidY
                invalidate()
            }
            // A second finger means zooming, not drawing: what the first one had moved goes back.
            erasedFrom?.let { state = it }
            erasedFrom = null
            current = null
            moving = null
            gestureZoomed = true
            lastSpan = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) 0f else span
            lastMidX = mx
            lastMidY = my
            return true
        }
        lastSpan = 0f
        val p = toPicture(event.x, event.y)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureZoomed = false
                down = p
                when (tool) {
                    MarkTool.SELECT -> { selected = hit(p); moving = state.marks.getOrNull(selected); erasedFrom = state; onChange?.invoke() }
                    MarkTool.ERASER -> { erasedFrom = state; erase(p) }
                    MarkTool.TEXT, MarkTool.NUMBER -> Unit
                    else -> current = newMark(p)
                }
            }
            MotionEvent.ACTION_MOVE -> if (!gestureZoomed) {
                val m = moving
                val c = current
                if (tool == MarkTool.SELECT && m != null) {
                    state = state.copy(marks = state.marks.toMutableList().also { it[selected] = m.moved(p.x - down.x, p.y - down.y) })
                } else if (tool == MarkTool.ERASER) {
                    erase(p)
                } else if (c != null) {
                    current = c.copy(points = if (c.tool == MarkTool.PEN || c.tool == MarkTool.MARKER) c.points + p else listOf(c.points.first(), p))
                }
            }
            MotionEvent.ACTION_UP -> finishStroke(p)
            MotionEvent.ACTION_CANCEL -> { current = null; moving = null }
        }
        invalidate()
        return true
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
                commit(state.copy(marks = state.marks + Mark(MarkTool.NUMBER, listOf(p), color, pixels(weight), number = next)))
            }
            MarkTool.CROP -> if (c != null && !tapped) crop(c.points.first(), c.points.last())
            else -> if (c != null && !tapped) {
                var done: Mark = c
                if (c.tool == MarkTool.PEN && smartShapes) {
                    ShapeRecognizer.recognize(c.points, 30 * resources.displayMetrics.density / scale)?.let {
                        done = c.copy(tool = it.tool, points = listOf(it.from, it.to))
                    }
                }
                commit(state.copy(marks = state.marks + done))
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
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
        marks.forEach { draw(canvas, it) }
        marks.getOrNull(chosen)?.let { m ->
            val area = if (m.tool == MarkTool.TEXT) textBounds(m) else RectF(
                m.points.minOf { it.x }, m.points.minOf { it.y }, m.points.maxOf { it.x }, m.points.maxOf { it.y },
            )
            area.inset(-m.size - 6 * unit, -m.size - 6 * unit)
            outline(canvas, area)
        }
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
                    paint.color = (m.color and 0x00FFFFFF) or 0x55000000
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
