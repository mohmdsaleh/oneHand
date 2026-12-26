package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowRightAlt
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.LooksOne
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.MarkTool
import com.appname.onehand.core.model.Pt
import com.appname.onehand.core.model.ShapeRecognizer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What can be drawn straight onto a pinned picture. */
internal enum class QuickTool { SELECT, PEN, LINE, ARROW, HIGHLIGHT, RECT, OVAL, COVER, NUMBER, TEXT, ERASER }

/** One thing drawn, in the picture's own pixels. */
internal data class QuickStroke(
    val tool: QuickTool,
    val color: Long,
    val width: Float,
    val points: List<Offset>,
    val filled: Boolean = false,
    val alpha: Float = 1f,
    val text: String = "",
    val number: Int = 0,
    /** Degrees, for a box or oval drawn at a slant. */
    val angle: Float = 0f,
)

/** Draws the strokes; used both for what is seen while drawing and for the finished picture. */
internal object QuickRender {
    private fun textSize(s: QuickStroke) = s.width * 5f

    private fun box(a: Offset, b: Offset) = RectF(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))

    private fun textBox(s: QuickStroke, paint: Paint): RectF {
        paint.textSize = textSize(s)
        paint.typeface = Typeface.DEFAULT_BOLD
        val lines = s.text.split('\n')
        val w = lines.maxOf { paint.measureText(it) }
        val at = s.points.first()
        return RectF(at.x - w / 2f, at.y - textSize(s), at.x + w / 2f, at.y + textSize(s) * (1.2f * lines.size - 0.8f))
    }

    fun draw(canvas: Canvas, strokes: List<QuickStroke>) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        strokes.forEach { s ->
            val color = s.color.toInt()
            val alpha = (255 * s.alpha * if (s.tool == QuickTool.HIGHLIGHT) 0.4f else 1f).roundToInt().coerceIn(0, 255)
            paint.reset()
            paint.isAntiAlias = true
            paint.color = color
            paint.alpha = alpha
            paint.strokeWidth = s.width
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.style = Paint.Style.STROKE
            val a = s.points.first()
            val b = s.points.last()
            canvas.save()
            if (s.angle != 0f) canvas.rotate(s.angle, (a.x + b.x) / 2f, (a.y + b.y) / 2f)
            when (s.tool) {
                QuickTool.RECT, QuickTool.OVAL, QuickTool.COVER -> {
                    if (s.filled || s.tool == QuickTool.COVER) paint.style = Paint.Style.FILL
                    if (s.tool == QuickTool.OVAL) canvas.drawOval(box(a, b), paint) else canvas.drawRect(box(a, b), paint)
                }
                QuickTool.NUMBER -> {
                    val r = s.width * 3f
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(a.x, a.y, r, paint)
                    paint.color = contrast(color)
                    paint.textSize = r * 1.2f
                    paint.textAlign = Paint.Align.CENTER
                    paint.typeface = Typeface.DEFAULT_BOLD
                    canvas.drawText(s.number.toString(), a.x, a.y - (paint.ascent() + paint.descent()) / 2f, paint)
                }
                QuickTool.TEXT -> if (s.text.isNotEmpty()) {
                    paint.textSize = textSize(s)
                    paint.typeface = Typeface.DEFAULT_BOLD
                    paint.textAlign = Paint.Align.CENTER
                    s.text.split('\n').forEachIndexed { i, line ->
                        val y = a.y + i * textSize(s) * 1.2f
                        // A rim keeps the words readable on any picture.
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = textSize(s) / 8f
                        paint.color = contrast(color)
                        paint.alpha = alpha
                        canvas.drawText(line, a.x, y, paint)
                        paint.style = Paint.Style.FILL
                        paint.color = color
                        paint.alpha = alpha
                        canvas.drawText(line, a.x, y, paint)
                    }
                }
                QuickTool.ERASER, QuickTool.SELECT -> {}
                else -> {
                    // One path for the whole stroke, so a highlight doesn't darken where it overlaps itself.
                    val path = Path()
                    path.moveTo(a.x, a.y)
                    if (s.points.size == 1) path.lineTo(a.x + 0.1f, a.y)
                    s.points.drop(1).forEach { path.lineTo(it.x, it.y) }
                    if (s.tool == QuickTool.ARROW && s.points.size > 1) {
                        val angle = atan2(b.y - a.y, b.x - a.x)
                        val long = s.width * 4f
                        path.moveTo(b.x - long * cos(angle - 0.5f), b.y - long * sin(angle - 0.5f))
                        path.lineTo(b.x, b.y)
                        path.lineTo(b.x - long * cos(angle + 0.5f), b.y - long * sin(angle + 0.5f))
                    }
                    canvas.drawPath(path, paint)
                }
            }
            canvas.restore()
        }
    }

    /** The box around a stroke, before any slant. */
    fun bounds(s: QuickStroke): RectF {
        val a = s.points.first()
        return when (s.tool) {
            QuickTool.TEXT -> textBox(s, Paint())
            QuickTool.NUMBER -> RectF(a.x - s.width * 3f, a.y - s.width * 3f, a.x + s.width * 3f, a.y + s.width * 3f)
            else -> RectF(s.points.minOf { it.x }, s.points.minOf { it.y }, s.points.maxOf { it.x }, s.points.maxOf { it.y })
        }
    }

    fun corners(r: RectF) = listOf(Offset(r.left, r.top), Offset(r.right, r.top), Offset(r.right, r.bottom), Offset(r.left, r.bottom))

    /** The frame and handles of the chosen stroke; drawn over the picture but never into it. */
    fun drawSelection(canvas: Canvas, s: QuickStroke, dp: Float) {
        val r = bounds(s).apply { inset(-6 * dp, -6 * dp) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * dp
        paint.color = 0xFF000000.toInt()
        canvas.drawRect(r, paint)
        paint.color = 0xFFFFFFFF.toInt()
        paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(6 * dp, 6 * dp), 0f)
        canvas.drawRect(r, paint)
        paint.pathEffect = null
        paint.style = Paint.Style.FILL
        corners(r).forEach {
            paint.color = 0xFF1E88E5.toInt()
            canvas.drawCircle(it.x, it.y, 6 * dp, paint)
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(it.x, it.y, 3 * dp, paint)
        }
    }

    private fun contrast(color: Int): Int {
        val light = (0.299f * ((color shr 16) and 255) + 0.587f * ((color shr 8) and 255) + 0.114f * (color and 255)) > 150f
        return if (light) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }

    private fun toSegment(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val long = dx * dx + dy * dy
        val t = if (long == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / long).coerceIn(0f, 1f)
        return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy)
    }

    private fun turn(p: Offset, around: Offset, degrees: Float): Offset {
        val r = degrees * Math.PI.toFloat() / 180f
        val dx = p.x - around.x
        val dy = p.y - around.y
        return Offset(around.x + dx * cos(r) - dy * sin(r), around.y + dx * sin(r) + dy * cos(r))
    }

    /** Whether a touch at [p], [reach] wide, lands on the stroke. */
    fun hits(s: QuickStroke, p: Offset, reach: Float): Boolean {
        val near = reach + s.width / 2f
        @Suppress("NAME_SHADOWING")
        val p = if (s.angle == 0f) p else turn(p, Offset((s.points.first().x + s.points.last().x) / 2f, (s.points.first().y + s.points.last().y) / 2f), -s.angle)
        val a = s.points.first()
        val b = s.points.last()
        return when (s.tool) {
            QuickTool.NUMBER -> hypot(p.x - a.x, p.y - a.y) <= s.width * 3f + reach
            QuickTool.TEXT -> s.text.isNotEmpty() && textBox(s, Paint()).apply { inset(-reach, -reach) }.contains(p.x, p.y)
            QuickTool.RECT, QuickTool.COVER, QuickTool.OVAL -> {
                val r = box(a, b)
                val corners = listOf(Offset(r.left, r.top), Offset(r.right, r.top), Offset(r.right, r.bottom), Offset(r.left, r.bottom))
                if (s.filled || s.tool == QuickTool.COVER) RectF(r).apply { inset(-reach, -reach) }.contains(p.x, p.y)
                else if (s.tool == QuickTool.OVAL) {
                    val rx = max(1f, r.width() / 2f)
                    val ry = max(1f, r.height() / 2f)
                    val d = hypot((p.x - r.centerX()) / rx, (p.y - r.centerY()) / ry)
                    kotlin.math.abs(d - 1f) * min(rx, ry) <= near
                } else corners.indices.any { toSegment(p, corners[it], corners[(it + 1) % 4]) <= near }
            }
            else -> if (s.points.size == 1) hypot(p.x - a.x, p.y - a.y) <= near
            else s.points.zipWithNext().any { (x, y) -> toSegment(p, x, y) <= near }
        }
    }

    /** The picture with the strokes drawn into it. */
    fun bake(picture: Bitmap, strokes: List<QuickStroke>): Bitmap {
        if (strokes.isEmpty()) return picture
        val out = picture.copy(Bitmap.Config.ARGB_8888, true) ?: return picture
        draw(Canvas(out), strokes)
        return out
    }
}

