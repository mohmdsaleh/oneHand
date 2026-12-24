package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** A point of a drawing, in the picture's own pixels. */
@Serializable
data class Pt(val x: Float, val y: Float)

@Serializable
enum class MarkTool {
    SELECT, PEN, MARKER, ERASER,
    LINE, ARROW, DOUBLE_ARROW, CURVE, RECT, ROUND_RECT, OVAL, TRIANGLE, STAR,
    TEXT, NUMBER, BLUR, SPOTLIGHT, CROP,
    /** A box of words with an arrow to what they are about, and a speech bubble. */
    CALLOUT, BUBBLE,
    /** A round lens that shows a detail enlarged. */
    MAGNIFY,
    /** A symbol, or a saved picture such as a signature. */
    STAMP,
    /** A highlighter that follows words: TEXT_MARK is the swipe, HIGHLIGHT the box it leaves. */
    TEXT_MARK, HIGHLIGHT,
    /** A box filled from its surroundings, and a box of new words over old ones. */
    HEAL, REPLACE,
    /** A line that tells its length and angle. */
    MEASURE,
    /** A small picture laid over the big one. */
    PICTURE,
    /** An arrow with bends, and a table. */
    PATH_ARROW, TABLE,
}

/** One thing drawn on a picture. Shapes use their first and last point, the pens use all of them. */
@Serializable
data class Mark(
    val tool: MarkTool,
    val points: List<Pt>,
    val color: Int,
    val size: Float,
    val filled: Boolean = false,
    val dashed: Boolean = false,
    val text: String = "",
    val number: Int = 0,
    /** Turned by this many degrees around its own middle. */
    val angle: Float = 0f,
    /** Words only: which typeface (see [MarkFonts]), a rim around the letters, a soft shadow. */
    val font: Int = 0,
    val outline: Boolean = false,
    val shadow: Boolean = false,
    /** A locked mark stays where it is and cannot be changed or removed until unlocked. */
    val locked: Boolean = false,
    /** Switched off in the list of layers. */
    val hidden: Boolean = false,
    /** The colour behind replaced words. */
    val back: Int = 0,
) {
    val center: Pt
        get() = if (points.isEmpty()) Pt(0f, 0f)
        else Pt((points.minOf { it.x } + points.maxOf { it.x }) / 2f, (points.minOf { it.y } + points.maxOf { it.y }) / 2f)

    fun moved(dx: Float, dy: Float): Mark = copy(points = points.map { Pt(it.x + dx, it.y + dy) })
}

object MarkGeometry {
    private fun toSegment(p: Pt, a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = dx * dx + dy * dy
        val t = if (len == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len).coerceIn(0f, 1f)
        return hypot(p.x - a.x - t * dx, p.y - a.y - t * dy)
    }

    /** The point that bends a curved arrow: a quarter of its length to the side of the middle. */
    fun curveControl(a: Pt, b: Pt) = Pt((a.x + b.x) / 2f + (b.y - a.y) * 0.3f, (a.y + b.y) / 2f - (b.x - a.x) * 0.3f)

