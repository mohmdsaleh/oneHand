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
import com.appname.onehand.core.model.TextSnap
import com.appname.onehand.core.model.Placement
import com.appname.onehand.core.model.Inpaint
import com.appname.onehand.core.model.FrameStyle
import com.appname.onehand.core.model.ColorSample
import com.appname.onehand.core.model.SelBox
import com.appname.onehand.core.model.PictureJoin
import com.appname.onehand.core.model.MarkLayers
import com.appname.onehand.core.model.MarkFonts
import com.appname.onehand.core.model.MarkAlign
import com.appname.onehand.core.model.Lens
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
        set(value) { field = value; if (value != MarkTool.SELECT) selection = emptySet(); picking = false; invalidate(); onChange?.invoke() }
    var font = 0
        set(value) { field = value; restyle { it.copy(font = value) } }
    var outline = false
        set(value) { field = value; restyle { it.copy(outline = value) } }
    var shadow = false
        set(value) { field = value; restyle { it.copy(shadow = value) } }
    /** What the stamp tool places: a symbol, or "img:" and the name of a saved picture. */
    var stamp = "✓"
    var stampLoader: (String) -> Bitmap? = { null }
    /** Tapping adds to the selection instead of replacing it. */
    var multi = false
        set(value) { field = value; if (!value && selection.size > 1) selection = emptySet(); invalidate(); onChange?.invoke() }
    /** The next touch takes a colour from the picture. */
    var picking = false
        set(value) { field = value; picked = null; invalidate(); onChange?.invoke() }
    private var picked: Int? = null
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
    /** The words on the picture, line by line, once they have been read; used by the text highlighter and replacer. */
    private var readFrom: Bitmap? = null
    private var readLines: List<List<SelBox>> = emptyList()
    var textWords: List<List<String>> = emptyList()
        private set
    /** Null when the current picture has not been read (cropping or turning it makes a new one). */
    val textLines: List<List<SelBox>>? get() = readLines.takeIf { readFrom === base }

    /** The words are wanted and this picture has not been read. */
    var onNeedText: (() -> Unit)? = null

    fun setText(from: Bitmap, lines: List<List<SelBox>>, words: List<List<String>>) {
        readFrom = from
        readLines = lines
        textWords = words
    }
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

    var selection: Set<Int> = emptySet()
        private set
    /** The one selected mark, or -1 when none or several are. */
    val selected: Int get() = selection.singleOrNull() ?: -1
    private val chosen: List<Mark> get() = selection.mapNotNull { state.marks.getOrNull(it) }
    val anyLocked: Boolean get() = chosen.any { it.locked }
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
    /** A finger is moving the selected marks, or drawing the box that selects. */
    private var moving = false
    private var band: RectF? = null
    /** Whether the mark touched was already selected before this touch. */
    private var wasSelected = -1
    private var touching = false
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
        current = if (shape != null) c.copy(tool = shape.tool, points = listOf(shape.from, shape.to), angle = shape.angle)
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
        selection = emptySet()
        invalidate()
        onChange?.invoke()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(state)
        state = next
        selection = emptySet()
        invalidate()
        onChange?.invoke()
    }

    /** Changes the selected marks that are not locked, as one step. */
    private fun edit(change: (Mark) -> Mark) {
        val marks = state.marks.mapIndexed { i, m -> if (i in selection && !m.locked) change(m) else m }
        if (marks != state.marks) commit(state.copy(marks = marks))
    }

    private fun restyle(change: (Mark) -> Mark) = edit(change)

    fun deleteSelected() {
        val gone = selection.filter { state.marks.getOrNull(it)?.locked == false }.toSet()
        if (gone.isEmpty()) return
        selection = emptySet()
        commit(state.copy(marks = state.marks.filterIndexed { i, _ -> i !in gone }))
    }

    fun duplicateSelected() {
        val copies = chosen.map { it.moved(24 * unit, 24 * unit).copy(locked = false) }
        if (copies.isEmpty()) return
        selection = copies.indices.map { state.marks.size + it }.toSet()
        commit(state.copy(marks = state.marks + copies))
    }

    /** Above everything else, or below it. */
    fun reorder(front: Boolean) {
        if (selection.isEmpty()) return
        val marks = MarkLayers.reorder(state.marks, selection, front)
        val from = if (front) marks.size - selection.size else 0
        selection = selection.indices().map { from + it }.toSet()
        commit(state.copy(marks = marks))
    }

    fun toggleLock() {
        val lock = !anyLocked
        val marks = state.marks.mapIndexed { i, m -> if (i in selection) m.copy(locked = lock) else m }
        commit(state.copy(marks = marks))
    }

    fun align(how: MarkAlign) {
        val order = selection.sorted().filter { state.marks.getOrNull(it)?.locked == false }
        val boxes = order.map { i -> areaOf(state.marks[i]).let { SelBox(it.left, it.top, it.right, it.bottom) } }
        val moves = order.zip(MarkLayers.align(boxes, how)).toMap()
        val marks = state.marks.mapIndexed { i, m -> moves[i]?.let { m.moved(it.x, it.y) } ?: m }
        if (marks != state.marks) commit(state.copy(marks = marks))
    }

    fun clearAll() {
        val kept = state.marks.filter { it.locked }
        if (kept.size == state.marks.size) return
        selection = emptySet()
        commit(state.copy(marks = kept))
    }

    /** The plain picture and what is drawn on it, for saving a drawing that stays editable. */
    val base: Bitmap get() = state.base
    val marks: List<Mark> get() = state.marks

    fun load(saved: List<Mark>) {
        selection = emptySet()
        state = state.copy(marks = saved)
        undoStack.clear()
        redoStack.clear()
        invalidate()
        onChange?.invoke()
    }

    /** Covers each of [areas] with a solid box, as one step. */
    fun cover(areas: List<android.graphics.Rect>) {
        if (areas.isEmpty()) return
        val boxes = areas.map {
            val pad = it.height() * 0.15f
            Mark(MarkTool.RECT, listOf(Pt(it.left - pad, it.top - pad), Pt(it.right + pad, it.bottom + pad)), 0xFF111111.toInt(), 1f, filled = true)
        }
        commit(state.copy(marks = state.marks + boxes))
    }

    /** Puts [other] beside or under the picture. */
    fun join(other: Bitmap, beside: Boolean) {
        val flat = export()
        val plan = PictureJoin.layout(flat.width, flat.height, other.width, other.height, beside)
        val out = Bitmap.createBitmap(plan.width, plan.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFFFFFFFF.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(flat, null, RectF(plan.first.l, plan.first.t, plan.first.r, plan.first.b), p)
        canvas.drawBitmap(other, null, RectF(plan.second.l, plan.second.t, plan.second.r, plan.second.b), p)
        replaceBase(out)
    }

    /** The selected marks alone on a see-through picture, to keep as a stamp (a signature, for example). */
    fun selectionPicture(): Bitmap? {
        val parts = chosen
        if (parts.isEmpty()) return null
        val area = RectF()
        parts.forEachIndexed { i, m ->
            val own = areaOf(m).apply { inset(-m.size * 2.5f, -m.size * 2.5f) }
            if (i == 0) area.set(own) else area.union(own)
        }
        if (area.width() < 2 || area.height() < 2) return null
        val shrink = min(1f, 1200f / max(area.width(), area.height()))
        val out = Bitmap.createBitmap(max(1, (area.width() * shrink).toInt()), max(1, (area.height() * shrink).toInt()), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.scale(shrink, shrink)
        canvas.translate(-area.left, -area.top)
        parts.forEach { turned(canvas, it) { draw(canvas, it) } }
        return out
    }

    private fun Set<Int>.indices() = 0 until size

    /** Picks one mark, from the list of layers. */
    fun selectOnly(index: Int) {
        if (tool != MarkTool.SELECT) tool = MarkTool.SELECT
        selection = if (index in state.marks.indices && !state.marks[index].hidden) setOf(index) else emptySet()
        invalidate()
        onChange?.invoke()
    }

    fun toggleHidden(index: Int) {
        val mark = state.marks.getOrNull(index) ?: return
        selection = selection - index
        commit(state.copy(marks = state.marks.toMutableList().also { it[index] = mark.copy(hidden = !mark.hidden) }))
    }

    fun toggleLockAt(index: Int) {
        val mark = state.marks.getOrNull(index) ?: return
        commit(state.copy(marks = state.marks.toMutableList().also { it[index] = mark.copy(locked = !mark.locked) }))
    }

    /** One place up (+1) or down (-1). */
    fun stepLayer(index: Int, by: Int) {
        val next = Placement.step(state.marks, index, by)
        if (next === state.marks) return
        selection = emptySet()
        commit(state.copy(marks = next))
    }

    fun removeAt(index: Int) {
        if (state.marks.getOrNull(index)?.locked != false) return
        selection = emptySet()
        commit(state.copy(marks = state.marks.filterIndexed { i, _ -> i != index }))
    }

    /** What hides something must be there from the first picture of an animation, or it would show what is hidden. */
    private fun hides(m: Mark) = m.tool == MarkTool.BLUR || m.tool == MarkTool.HEAL || m.tool == MarkTool.REPLACE ||
        (m.filled && (m.tool == MarkTool.RECT || m.tool == MarkTool.ROUND_RECT || m.tool == MarkTool.OVAL) && m.color ushr 24 == 0xFF)

    /** The drawing built up mark by mark, at most [count] pictures, the longer side at most [side]. */
    fun steps(count: Int = 30, side: Int = 640): List<Bitmap> {
        val visible = state.marks.filter { !it.hidden }
        val (covers, rest) = visible.partition { hides(it) }
        val per = max(1, (rest.size + count - 2) / (count - 1).coerceAtLeast(1))
        val stops = ((0..rest.size step per).toList() + rest.size).distinct()
        val k = min(1f, side.toFloat() / max(state.base.width, state.base.height))
        val w = max(1, (state.base.width * k).toInt())
        val h = max(1, (state.base.height * k).toInt())
        return stops.map { n ->
            val shown = rest.take(n).toHashSet()
            val marks = visible.filter { it in covers || it in shown }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(0xFFFFFFFF.toInt())
            canvas.scale(k, k)
            drawContent(canvas, marks)
            out
        }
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

    /** A background around the picture, with rounded corners, a shadow or a phone body, for sharing. */
    fun addFrame(style: FrameStyle) {
        val flat = export()
        val long = max(flat.width, flat.height)
        val pad = long * listOf(3, 6, 11)[style.padding.coerceIn(0, 2)] / 100
        val bezel = if (style.phone) max(8, min(flat.width, flat.height) / 28) else 0
        val out = Bitmap.createBitmap(flat.width + (pad + bezel) * 2, flat.height + (pad + bezel) * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val (from, to) = FrameStyle.backgrounds.getOrElse(style.background) { FrameStyle.backgrounds[0] }
        if (from != 0) {
            p.shader = LinearGradient(0f, 0f, out.width.toFloat(), out.height.toFloat(), from, to, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), p)
            p.shader = null
        }
        val body = RectF(pad.toFloat(), pad.toFloat(), (out.width - pad).toFloat(), (out.height - pad).toFloat())
        val screen = RectF(body).apply { inset(bezel.toFloat(), bezel.toFloat()) }
        val inner = when {
            style.phone -> bezel * 2.2f
            style.round -> max(pad / 2f, long / 60f)
            else -> 0f
        }
        val outer = if (style.phone) inner + bezel else inner
        if (style.shadow || style.phone) {
            p.color = if (style.phone) 0xFF15161A.toInt() else 0xFF000000.toInt()
            if (style.shadow) p.setShadowLayer(pad * 0.55f + long / 200f, 0f, pad * 0.18f, 0x73000000)
            canvas.drawRoundRect(body, outer, outer, p)
            p.clearShadowLayer()
        }
        p.color = 0xFF000000.toInt()
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(screen, inner, inner, Path.Direction.CW) })
        canvas.drawBitmap(flat, null, screen, p)
        canvas.restore()
        if (style.phone) {
            p.color = 0xFF15161A.toInt()
            canvas.drawCircle(screen.centerX(), screen.top + bezel * 0.9f, bezel * 0.38f, p)
        }
        replaceBase(out)
    }

    private fun replaceBase(next: Bitmap) {
        selection = emptySet()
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
            if (m.hidden) continue
            val boxed = m.tool == MarkTool.TEXT || m.tool == MarkTool.STAMP || m.tool == MarkTool.CALLOUT || m.tool == MarkTool.BUBBLE
            val on = if (boxed) {
                val q = MarkGeometry.rotate(p, pivot(m), -m.angle)
                areaOf(m).apply { inset(-slop, -slop) }.contains(q.x, q.y) ||
                    ((m.tool == MarkTool.CALLOUT || m.tool == MarkTool.BUBBLE) && MarkGeometry.hits(m.copy(tool = MarkTool.LINE), p, slop))
            } else MarkGeometry.hits(m, p, slop)
            if (on) return i
        }
        return -1
    }

    private fun wordsMark(tool: MarkTool, points: List<Pt>, words: String) =
        Mark(tool, points, withAlpha(color), pixels(weight), filled, text = words, font = font, outline = outline, shadow = shadow)

    fun putText(at: Pt, words: String) {
        if (words.isBlank()) return
        commit(state.copy(marks = state.marks + wordsMark(MarkTool.TEXT, listOf(at), words)))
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
            moving = false
            band = null
            touching = false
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
        if (picking) {
            touching = true
            val x = p.x.toInt().coerceIn(0, state.base.width - 1)
            val y = p.y.toInt().coerceIn(0, state.base.height - 1)
            picked = state.base.getPixel(x, y) or (0xFF shl 24)
            down = p
            current = null
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                val got = picked
                picking = false
                touching = false
                if (got != null && !gestureZoomed) color = got
                onChange?.invoke()
            }
            if (event.actionMasked == MotionEvent.ACTION_DOWN) gestureZoomed = false
            invalidate()
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                gestureZoomed = false
                straightened = false
                touching = true
                down = p
                when (tool) {
                    MarkTool.SELECT -> {
                        handle = handleAt(event.x, event.y)
                        if (handle < 0) {
                            val i = hit(p)
                            wasSelected = if (i in selection) i else -1
                            if (i < 0) {
                                if (!multi) selection = emptySet()
                                band = RectF(p.x, p.y, p.x, p.y)
                            } else {
                                selection = when {
                                    multi -> selection + i
                                    i in selection -> selection
                                    else -> setOf(i)
                                }
                                moving = true
                            }
                        }
                        erasedFrom = state
                        onChange?.invoke()
                    }
                    MarkTool.ERASER -> { erasedFrom = state; erase(p) }
                    MarkTool.TEXT, MarkTool.NUMBER, MarkTool.STAMP -> Unit
                    MarkTool.TEXT_MARK -> current = newMark(p).copy(points = listOf(p))
                    else -> current = newMark(p)
                }
            }
            MotionEvent.ACTION_MOVE -> if (!gestureZoomed) {
                val start = erasedFrom
                val area = band
                val c = current
                val m = state.marks.getOrNull(selected)
                if (tool == MarkTool.SELECT && area != null) {
                    area.set(min(down.x, p.x), min(down.y, p.y), max(down.x, p.x), max(down.y, p.y))
                } else if (tool == MarkTool.SELECT && handle >= 0 && m != null && start != null) {
                    val from = start.marks[selected]
                    val next = when (handle) {
                        0, 1 -> MarkGeometry.dragEnd(from, handle, if (snap) constrained(from.tool, from.points[1 - handle], p) else p)
                        else -> {
                            var turn = -MarkGeometry.heading(pivot(from), p) + 90f
                            val stepped = kotlin.math.round(turn / 15f) * 15f
                            // Level positions catch the finger even without the ruler.
                            if (snap || kotlin.math.abs(turn - stepped) < 3f) turn = stepped
                            from.copy(angle = (turn + 360f) % 360f)
                        }
                    }
                    state = state.copy(marks = state.marks.toMutableList().also { it[selected] = next })
                } else if (tool == MarkTool.SELECT && moving && start != null) {
                    // A few pixels of wobble while tapping must not move anything.
                    if (hypot(p.x - down.x, p.y - down.y) * scale >= 8 * resources.displayMetrics.density) {
                        state = state.copy(marks = start.marks.mapIndexed { i, it ->
                            if (i in selection && !it.locked) it.moved(p.x - down.x, p.y - down.y) else it
                        })
                    }
                } else if (tool == MarkTool.ERASER) {
                    erase(p)
                } else if (c != null) {
                    val free = c.tool == MarkTool.PEN || c.tool == MarkTool.MARKER || c.tool == MarkTool.TEXT_MARK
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
            MotionEvent.ACTION_UP -> { removeCallbacks(holdStill); touching = false; finishStroke(p); handle = -1 }
            MotionEvent.ACTION_CANCEL -> { removeCallbacks(holdStill); touching = false; current = null; moving = false; band = null; handle = -1 }
        }
        invalidate()
        return true
    }

    private fun constrained(tool: MarkTool, from: Pt, to: Pt, apply: Boolean = true): Pt = if (!apply) to else when (tool) {
        MarkTool.LINE, MarkTool.ARROW, MarkTool.DOUBLE_ARROW, MarkTool.CURVE, MarkTool.MEASURE -> MarkGeometry.snapAngle(from, to)
        MarkTool.RECT, MarkTool.ROUND_RECT, MarkTool.OVAL, MarkTool.TRIANGLE, MarkTool.STAR -> MarkGeometry.square(from, to)
        else -> to
    }

    private fun turnable(m: Mark) = when (m.tool) {
        MarkTool.BLUR, MarkTool.SPOTLIGHT, MarkTool.NUMBER, MarkTool.MAGNIFY, MarkTool.CALLOUT, MarkTool.BUBBLE,
        MarkTool.HIGHLIGHT, MarkTool.HEAL, MarkTool.REPLACE, MarkTool.MEASURE -> false
        else -> true
    }

    private fun ended(m: Mark) = m.points.size == 2 && m.tool != MarkTool.PEN && m.tool != MarkTool.MARKER && m.tool != MarkTool.TEXT_MARK

    private fun areaOf(m: Mark): RectF {
        val a = m.points.first()
        val b = m.points.last()
        return when (m.tool) {
            MarkTool.TEXT -> textBounds(m)
            MarkTool.CALLOUT, MarkTool.BUBBLE -> labelBox(m)
            MarkTool.STAMP -> stampBox(m)
            MarkTool.NUMBER -> (m.size * 2f + 14f * unit).let { RectF(a.x - it, a.y - it, a.x + it, a.y + it) }
            MarkTool.MAGNIFY -> Lens.of(m, unit).let { lens ->
                RectF(b.x - lens.shown, b.y - lens.shown, b.x + lens.shown, b.y + lens.shown).apply {
                    union(RectF(a.x - lens.source, a.y - lens.source, a.x + lens.source, a.y + lens.source))
                }
            }
            else -> RectF(m.points.minOf { it.x }, m.points.minOf { it.y }, m.points.maxOf { it.x }, m.points.maxOf { it.y })
        }
    }

    private fun pivot(m: Mark): Pt = if (m.tool == MarkTool.TEXT || m.tool == MarkTool.STAMP) {
        areaOf(m).let { Pt(it.centerX(), it.centerY()) }
    } else m.center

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
        if (m.locked) return -1
        val reach = 24 * resources.displayMetrics.density
        return handles(m).indexOfFirst { h -> h != null && hypot(originX + h.x * scale - x, originY + h.y * scale - y) <= reach }
    }

    private fun erase(p: Pt) {
        val i = hit(p)
        if (i >= 0 && !state.marks[i].locked) state = state.copy(marks = state.marks.filterIndexed { k, _ -> k != i })
    }

    private fun finishStroke(p: Pt) {
        val before = erasedFrom
        erasedFrom = null
        val c = current
        current = null
        val tapped = hypot(p.x - down.x, p.y - down.y) * scale < 12 * resources.displayMetrics.density
        if (gestureZoomed) { moving = false; band = null; return }
        when (tool) {
            MarkTool.SELECT -> {
                val area = band
                band = null
                moving = false
                if (area != null) {
                    if (!tapped) {
                        val inside = state.marks.indices.filter { !state.marks[it].hidden && RectF.intersects(area, areaOf(state.marks[it])) }.toSet()
                        selection = if (multi) selection + inside else inside
                    }
                } else if (before != null && before.marks != state.marks) {
                    commit(state, before)
                } else if (tapped && wasSelected >= 0) {
                    val index = wasSelected
                    val was = state.marks.getOrNull(index)
                    if (multi) {
                        selection = selection - index
                    } else if (was != null && !was.locked && (was.tool == MarkTool.TEXT || was.tool == MarkTool.CALLOUT || was.tool == MarkTool.BUBBLE || was.tool == MarkTool.REPLACE)) {
                        // A second tap on words changes them.
                        onAskText?.invoke(was.text) { words ->
                            if (words.isNotBlank() && index in state.marks.indices) {
                                commit(state.copy(marks = state.marks.toMutableList().also { it[index] = it[index].copy(text = words) }))
                            }
                        }
                    }
                }
                onChange?.invoke()
            }
            MarkTool.ERASER -> if (before != null && before.marks != state.marks) commit(state, before)
            MarkTool.TEXT -> onAskText?.invoke("") { putText(down, it) }
            MarkTool.NUMBER -> {
                val next = (state.marks.filter { it.tool == MarkTool.NUMBER }.maxOfOrNull { it.number } ?: 0) + 1
                commit(state.copy(marks = state.marks + Mark(MarkTool.NUMBER, listOf(p), withAlpha(color), pixels(weight), number = next)))
            }
            MarkTool.CROP -> if (c != null && !tapped) crop(c.points.first(), c.points.last())
            MarkTool.TEXT_MARK -> if (c != null) highlight(c)
            MarkTool.REPLACE -> replaceWords(down, p, tapped)
            MarkTool.STAMP -> commit(
                state.copy(marks = state.marks + Mark(MarkTool.STAMP, listOf(p), withAlpha(color), pixels(weight), text = stamp)),
            )
            MarkTool.CALLOUT, MarkTool.BUBBLE -> {
                // The drag goes from what is being explained to where the words belong.
                val at = if (tapped) Pt(down.x + 180 * unit, down.y - 180 * unit) else p
                val points = listOf(down, at)
                val kind = tool
                onAskText?.invoke("") { words ->
                    if (words.isNotBlank()) commit(state.copy(marks = state.marks + wordsMark(kind, points, words)))
                }
            }
            MarkTool.MAGNIFY -> if (c != null) {
                val lens = Lens.of(c, unit)
                val up = down.y - lens.shown - lens.source * 1.6f
                val wanted = if (!tapped) p else Pt(down.x, if (up - lens.shown >= 0) up else down.y + lens.shown + lens.source * 1.6f)
                val inside = Pt(
                    wanted.x.coerceIn(min(lens.shown, state.base.width / 2f), max(state.base.width - lens.shown, state.base.width / 2f)),
                    wanted.y.coerceIn(min(lens.shown, state.base.height / 2f), max(state.base.height - lens.shown, state.base.height / 2f)),
                )
                commit(state.copy(marks = state.marks + c.copy(points = listOf(down, inside))))
            }
            else -> if (c != null && !tapped) {
                var done: Mark = c
                if (c.tool == MarkTool.PEN && smartShapes && !straightened) {
                    if (addHead(c)) return
                    ShapeRecognizer.recognize(c.points, 30 * resources.displayMetrics.density / scale)?.let {
                        done = c.copy(tool = it.tool, points = listOf(it.from, it.to), angle = it.angle)
                    }
                }
                commit(state.copy(marks = state.marks + done))
            }
        }
    }

    /** Barbs drawn at an end of the line just drawn turn it into an arrow. */
    private fun addHead(stroke: Mark): Boolean {
        val last = state.marks.lastOrNull() ?: return false
        if (last.locked || (last.tool != MarkTool.LINE && last.tool != MarkTool.ARROW)) return false
        val (a, b) = last.points[0] to last.points[1]
        val end = ShapeRecognizer.headAt(stroke.points, a, b) ?: return false
        val next = when {
            last.tool == MarkTool.LINE -> last.copy(tool = MarkTool.ARROW, points = if (end == 1) listOf(a, b) else listOf(b, a))
            end == 0 -> last.copy(tool = MarkTool.DOUBLE_ARROW)
            else -> return false
        }
        commit(state.copy(marks = state.marks.dropLast(1) + next))
        return true
    }

    /** The swipe becomes boxes over the words it ran along; with no words there it stays a marker stroke. */
    private fun highlight(stroke: Mark) {
        if (textLines == null) onNeedText?.invoke()
        val boxes = TextSnap.boxes(textLines.orEmpty(), stroke.points)
        val added = if (boxes.isEmpty()) listOf(stroke.copy(tool = MarkTool.MARKER)) else boxes.map {
            val pad = (it.b - it.t) * 0.08f
            stroke.copy(tool = MarkTool.HIGHLIGHT, points = listOf(Pt(it.l - pad, it.t - pad), Pt(it.r + pad, it.b + pad)), filled = false, dashed = false)
        }
        commit(state.copy(marks = state.marks + added))
    }

    /** Asks for new words to put over the old ones, in their colours. */
    private fun replaceWords(from: Pt, to: Pt, tapped: Boolean) {
        if (textLines == null) onNeedText?.invoke()
        val area = RectF(min(from.x, to.x), min(from.y, to.y), max(from.x, to.x), max(from.y, to.y))
        val found = ArrayList<Pair<SelBox, String>>()
        textLines.orEmpty().forEachIndexed { i, line ->
            line.forEachIndexed { k, box ->
                val inside = if (tapped) from.x >= box.l && from.x <= box.r && from.y >= box.t && from.y <= box.b
                else area.contains((box.l + box.r) / 2f, (box.t + box.b) / 2f)
                if (inside) found.add(box to textWords.getOrNull(i)?.getOrNull(k).orEmpty())
            }
        }
        if (found.isNotEmpty()) {
            area.set(found.minOf { it.first.l }, found.minOf { it.first.t }, found.maxOf { it.first.r }, found.maxOf { it.first.b })
            area.inset(-area.height() * 0.08f, -area.height() * 0.12f)
        } else if (tapped || area.width() < 8 || area.height() < 8) return
        val rim = max(2, (area.height() * 0.12f).toInt())
        val outer = pixelsOf(RectF(area).apply { inset(-rim.toFloat(), -rim.toFloat()) }) ?: return
        val inner = pixelsOf(area) ?: return
        val (all, w, h) = outer
        val edge = IntArray(all.size)
        var n = 0
        for (i in all.indices) {
            val x = i % w
            val y = i / w
            if (x < rim || y < rim || x >= w - rim || y >= h - rim) edge[n++] = all[i]
        }
        val back = ColorSample.usual(edge.copyOf(n))
        val ink = ColorSample.ink(inner.first, back)
        val points = listOf(Pt(area.left, area.top), Pt(area.right, area.bottom))
        onAskText?.invoke(found.joinToString(" ") { it.second }) { words ->
            commit(state.copy(marks = state.marks + Mark(MarkTool.REPLACE, points, ink, pixels(weight), text = words, font = font, back = back)))
        }
    }

    /** The pixels of the plain picture inside [area], with the size of what was read. */
    private fun pixelsOf(area: RectF): Triple<IntArray, Int, Int>? {
        val base = state.base
        val l = area.left.toInt().coerceIn(0, base.width - 1)
        val t = area.top.toInt().coerceIn(0, base.height - 1)
        val w = (area.right.toInt() - l).coerceIn(1, base.width - l)
        val h = (area.bottom.toInt() - t).coerceIn(1, base.height - t)
        val out = IntArray(w * h)
        return runCatching { base.getPixels(out, 0, w, l, t, w, h); Triple(out, w, h) }.getOrNull()
    }

    private val healed = HashMap<String, Pair<Bitmap, Bitmap>>()

    private fun drawHeal(canvas: Canvas, area: RectF) {
        val base = state.base
        val key = "${area.left},${area.top},${area.right},${area.bottom}"
        val patch = healed[key]?.takeIf { it.first === base }?.second ?: run {
            val l = area.left.toInt().coerceIn(0, base.width - 1)
            val t = area.top.toInt().coerceIn(0, base.height - 1)
            val w = (area.right.toInt() - l + 1).coerceIn(1, base.width - l)
            val h = (area.bottom.toInt() - t + 1).coerceIn(1, base.height - t)
            val pixels = IntArray(w * h)
            if (runCatching { base.getPixels(pixels, 0, w, l, t, w, h) }.isFailure) return
            val made = Bitmap.createBitmap(Inpaint.fill(pixels, w, h), w, h, Bitmap.Config.ARGB_8888)
            if (healed.size > 40) healed.clear()
            made.also { healed[key] = base to it }
        }
        canvas.drawBitmap(patch, area.left.toInt().coerceIn(0, base.width - 1).toFloat(), area.top.toInt().coerceIn(0, base.height - 1).toFloat(), null)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xC4101014.toInt())
        canvas.save()
        canvas.translate(originX, originY)
        canvas.scale(scale, scale)
        val c = current
        drawAll(canvas, withCurrent(), selected)
        for (i in selection) if (selection.size > 1) state.marks.getOrNull(i)?.let { ring(canvas, it) }
        band?.let { outline(canvas, it) }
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
        drawLoupe(canvas)
    }

    /** What is stored plus what the finger is making. */
    private fun withCurrent(): List<Mark> {
        val c = current
        return if (c != null && c.tool != MarkTool.CROP) state.marks + c else state.marks
    }

    private fun ring(canvas: Canvas, m: Mark) {
        val area = areaOf(m)
        area.inset(-m.size - 6 * unit, -m.size - 6 * unit)
        turned(canvas, m) { outline(canvas, area) }
    }

    /** An enlarged view of the exact spot, shown beside the finger while placing shapes, arrows and crops. */
    private fun drawLoupe(canvas: Canvas) {
        if (!touching) return
        val c = current
        val focus = when {
            picking -> down
            c != null && c.tool != MarkTool.PEN && c.tool != MarkTool.MARKER && c.tool != MarkTool.MAGNIFY && c.tool != MarkTool.TEXT_MARK -> c.points.last()
            tool == MarkTool.SELECT && (handle == 0 || handle == 1) ->
                state.marks.getOrNull(selected)?.let { handles(it)[handle] }
            else -> null
        } ?: return
        val d = resources.displayMetrics.density
        val radius = 58 * d
        // While picking a colour the finger is what counts, and [down] follows it.
        val cx = fingerX.coerceIn(radius, max(radius, width - radius))
        val cy = if (fingerY - 190 * d > 0) fingerY - 130 * d else fingerY + 130 * d
        val zoomed = max(scale * 2.5f, 1.5f)
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) })
        canvas.drawColor(0xFF000000.toInt())
        canvas.translate(cx - focus.x * zoomed, cy - focus.y * zoomed)
        canvas.scale(zoomed, zoomed)
        drawAll(canvas, withCurrent(), -1)
        canvas.restore()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        for ((shade, width) in listOf(0xFF000000.toInt() to 3 * d, 0xFFFFFFFF.toInt() to d)) {
            p.color = shade
            p.strokeWidth = width
            canvas.drawLine(cx - radius * 0.4f, cy, cx + radius * 0.4f, cy, p)
            canvas.drawLine(cx, cy - radius * 0.4f, cx, cy + radius * 0.4f, p)
        }
        p.strokeWidth = if (picking) 12 * d else 3 * d
        p.color = if (picking) picked ?: 0xFFFFFFFF.toInt() else 0xFFFFFFFF.toInt()
        canvas.drawCircle(cx, cy, radius, p)
    }

    private fun drawHandles(canvas: Canvas) {
        if (tool != MarkTool.SELECT) return
        val m = state.marks.getOrNull(selected) ?: return
        if (m.locked) return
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
        if (c != null && (c.tool == MarkTool.CALLOUT || c.tool == MarkTool.BUBBLE || c.tool == MarkTool.MAGNIFY)) return
        val words = when {
            turned != null -> "${turned.angle.toInt()}°"
            c == null || c.points.size < 2 -> return
            c.tool == MarkTool.LINE || c.tool == MarkTool.ARROW || c.tool == MarkTool.DOUBLE_ARROW || c.tool == MarkTool.CURVE ->
                "${kotlin.math.round(MarkGeometry.heading(c.points.first(), c.points.last())).toInt() % 360}°"
            c.tool == MarkTool.PEN || c.tool == MarkTool.MARKER || c.tool == MarkTool.TEXT_MARK || c.tool == MarkTool.MEASURE -> return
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
        typeface = Typeface.create(MarkFonts.families.getOrElse(m.font) { MarkFonts.families[0] }, Typeface.BOLD)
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

    /** The box of a callout or bubble, centred on its second point. */
    private fun labelBox(m: Mark): RectF {
        val p = textPaint(m)
        val lines = m.text.split('\n')
        val halfW = lines.maxOf { p.measureText(it) } / 2f + p.textSize * 0.6f
        val halfH = p.textSize * (1.25f * lines.size + 0.6f) / 2f
        val c = m.points.last()
        return RectF(c.x - halfW, c.y - halfH, c.x + halfW, c.y + halfH)
    }

    private fun stampBox(m: Mark): RectF {
        val a = m.points.first()
        val tall = m.size * 8f + 50f * unit
        val picture = if (m.text.startsWith("img:")) stampLoader(m.text.removePrefix("img:")) else null
        val wide = if (picture != null) tall * picture.width / picture.height else tall
        return RectF(a.x - wide / 2f, a.y - tall / 2f, a.x + wide / 2f, a.y + tall / 2f)
    }

    /** Words with whatever rim, halo or shadow the mark asks for. */
    private fun words(canvas: Canvas, m: Mark, p: Paint, ink: Int, x: Float, firstLine: Float) {
        val lines = m.text.split('\n')
        fun each() = lines.forEachIndexed { i, line -> canvas.drawText(line, x, firstLine + p.textSize * 1.25f * i, p) }
        if (m.outline) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = p.textSize * 0.16f
            p.strokeJoin = Paint.Join.ROUND
            p.color = contrast(ink)
            each()
            p.style = Paint.Style.FILL
        }
        p.color = ink
        if (m.shadow) p.setShadowLayer(p.textSize * 0.12f, p.textSize * 0.07f, p.textSize * 0.07f, 0xA0000000.toInt())
        each()
        p.clearShadowLayer()
    }

    private fun drawLabel(canvas: Canvas, m: Mark) {
        val box = labelBox(m)
        val target = m.points.first()
        val p = textPaint(m)
        val round = p.textSize * 0.4f
        val cx = box.centerX()
        val cy = box.centerY()
        val outside = !box.contains(target.x, target.y)
        val bubble = m.tool == MarkTool.BUBBLE
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        if (bubble) {
            fill.color = m.color
            if (outside) {
                // The tail: a wide base inside the box, its tip on what is being talked about.
                val dx = target.x - cx
                val dy = target.y - cy
                val length = max(1f, hypot(dx, dy))
                val half = min(box.width(), box.height()) * 0.3f
                val nx = -dy / length * half
                val ny = dx / length * half
                canvas.drawPath(Path().apply { moveTo(cx + nx, cy + ny); lineTo(target.x, target.y); lineTo(cx - nx, cy - ny); close() }, fill)
            }
            canvas.drawRoundRect(box, round * 1.6f, round * 1.6f, fill)
        } else {
            if (outside) {
                // The arrow starts where the line to the target leaves the box.
                val dx = target.x - cx
                val dy = target.y - cy
                val t = min(
                    if (dx == 0f) Float.MAX_VALUE else box.width() / 2f / kotlin.math.abs(dx),
                    if (dy == 0f) Float.MAX_VALUE else box.height() / 2f / kotlin.math.abs(dy),
                )
                val from = Pt(cx + dx * t, cy + dy * t)
                paint.reset()
                paint.isAntiAlias = true
                paint.color = m.color
                paint.strokeWidth = m.size
                paint.strokeCap = Paint.Cap.ROUND
                paint.style = Paint.Style.STROKE
                canvas.drawLine(from.x, from.y, target.x, target.y, paint)
                head(canvas, from, target, m)
            }
            fill.color = if (m.filled) m.color else contrast(m.color)
            canvas.drawRoundRect(box, round, round, fill)
            fill.style = Paint.Style.STROKE
            fill.strokeWidth = max(2f, m.size * 0.6f)
            fill.color = m.color
            canvas.drawRoundRect(box, round, round, fill)
        }
        val ink = if (bubble || m.filled) contrast(m.color) else m.color
        p.textAlign = Paint.Align.CENTER
        words(canvas, m, p, ink, cx, box.top + p.textSize * 1.25f)
    }

    private fun drawStamp(canvas: Canvas, m: Mark) {
        val box = stampBox(m)
        if (m.text.startsWith("img:")) {
            val picture = stampLoader(m.text.removePrefix("img:")) ?: return
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.alpha = m.color ushr 24
            canvas.drawBitmap(picture, null, box, p)
            return
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = m.color
        p.textSize = box.height() * 0.85f
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(m.text, box.centerX(), box.centerY() - (p.ascent() + p.descent()) / 2f, p)
    }

    private fun drawLens(canvas: Canvas, m: Mark, all: List<Mark>) {
        val lens = Lens.of(m, unit)
        val a = m.points.first()
        val b = m.points.last()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = max(3f, m.size * 0.7f)
        p.color = m.color
        val dx = b.x - a.x
        val dy = b.y - a.y
        val length = hypot(dx, dy)
        if (length > lens.source + lens.shown) {
            canvas.drawLine(
                a.x + dx / length * lens.source, a.y + dy / length * lens.source,
                b.x - dx / length * lens.shown, b.y - dy / length * lens.shown, p,
            )
        }
        canvas.drawCircle(a.x, a.y, lens.source, p)
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(b.x, b.y, lens.shown, Path.Direction.CW) })
        canvas.translate(b.x, b.y)
        canvas.scale(Lens.ZOOM, Lens.ZOOM)
        canvas.translate(-a.x, -a.y)
        // Everything that covers the detail covers it in the lens too, or hidden words would show.
        drawContent(canvas, all.filter { it.tool != MarkTool.MAGNIFY && it.tool != MarkTool.SPOTLIGHT })
        canvas.restore()
        canvas.drawCircle(b.x, b.y, lens.shown, p)
    }

    /** The picture, the hidden parts, then the drawings in their order. */
    private fun drawContent(canvas: Canvas, all: List<Mark>) {
        val marks = all.filter { !it.hidden }
        val base = state.base
        paint.reset()
        paint.isAntiAlias = true
        paint.isFilterBitmap = true
        canvas.drawBitmap(base, 0f, 0f, paint)
        // Hidden parts first, so lines drawn over them stay sharp.
        marks.forEach { if (it.tool == MarkTool.BLUR) drawBlur(canvas, base, rectOf(it)) else if (it.tool == MarkTool.HEAL) drawHeal(canvas, rectOf(it)) }
        val lights = marks.filter { it.tool == MarkTool.SPOTLIGHT }
        if (lights.isNotEmpty()) {
            canvas.save()
            lights.forEach {
                // Filled makes the lit part round.
                if (it.filled) canvas.clipOutPath(Path().apply { addOval(rectOf(it), Path.Direction.CW) })
                else canvas.clipOutRect(rectOf(it))
            }
            // The size of the pen sets how dark the rest becomes.
            val dark = (0x99 + (lights.last().size / unit - 8f) * 4f).toInt().coerceIn(60, 235)
            canvas.drawColor(dark shl 24)
            canvas.restore()
        }
        marks.forEach { m ->
            if (m.tool == MarkTool.MAGNIFY) {
                // While the finger is still dragging, both circles sit on the detail.
                drawLens(canvas, m, marks)
            } else turned(canvas, m) { draw(canvas, m) }
        }
    }

    private fun drawAll(canvas: Canvas, marks: List<Mark>, chosen: Int) {
        drawContent(canvas, marks)
        marks.getOrNull(chosen)?.let { ring(canvas, it) }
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
        if (m.tool == MarkTool.BLUR || m.tool == MarkTool.SPOTLIGHT || m.tool == MarkTool.HEAL || m.points.isEmpty()) return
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
            MarkTool.TEXT_MARK -> {
                paint.style = Paint.Style.STROKE
                paint.color = (m.color and 0x00FFFFFF) or (0x55 shl 24)
                paint.strokeWidth = m.size * 2f
                canvas.drawPath(Path().apply { moveTo(a.x, a.y); m.points.drop(1).forEach { lineTo(it.x, it.y) } }, paint)
            }
            MarkTool.HIGHLIGHT -> {
                paint.style = Paint.Style.FILL
                paint.color = (m.color and 0x00FFFFFF) or ((m.color ushr 24) * 2 / 5 shl 24)
                canvas.drawRect(rectOf(m), paint)
            }
            MarkTool.REPLACE -> drawReplaced(canvas, m)
            MarkTool.MEASURE -> drawMeasure(canvas, m)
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
                var ink = m.color
                if (m.filled) {
                    // A label: white or black words on a box of the chosen colour.
                    val box = textBounds(m).apply { inset(-p.textSize * 0.3f, -p.textSize * 0.15f) }
                    canvas.drawRoundRect(box, p.textSize * 0.3f, p.textSize * 0.3f, p)
                    ink = contrast(m.color)
                } else if (!m.outline && !m.shadow) {
                    p.setShadowLayer(p.textSize * 0.08f, 0f, 0f, contrast(m.color))
                    m.text.split('\n').forEachIndexed { i, line -> canvas.drawText(line, a.x, a.y + p.textSize * (0.33f + 1.25f * i), p) }
                    return
                }
                words(canvas, m, p, ink, a.x, a.y + p.textSize * 0.33f)
            }
            MarkTool.CALLOUT, MarkTool.BUBBLE -> if (m.text.isNotEmpty()) drawLabel(canvas, m) else canvas.drawLine(a.x, a.y, b.x, b.y, paint)
            MarkTool.STAMP -> drawStamp(canvas, m)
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

    private fun drawReplaced(canvas: Canvas, m: Mark) {
        val box = rectOf(m)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.typeface = Typeface.create(MarkFonts.families.getOrElse(m.font) { MarkFonts.families[0] }, Typeface.NORMAL)
        p.textSize = box.height() * 0.72f
        val wide = p.measureText(m.text)
        // Longer words get a little smaller first, then the box grows.
        if (wide > box.width() && wide > 0) p.textSize *= max(0.75f, box.width() / wide)
        val needed = p.measureText(m.text)
        val rightToLeft = m.text.any { it in '\u0590'..'\u08FF' }
        val area = RectF(box)
        if (needed > area.width()) if (rightToLeft) area.left = area.right - needed else area.right = area.left + needed
        p.color = m.back
        canvas.drawRect(area, p)
        p.color = m.color
        p.textAlign = if (rightToLeft) Paint.Align.RIGHT else Paint.Align.LEFT
        canvas.drawText(m.text, if (rightToLeft) box.right else box.left, box.centerY() - (p.ascent() + p.descent()) / 2f, p)
    }

    private fun drawMeasure(canvas: Canvas, m: Mark) {
        val a = m.points.first()
        val b = m.points.last()
        val length = hypot(b.x - a.x, b.y - a.y)
        if (length < 1f) return
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = max(2f, m.size * 0.5f)
        paint.pathEffect = null
        canvas.drawLine(a.x, a.y, b.x, b.y, paint)
        val tick = 10 * unit + m.size
        val nx = -(b.y - a.y) / length * tick
        val ny = (b.x - a.x) / length * tick
        canvas.drawLine(a.x - nx, a.y - ny, a.x + nx, a.y + ny, paint)
        canvas.drawLine(b.x - nx, b.y - ny, b.x + nx, b.y + ny, paint)
        // Upright or level lines read their angle as 90 or 0, whichever way they were drawn.
        val heading = kotlin.math.round(MarkGeometry.heading(a, b)).toInt() % 180
        val words = "${kotlin.math.round(length).toInt()} px · ${if (heading > 90) 180 - heading else heading}°"
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = 22 * unit + m.size
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        val x = (a.x + b.x) / 2f
        val y = (a.y + b.y) / 2f
        val half = p.measureText(words) / 2f + p.textSize * 0.35f
        p.color = m.color
        canvas.drawRoundRect(RectF(x - half, y - p.textSize * 0.75f, x + half, y + p.textSize * 0.75f), p.textSize * 0.4f, p.textSize * 0.4f, p)
        p.color = contrast(m.color)
        canvas.drawText(words, x, y - (p.ascent() + p.descent()) / 2f, p)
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