/** The loose strokes shown over the pinned picture while it is being drawn on; touches pass through it. */
internal class QuickInk(context: Context, private val drawing: QuickDrawing, private val picturePixels: () -> Int) : View(context) {
    override fun onDraw(canvas: Canvas) {
        val k = width.toFloat() / picturePixels().coerceAtLeast(1)
        canvas.save()
        canvas.scale(k, k)
        QuickRender.draw(canvas, drawing.strokes + listOfNotNull(drawing.current))
        drawing.strokes.getOrNull(drawing.selected)?.takeIf { drawing.tool == QuickTool.SELECT }?.let { QuickRender.drawSelection(canvas, it, drawing.pixelsPerDp) }
        canvas.restore()
    }
}

/** What is being drawn on a pin. */
internal class QuickDrawing(initial: List<QuickStroke>) {
    var tool by mutableStateOf(QuickTool.PEN)
        private set
    var color by mutableStateOf(COLORS[0])
        private set
    /** Thickness in dp as seen on screen. */
    var size by mutableStateOf(4f)
        private set
    var opacity by mutableStateOf(1f)
        private set
    var filled by mutableStateOf(false)
        private set
    var strokes by mutableStateOf(initial)
        private set
    var current by mutableStateOf<QuickStroke?>(null)
        private set
    /** The text being typed, or -1. */
    var typing by mutableStateOf(-1)
        private set
    private var history by mutableStateOf(listOf<List<QuickStroke>>())
    private var atDown: List<QuickStroke>? = null
    var pixelsPerDp = 1f
        private set
    private var perDp: Float
        get() = pixelsPerDp
        set(value) { pixelsPerDp = value }
    /** The chosen stroke, or -1. */
    var selected by mutableStateOf(-1)
        private set
    /** A rough circle, box or line becomes a neat one. */
    var smart by mutableStateOf(true)
    /** The stroke whose look has already been kept for undo while it is being changed. */
    private var restyled = -1
    private var grabbed: QuickStroke? = null
    private var grabAt = Offset.Zero
    /** The corner that stays put while the opposite one is pulled. */
    private var pivot: Offset? = null
    private var pulled = Offset.Zero