    /** Whether a touch at [p] is on the mark. Text has its own test where it can be measured. */
    fun hits(m: Mark, p: Pt, slop: Float): Boolean {
        if (m.points.isEmpty()) return false
        @Suppress("NAME_SHADOWING")
        val p = rotate(p, m.center, -m.angle)
        val a = m.points.first()
        val b = m.points.last()
        val l = min(a.x, b.x)
        val t = min(a.y, b.y)
        val r = max(a.x, b.x)
        val bt = max(a.y, b.y)
        val inside = p.x >= l - slop && p.x <= r + slop && p.y >= t - slop && p.y <= bt + slop
        return when (m.tool) {
            MarkTool.PEN, MarkTool.MARKER ->
                if (m.points.size == 1) hypot(p.x - a.x, p.y - a.y) <= slop
                else m.points.zipWithNext().any { (s, e) -> toSegment(p, s, e) <= slop + m.size }
            MarkTool.HIGHLIGHT, MarkTool.HEAL, MarkTool.REPLACE, MarkTool.PICTURE, MarkTool.TABLE -> inside
            MarkTool.PATH_ARROW -> m.points.zipWithNext().any { (a, b) -> hits(m.copy(tool = MarkTool.LINE, points = listOf(a, b), angle = 0f), p, slop) }
            MarkTool.LINE, MarkTool.ARROW, MarkTool.DOUBLE_ARROW, MarkTool.MEASURE -> toSegment(p, a, b) <= slop + m.size
            MarkTool.CURVE -> {
                val c = curveControl(a, b)
                (0..16).map { i ->
                    val u = i / 16f
                    val v = 1 - u
                    Pt(v * v * a.x + 2 * v * u * c.x + u * u * b.x, v * v * a.y + 2 * v * u * c.y + u * u * b.y)
                }.zipWithNext().any { (s, e) -> toSegment(p, s, e) <= slop + m.size }
            }
            MarkTool.NUMBER -> hypot(p.x - a.x, p.y - a.y) <= slop + m.size * 3
            MarkTool.MAGNIFY -> Lens.of(m, 1f).let { lens ->
                hypot(p.x - b.x, p.y - b.y) <= lens.shown + slop || hypot(p.x - a.x, p.y - a.y) <= lens.source + slop
            }
            MarkTool.BLUR, MarkTool.SPOTLIGHT -> inside
            else -> {
                if (!inside) false
                else if (m.filled) true
                // An empty shape is taken by its outline, so what is inside it stays reachable.
                else p.x <= l + slop || p.x >= r - slop || p.y <= t + slop || p.y >= bt - slop || (r - l) < slop * 3 || (bt - t) < slop * 3
            }
        }
    }

    fun rotate(p: Pt, around: Pt, degrees: Float): Pt {
        if (degrees == 0f) return p
        val a = degrees * Math.PI.toFloat() / 180f
        val dx = p.x - around.x
        val dy = p.y - around.y
        return Pt(around.x + dx * cos(a) - dy * sin(a), around.y + dx * sin(a) + dy * cos(a))
    }

    /** The direction from [from] to [to] in degrees, 0 to the right and growing upwards, as people read it. */
    fun heading(from: Pt, to: Pt): Float {
        val d = -atan2(to.y - from.y, to.x - from.x) * 180f / Math.PI.toFloat()
        return (d + 360f) % 360f
    }

    /** [to] moved so the line from [from] lies on a multiple of [step] degrees, keeping its length. */
    fun snapAngle(from: Pt, to: Pt, step: Float = 15f): Pt {
        val length = hypot(to.x - from.x, to.y - from.y)
        val a = atan2(to.y - from.y, to.x - from.x)
        val unit = step * Math.PI.toFloat() / 180f
        val snapped = kotlin.math.round(a / unit) * unit
        return Pt(from.x + length * cos(snapped), from.y + length * sin(snapped))
    }

    /** [to] moved so the box from [from] is as wide as it is tall. */
    fun square(from: Pt, to: Pt): Pt {
        val side = max(abs(to.x - from.x), abs(to.y - from.y))
        return Pt(from.x + if (to.x < from.x) -side else side, from.y + if (to.y < from.y) -side else side)
    }

    /** Drags one end (0 or 1) of a two point mark to [to] while the other end stays where it is on the picture. */
    fun dragEnd(m: Mark, index: Int, to: Pt): Mark {
        val fixed = rotate(m.points[1 - index], m.center, m.angle)
        val middle = Pt((fixed.x + to.x) / 2f, (fixed.y + to.y) / 2f)
        val a = rotate(to, middle, -m.angle)
        val b = rotate(fixed, middle, -m.angle)
        return m.copy(points = if (index == 0) listOf(a, b) else listOf(b, a))
    }

    /** The two short strokes of an arrow head at [tip], coming from [from]. */
    fun arrowHead(from: Pt, tip: Pt, length: Float): Pair<Pt, Pt> {
        val angle = atan2(tip.y - from.y, tip.x - from.x)
        fun at(a: Float) = Pt(tip.x + length * cos(a), tip.y + length * sin(a))
        return at(angle + 2.6f) to at(angle - 2.6f)
    }
}

/** Turns a shape drawn by hand into a clean one. */
object ShapeRecognizer {
    data class Shape(val tool: MarkTool, val from: Pt, val to: Pt, val angle: Float = 0f)