    /** Redraw what is on the picture. */
    var onChange: () -> Unit = {}
    /** The keyboard is needed, or no longer. */
    var onTyping: (Boolean) -> Unit = {}

    val canUndo: Boolean get() = history.isNotEmpty() || strokes.isNotEmpty()

    fun choose(t: QuickTool) {
        stopTyping()
        tool = t
        if (t != QuickTool.SELECT) select(-1)
        onChange()
    }

    private fun select(i: Int) {
        selected = i
        restyled = -1
    }

    // A change of look also changes the text being typed, or the chosen stroke.
    fun paint(c: Long) { color = c; restyle { it.copy(color = c) } }
    fun thickness(v: Float) { size = v.coerceIn(1f, 30f); restyle { it.copy(width = widthOf(it.tool)) } }
    fun solid(v: Float) { opacity = v; restyle { it.copy(alpha = v) } }
    fun fill(v: Boolean) { filled = v; restyle { it.copy(filled = v) } }

    private fun restyle(change: (QuickStroke) -> QuickStroke) {
        val i = if (typing >= 0) typing else selected
        if (i in strokes.indices) {
            // Kept once, however long the slider is dragged.
            if (typing < 0 && restyled != i) { restyled = i; history = (history + listOf(strokes)).takeLast(60) }
            strokes = strokes.toMutableList().also { it[i] = change(it[i]) }
        }
        onChange()
    }

    private fun widthOf(t: QuickTool) = size * perDp * if (t == QuickTool.HIGHLIGHT) 4f else 1f

    private fun remember(before: List<QuickStroke>) {
        if (before != strokes) history = (history + listOf(before)).takeLast(60)
    }

    private fun scaled(s: QuickStroke, around: Offset, fx: Float, fy: Float): QuickStroke {
        // Letters and numbers keep their shape: they only grow.
        val even = s.tool == QuickTool.TEXT || s.tool == QuickTool.NUMBER
        val f = max(abs(fx), abs(fy)).coerceIn(0.05f, 40f)
        val x = if (even) f else fx
        val y = if (even) f else fy
        return s.copy(
            points = s.points.map { Offset(around.x + (it.x - around.x) * x, around.y + (it.y - around.y) * y) },
            width = if (even) (s.width * f).coerceIn(perDp, 200 * perDp) else s.width,
        )
    }

    private fun replace(i: Int, s: QuickStroke) {
        if (i in strokes.indices) strokes = strokes.toMutableList().also { it[i] = s }
    }

    /** The mouse wheel, or the buttons: the chosen stroke gets bigger or smaller. */
    fun grow(factor: Float) {
        val s = strokes.getOrNull(selected) ?: return
        if (restyled != selected) { restyled = selected; history = (history + listOf(strokes)).takeLast(60) }
        val box = QuickRender.bounds(s)
        replace(selected, scaled(s, Offset(box.centerX(), box.centerY()), factor, factor))
        onChange()
    }

    fun deleteSelected() {
        if (selected !in strokes.indices) return
        val before = strokes
        strokes = strokes.filterIndexed { i, _ -> i != selected }
        select(-1)
        remember(before)
        onChange()
    }

    fun copySelected() {
        val s = strokes.getOrNull(selected) ?: return
        val before = strokes
        val by = Offset(14 * perDp, 14 * perDp)
        strokes = strokes + s.copy(points = s.points.map { it + by })
        select(strokes.lastIndex)
        remember(before)
        onChange()
    }

    fun editSelectedText() {
        val i = selected
        if (strokes.getOrNull(i)?.tool != QuickTool.TEXT) return
        history = (history + listOf(strokes)).takeLast(60)
        typing = i
        onTyping(true)
        onChange()
    }

    /** A finger landed; [dp] is how many of the picture's pixels one dp on screen covers. */
    fun begin(at: Offset, dp: Float) {
        perDp = dp
        atDown = strokes
        restyled = -1
        when (tool) {
            QuickTool.SELECT -> {
                stopTyping()
                val now = strokes.getOrNull(selected)
                pivot = null
                if (now != null) {
                    val box = QuickRender.corners(QuickRender.bounds(now).apply { inset(-6 * dp, -6 * dp) })
                    val corner = box.indices.firstOrNull { hypot(box[it].x - at.x, box[it].y - at.y) < 16 * dp }
                    if (corner != null) {
                        val real = QuickRender.corners(QuickRender.bounds(now))
                        pivot = real[(corner + 2) % 4]
                        pulled = real[corner]
                        grabbed = now
                        onChange()
                        return
                    }
                }
                select(strokes.indexOfLast { QuickRender.hits(it, at, 10 * dp) })
                grabbed = strokes.getOrNull(selected)
                grabAt = at
                // The sliders show what is chosen.
                grabbed?.let { color = it.color; opacity = it.alpha; size = (it.width / dp / if (it.tool == QuickTool.HIGHLIGHT) 4f else 1f).coerceIn(1f, 30f) }
            }
            QuickTool.ERASER -> erase(at)
            QuickTool.TEXT -> {
                stopTyping()
                val i = strokes.indexOfLast { it.tool == QuickTool.TEXT && QuickRender.hits(it, at, 8 * dp) }
                typing = if (i >= 0) i else {
                    strokes = strokes + QuickStroke(tool, color, widthOf(tool), listOf(at), alpha = opacity)
                    strokes.lastIndex
                }
                onTyping(true)
            }
            QuickTool.NUMBER -> current = QuickStroke(tool, color, widthOf(tool), listOf(at), alpha = opacity, number = strokes.count { it.tool == tool } + 1)
            else -> current = QuickStroke(tool, color, widthOf(tool), listOf(at), filled, opacity)
        }
        onChange()
    }