    /**
     * Whether [points] are the two barbs drawn at an end of the line from [a] to [b]: a small "V" whose tip is
     * there. Returns 1 when the head is at [b], 0 when at [a], null otherwise.
     */
    fun headAt(points: List<Pt>, a: Pt, b: Pt): Int? {
        if (points.size < 3) return null
        val length = hypot(b.x - a.x, b.y - a.y)
        val s = simplify(points, length * 0.05f)
        if (s.size != 3) return null
        val (p, tip, q) = s
        val reach = length * 0.2f
        val end = when {
            hypot(tip.x - b.x, tip.y - b.y) < reach -> 1
            hypot(tip.x - a.x, tip.y - a.y) < reach -> 0
            else -> return null
        }
        val from = if (end == 1) a else b
        val to = if (end == 1) b else a
        // Both barbs are short and point back along the line.
        fun barb(x: Pt) = hypot(x.x - tip.x, x.y - tip.y) < length * 0.6f &&
            (x.x - tip.x) * (from.x - to.x) + (x.y - tip.y) * (from.y - to.y) > 0
        fun side(x: Pt) = (to.x - from.x) * (x.y - tip.y) - (to.y - from.y) * (x.x - tip.x)
        return if (barb(p) && barb(q) && side(p) * side(q) < 0) end else null
    }

    /** The turn (degrees, -45..45) at which the smallest box fits around the points. */
    private fun tilt(points: List<Pt>): Pair<Float, Float> {
        fun area(degrees: Float): Float {
            val turned = points.map { MarkGeometry.rotate(it, Pt(0f, 0f), -degrees) }
            return (turned.maxOf { it.x } - turned.minOf { it.x }) * (turned.maxOf { it.y } - turned.minOf { it.y })
        }
        var best = 0f
        var smallest = area(0f)
        for (d in -44..45 step 2) {
            val now = area(d.toFloat())
            if (now < smallest) { smallest = now; best = d.toFloat() }
        }
        return best to smallest / max(1f, area(0f))
    }

    fun recognize(points: List<Pt>, minSize: Float): Shape? {
        if (points.size < 4) return null
        val l = points.minOf { it.x }
        val r = points.maxOf { it.x }
        val t = points.minOf { it.y }
        val b = points.maxOf { it.y }
        val diag = hypot(r - l, b - t)
        if (diag < minSize) return null
        val length = points.zipWithNext().sumOf { (a, c) -> hypot(c.x - a.x, c.y - a.y).toDouble() }.toFloat()
        val first = points.first()
        val last = points.last()
        val gap = hypot(last.x - first.x, last.y - first.y)

        if (gap / length > 0.94f) return Shape(MarkTool.LINE, first, straighten(first, last))

        if (gap < diag * 0.28f && length > diag * 2f) {
            val (turn, shrink) = tilt(points)
            // Clearly smaller when turned: it was drawn at a slant. Recognise it upright, then turn it back.
            if (abs(turn) >= 8f && shrink < 0.82f) {
                val middle = Pt((l + r) / 2f, (t + b) / 2f)
                val upright = closed(points.map { MarkGeometry.rotate(it, middle, -turn) }, diag)
                if (upright != null && (upright.tool == MarkTool.RECT || upright.tool == MarkTool.OVAL)) {
                    val centre = MarkGeometry.rotate(
                        Pt((upright.from.x + upright.to.x) / 2f, (upright.from.y + upright.to.y) / 2f), middle, turn,
                    )
                    val halfW = (upright.to.x - upright.from.x) / 2f
                    val halfH = (upright.to.y - upright.from.y) / 2f
                    return upright.copy(from = Pt(centre.x - halfW, centre.y - halfH), to = Pt(centre.x + halfW, centre.y + halfH), angle = (turn + 360f) % 360f)
                }
            }
            return closed(points, diag)
        }

        // One stroke arrow: a long shaft, then the head drawn back from the tip.
        val s = simplify(points, diag * 0.05f)
        if (s.size in 3..6) {
            val shaft = hypot(s[1].x - s[0].x, s[1].y - s[0].y)
            val tip = s[1]
            val headStays = s.drop(2).all { hypot(it.x - tip.x, it.y - tip.y) < shaft * 0.45f }
            if (headStays && shaft > diag * 0.6f) return Shape(MarkTool.ARROW, s[0], tip)
        }
        return null
    }