    fun extend(to: Offset) {
        if (tool == QuickTool.ERASER) erase(to)
        if (tool == QuickTool.TEXT) restyle { it.copy(points = listOf(to)) }
        if (tool == QuickTool.SELECT) {
            val start = grabbed ?: return
            val anchor = pivot
            if (anchor != null) {
                fun ratio(now: Float, was: Float) = if (abs(was) < 1f) 1f else now / was
                replace(selected, scaled(start, anchor, ratio(to.x - anchor.x, pulled.x - anchor.x), ratio(to.y - anchor.y, pulled.y - anchor.y)))
            } else {
                replace(selected, start.copy(points = start.points.map { it + (to - grabAt) }))
            }
            onChange()
        }
        val now = current ?: return
        current = now.copy(
            points = when (now.tool) {
                QuickTool.PEN, QuickTool.HIGHLIGHT -> now.points + to
                QuickTool.NUMBER -> listOf(to)
                else -> listOf(now.points.first(), to)
            },
        )
        onChange()
    }

    private fun erase(at: Offset) {
        val left = strokes.filterNot { QuickRender.hits(it, at, size * perDp * 2f) }
        if (left.size != strokes.size) strokes = left
        onChange()
    }

    /** The neat shape a freehand stroke stands for, or null. */
    private fun neat(s: QuickStroke): QuickStroke? {
        if (!smart || s.tool != QuickTool.PEN || s.points.size < 6) return null
        val shape = ShapeRecognizer.recognize(s.points.map { Pt(it.x, it.y) }, 24 * perDp) ?: return null
        val tool = when (shape.tool) {
            MarkTool.LINE -> QuickTool.LINE
            MarkTool.ARROW -> QuickTool.ARROW
            MarkTool.RECT, MarkTool.ROUND_RECT -> QuickTool.RECT
            MarkTool.OVAL -> QuickTool.OVAL
            else -> return null
        }
        return s.copy(tool = tool, points = listOf(Offset(shape.from.x, shape.from.y), Offset(shape.to.x, shape.to.y)), angle = shape.angle)
    }

    fun end() {
        val drawn = current
        current = null
        val before = atDown
        atDown = null
        grabbed = null
        pivot = null
        if (drawn != null) {
            strokes = strokes + drawn
            before?.let { remember(it) }
            val shape = neat(drawn)
            if (shape != null) {
                // Undo once gives back what was really drawn.
                val free = strokes
                strokes = strokes.dropLast(1) + shape
                remember(free)
            }
        } else before?.let { remember(it) }
        onChange()
    }

    /** A second finger came: what the first one did is taken back. */
    fun cancel() {
        current = null
        grabbed = null
        pivot = null
        atDown?.let { strokes = it }
        atDown = null
        if (typing >= 0) { typing = -1; onTyping(false) }
        onChange()
    }

    fun type(words: String) {
        restyle { it.copy(text = words.take(200)) }
    }

    /** The text is finished and stays chosen, ready to be moved and sized. */
    fun finishText() {
        val words = strokes.getOrNull(typing)
        stopTyping()
        val i = if (words == null) -1 else strokes.indexOfLast { it == words }
        if (i >= 0) { tool = QuickTool.SELECT; select(i) }
        onChange()
    }

    fun stopTyping() {
        if (typing < 0) return
        typing = -1
        strokes = strokes.filterNot { it.tool == QuickTool.TEXT && it.text.isBlank() }
        onTyping(false)
        onChange()
    }

    fun undo() {
        stopTyping()
        select(-1)
        if (history.isNotEmpty()) {
            strokes = history.last()
            history = history.dropLast(1)
        } else strokes = strokes.dropLast(1)
        onChange()
    }

    /** Everything off the picture; undo brings it back. */
    fun clear() {
        stopTyping()
        select(-1)
        val before = strokes
        strokes = emptyList()
        remember(before)
        onChange()
    }

    companion object {
        val COLORS = longArrayOf(0xFFE53935, 0xFFFF9100, 0xFFFFD600, 0xFF00C853, 0xFF2979FF, 0xFFAA00FF, 0xFF000000, 0xFFFFFFFF)
    }
}

/** The bar of the quick drawing, in the place of the pin's buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickDrawBar(drawing: QuickDrawing, canRestore: Boolean, onRestore: () -> Unit, onPickScreen: () -> Unit, onDone: () -> Unit) {
    var open by remember { mutableStateOf(true) }
    var anyColor by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
        Column(Modifier.widthIn(max = 270.dp).padding(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconAct(Icons.Rounded.Undo, R.string.quick_undo, enabled = drawing.canUndo, size = 40) { drawing.undo() }
                IconAct(Icons.Rounded.Restore, R.string.quick_original, enabled = canRestore || drawing.strokes.isNotEmpty(), size = 40) { onRestore() }
                IconAct(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, R.string.quick_more, size = 40) { open = !open }
                IconAct(Icons.Rounded.Check, R.string.quick_done, selected = true, size = 40) { onDone() }
            }
            if (drawing.typing >= 0) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(drawing.typing) {
                    // The window needs a moment to be able to take the keyboard.
                    kotlinx.coroutines.delay(150)
                    runCatching { focus.requestFocus() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.width(220.dp)) {
                        BasicTextField(
                            value = drawing.strokes.getOrNull(drawing.typing)?.text.orEmpty(),
                            onValueChange = { drawing.type(it) },
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.padding(10.dp).fillMaxWidth().focusRequester(focus),
                        )
                    }
                    IconAct(Icons.Rounded.Check, R.string.quick_text_done, size = 40) { drawing.finishText() }
                }
            }
            if (!open) return@Column
            FlowRow {
                listOf(
                    Triple(QuickTool.SELECT, Icons.Rounded.NearMe, R.string.quick_select),
                    Triple(QuickTool.PEN, Icons.Rounded.Edit, R.string.quick_pen),
                    Triple(QuickTool.HIGHLIGHT, Icons.Rounded.BorderColor, R.string.quick_highlight),
                    Triple(QuickTool.LINE, Icons.Rounded.HorizontalRule, R.string.quick_line),
                    Triple(QuickTool.ARROW, Icons.Rounded.ArrowRightAlt, R.string.quick_arrow),
                    Triple(QuickTool.RECT, Icons.Rounded.CheckBoxOutlineBlank, R.string.quick_rect),
                    Triple(QuickTool.OVAL, Icons.Rounded.RadioButtonUnchecked, R.string.quick_oval),
                    Triple(QuickTool.TEXT, Icons.Rounded.TextFields, R.string.quick_text),
                    Triple(QuickTool.NUMBER, Icons.Rounded.LooksOne, R.string.quick_number),
                    Triple(QuickTool.COVER, Icons.Rounded.Stop, R.string.quick_cover),
                    Triple(QuickTool.ERASER, Icons.Rounded.AutoFixNormal, R.string.quick_eraser),
                ).forEach { (tool, icon, label) ->
                    IconAct(icon, label, selected = drawing.tool == tool, size = 38) { drawing.choose(tool) }
                }
                if (drawing.tool == QuickTool.RECT || drawing.tool == QuickTool.OVAL) {
                    IconAct(Icons.Rounded.FormatColorFill, R.string.quick_fill, selected = drawing.filled, size = 38) { drawing.fill(!drawing.filled) }
                }
                IconAct(Icons.Rounded.AutoAwesome, R.string.quick_smart, selected = drawing.smart, size = 38) { drawing.smart = !drawing.smart }
            }
            val chosen = drawing.strokes.getOrNull(drawing.selected)?.takeIf { drawing.tool == QuickTool.SELECT }
            if (chosen != null) Row {
                IconAct(Icons.Rounded.Remove, R.string.quick_smaller, size = 36) { drawing.grow(1f / 1.15f) }
                IconAct(Icons.Rounded.Add, R.string.quick_bigger, size = 36) { drawing.grow(1.15f) }
                IconAct(Icons.Rounded.ContentCopy, R.string.quick_duplicate, size = 36) { drawing.copySelected() }
                if (chosen.tool == QuickTool.TEXT) IconAct(Icons.Rounded.TextFields, R.string.quick_edit_text, size = 36) { drawing.editSelectedText() }
                if (chosen.tool == QuickTool.RECT || chosen.tool == QuickTool.OVAL) IconAct(Icons.Rounded.FormatColorFill, R.string.quick_fill, selected = chosen.filled, size = 36) { drawing.fill(!chosen.filled) }
                IconAct(Icons.Rounded.Delete, R.string.quick_delete, size = 36) { drawing.deleteSelected() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quick_size), Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall)
                Slider(value = drawing.size, onValueChange = { drawing.thickness(it) }, valueRange = 1f..30f, modifier = Modifier.width(160.dp).height(32.dp))
                // A dot as thick as the line will be.
                Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(drawing.size.coerceIn(2f, 30f).dp).background(Color(drawing.color.toInt()), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                }
                Text("${drawing.size.roundToInt()}", Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.quick_opacity), Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall)
                Slider(value = drawing.opacity, onValueChange = { drawing.solid(it) }, valueRange = 0.15f..1f, modifier = Modifier.width(160.dp).height(32.dp))
                Text("${(drawing.opacity * 100).roundToInt()}%", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelSmall)
            }
            FlowRow {
                QuickDrawing.COLORS.forEach { c ->
                    Box(Modifier.size(32.dp).clickable { drawing.paint(c) }, contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(if (drawing.color == c) 28.dp else 20.dp).background(Color(c.toInt()), CircleShape)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                }
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    IconAct(Icons.Rounded.Colorize, R.string.quick_pick_screen, size = 32) { onPickScreen() }
                }
                // Any other color.
                Box(Modifier.size(32.dp).clickable { anyColor = !anyColor }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(24.dp).background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }), CircleShape))
                }
            }
            if (anyColor) {
                val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(drawing.color.toInt(), it) } }
                var hue by remember { mutableStateOf(hsv[0]) }
                var sat by remember { mutableStateOf(hsv[1]) }
                var light by remember { mutableStateOf(hsv[2]) }
                fun apply() = drawing.paint(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, light)).toLong() and 0xFFFFFFFFL)
                Pad(Modifier.padding(6.dp).width(240.dp).height(90.dp), { x, y -> sat = x; light = 1f - y; apply() }) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val at = Offset(sat * size.width, (1f - light) * size.height)
                    drawCircle(Color.Black, 9.dp.toPx(), at, style = Stroke(3.dp.toPx()))
                    drawCircle(Color.White, 9.dp.toPx(), at, style = Stroke(1.5f.dp.toPx()))
                }
                Pad(Modifier.padding(6.dp).width(240.dp).height(22.dp), { x, _ -> hue = x * 359f; apply() }) {
                    drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
                    val x = hue / 359f * size.width
                    drawLine(Color.Black, Offset(x, 0f), Offset(x, size.height), 6.dp.toPx())
                    drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                }
                Text("#%06X".format(drawing.color.toInt() and 0xFFFFFF), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** A patch that reports where it is touched, from 0 to 1 each way. */
@Composable
private fun Pad(modifier: Modifier, onAt: (Float, Float) -> Unit, draw: DrawScope.() -> Unit) {
    val report by rememberUpdatedState(onAt)
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                var change = awaitFirstDown()
                while (change.pressed) {
                    report((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))
                    change.consume()
                    change = awaitPointerEvent().changes.firstOrNull() ?: break
                }
            }
        },
        onDraw = draw,
    )
}