    /**
     * Which closed shape a loop is: the one whose outline the drawn points stay closest to. Null when none is close,
     * so that the drawing is left as it was made.
     */
    private fun closed(points: List<Pt>, diag: Float): Shape? {
        val even = resample(points, 120)
        val l = even.minOf { it.x }
        val r = even.maxOf { it.x }
        val t = even.minOf { it.y }
        val b = even.maxOf { it.y }
        val w = r - l
        val h = b - t
        if (w <= 0f || h <= 0f) return null
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        fun off(distance: (Pt) -> Float) = even.sumOf { distance(it).toDouble() }.toFloat() / even.size / diag
        val rect = off { minOf(it.x - l, r - it.x, it.y - t, b - it.y) }
        val oval = off {
            val k = hypot((it.x - cx) / (w / 2f), (it.y - cy) / (h / 2f))
            val from = hypot(it.x - cx, it.y - cy)
            if (k < 0.01f) min(w, h) / 2f else abs(from - from / k)
        }
        val apex = Pt(cx, t)
        val left = Pt(l, b)
        val right = Pt(r, b)
        val triangle = off { minOf(toSide(it, apex, left), toSide(it, left, right), toSide(it, right, apex)) }
        val best = minOf(rect, oval, triangle)
        if (best > 0.055f) return null
        val tool = when (best) {
            rect -> MarkTool.RECT
            triangle -> MarkTool.TRIANGLE
            else -> MarkTool.OVAL
        }
        // Nearly as wide as tall: a true square or circle.
        if (tool != MarkTool.TRIANGLE && min(w, h) / max(w, h) > 0.85f) {
            val d = (w + h) / 2f
            return Shape(tool, Pt(cx - d / 2, cy - d / 2), Pt(cx + d / 2, cy + d / 2))
        }
        return Shape(tool, Pt(l, t), Pt(r, b))
    }

    private fun toSide(p: Pt, a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = dx * dx + dy * dy
        val t = if (len == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len).coerceIn(0f, 1f)
        return hypot(p.x - a.x - dx * t, p.y - a.y - dy * t)
    }

    /** Points evenly spaced along the path, so that slow parts of a stroke do not count for more. */
    private fun resample(points: List<Pt>, count: Int): List<Pt> {
        val lengths = points.zipWithNext().map { (a, b) -> hypot(b.x - a.x, b.y - a.y) }
        val total = lengths.sum()
        if (total <= 0f) return points
        val out = ArrayList<Pt>(count)
        var i = 0
        var passed = 0f
        for (n in 0 until count) {
            val at = total * n / count
            while (i < lengths.lastIndex && passed + lengths[i] < at) passed += lengths[i++]
            val f = if (lengths[i] == 0f) 0f else (at - passed) / lengths[i]
            out.add(Pt(points[i].x + (points[i + 1].x - points[i].x) * f, points[i].y + (points[i + 1].y - points[i].y) * f))
        }
        return out
    }

    /** Lines within a few degrees of level or upright are made exactly so. */
    private fun straighten(a: Pt, b: Pt): Pt {
        val dx = abs(b.x - a.x)
        val dy = abs(b.y - a.y)
        return when {
            dy < dx * 0.09f -> Pt(b.x, a.y)
            dx < dy * 0.09f -> Pt(a.x, b.y)
            else -> b
        }
    }

    /** Ramer–Douglas–Peucker: the few points that keep the form of the stroke. */
    fun simplify(points: List<Pt>, epsilon: Float): List<Pt> {
        if (points.size < 3) return points
        val a = points.first()
        val b = points.last()
        var far = 0
        var best = 0f
        val len = hypot(b.x - a.x, b.y - a.y)
        for (i in 1 until points.size - 1) {
            val p = points[i]
            val d = if (len == 0f) hypot(p.x - a.x, p.y - a.y)
            else abs((b.x - a.x) * (a.y - p.y) - (a.x - p.x) * (b.y - a.y)) / len
            if (d > best) { best = d; far = i }
        }
        if (best <= epsilon) return listOf(a, b)
        return simplify(points.subList(0, far + 1), epsilon).dropLast(1) + simplify(points.subList(far, points.size), epsilon)
    }
}

/** How large the two circles of a magnifier are; [unit] is the picture's own measure. */
data class Lens(val source: Float, val shown: Float) {
    companion object {
        const val ZOOM = 2.5f
        fun of(m: Mark, unit: Float): Lens {
            val source = m.size * 4f + 24f * unit
            return Lens(source, source * ZOOM)
        }
    }
}

object MarkFonts {
    /** Android family names; the first is the usual bold one. */
    val families = listOf("sans-serif", "serif", "monospace", "cursive", "sans-serif-condensed")
}
