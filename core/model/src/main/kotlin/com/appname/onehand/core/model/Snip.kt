package com.appname.onehand.core.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Geometry and detection behind the smart screenshot. Everything here is in pixels. */
object SnipGeometry {
    /** The box between two corners, whichever way the finger went, kept inside a [w] by [h] picture. */
    fun fromCorners(ax: Float, ay: Float, bx: Float, by: Float, w: Float, h: Float): SelBox = SelBox(
        min(ax, bx).coerceIn(0f, w), min(ay, by).coerceIn(0f, h),
        max(ax, bx).coerceIn(0f, w), max(ay, by).coerceIn(0f, h),
    )

    /**
     * The elements under the point, smallest first. Tiny ones, near copies of each other and boxes that are
     * practically the whole screen are left out.
     */
    fun targetsAt(candidates: List<SelBox>, x: Float, y: Float, w: Float, h: Float, minSide: Float): List<SelBox> {
        val out = ArrayList<SelBox>()
        candidates.asSequence()
            .map { SelBox(it.l.coerceIn(0f, w), it.t.coerceIn(0f, h), it.r.coerceIn(0f, w), it.b.coerceIn(0f, h)) }
            .filter { it.w >= minSide && it.h >= minSide }
            .filter { it.w * it.h < w * h * 0.93f }
            .filter { x >= it.l && x <= it.r && y >= it.t && y <= it.b }
            .sortedBy { it.w * it.h }
            .forEach { c -> if (out.none { near(it, c, minSide / 2f) }) out.add(c) }
        return out
    }

    private fun near(a: SelBox, b: SelBox, tol: Float) =
        abs(a.l - b.l) <= tol && abs(a.t - b.t) <= tol && abs(a.r - b.r) <= tol && abs(a.b - b.b) <= tol

    /** A tap picks the smallest element; tapping the same spot again takes the one around it, then starts over. */
    fun nextTarget(current: SelBox?, stack: List<SelBox>): SelBox? {
        if (stack.isEmpty()) return null
        val i = stack.indexOf(current)
        return stack[(i + 1) % stack.size]
    }

    /** Where each picture goes when they are joined one under the other: total size and the top of each. */
    fun column(sizes: List<Pair<Int, Int>>, gap: Int, maxHeight: Int): ColumnLayout {
        val width = sizes.maxOfOrNull { it.first } ?: 0
        val raw = sizes.sumOf { it.second } + gap * max(0, sizes.size - 1)
        val scale = if (raw > maxHeight) maxHeight.toFloat() / raw else 1f
        var top = 0
        val tops = sizes.map { s -> val t = (top * scale).toInt(); top += s.second + gap; t }
        return ColumnLayout((width * scale).toInt(), (raw * scale).toInt(), scale, tops)
    }

    data class ColumnLayout(val width: Int, val height: Int, val scale: Float, val tops: List<Int>)
}

/**
 * Finds the blocks of a picture (photos, cards, buttons, lines of text) without knowing anything about the app:
 * places where neighbouring pixels differ are grouped, and each group gives a box. It is used where the app does
 * not describe its content, for example inside a web page, a game or a picture.
 */
object VisualBlocks {
    fun find(pixels: IntArray, w: Int, h: Int, threshold: Int = 16): List<SelBox> {
        if (w < 3 || h < 3 || pixels.size < w * h) return emptyList()
        val lum = IntArray(w * h) { i ->
            val p = pixels[i]
            (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
        }
        val edge = BooleanArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (x + 1 < w && abs(lum[i] - lum[i + 1]) > threshold) { edge[i] = true; edge[i + 1] = true }
            if (y + 1 < h && abs(lum[i] - lum[i + w]) > threshold) { edge[i] = true; edge[i + w] = true }
        }
        // Two passes: tight groups (words, icons) and loose ones (paragraphs, cards), so a second tap can widen.
        return (blocks(edge, w, h, 1) + blocks(edge, w, h, 4)).distinct()
    }

    private fun blocks(edge: BooleanArray, w: Int, h: Int, join: Int): List<SelBox> {
        val wide = BooleanArray(w * h)
        for (y in 0 until h) {
            var reach = -1
            for (x in -join until w) {
                val ahead = x + join
                if (ahead < w && edge[y * w + ahead]) reach = ahead + join
                if (x >= 0 && x <= reach) wide[y * w + x] = true
            }
        }
        val mask = BooleanArray(w * h)
        for (x in 0 until w) {
            var reach = -1
            for (y in -join until h) {
                val ahead = y + join
                if (ahead < h && wide[ahead * w + x]) reach = ahead + join
                if (y >= 0 && y <= reach) mask[y * w + x] = true
            }
        }
        val seen = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val out = ArrayList<SelBox>()
        for (start in 0 until w * h) {
            if (!mask[start] || seen[start]) continue
            var head = 0
            var tail = 0
            queue[tail++] = start
            seen[start] = true
            var l = w; var t = h; var r = -1; var b = -1
            while (head < tail) {
                val i = queue[head++]
                val x = i % w
                val y = i / w
                if (edge[i]) { l = min(l, x); t = min(t, y); r = max(r, x); b = max(b, y) }
                if (x > 0 && mask[i - 1] && !seen[i - 1]) { seen[i - 1] = true; queue[tail++] = i - 1 }
                if (x + 1 < w && mask[i + 1] && !seen[i + 1]) { seen[i + 1] = true; queue[tail++] = i + 1 }
                if (y > 0 && mask[i - w] && !seen[i - w]) { seen[i - w] = true; queue[tail++] = i - w }
                if (y + 1 < h && mask[i + w] && !seen[i + w]) { seen[i + w] = true; queue[tail++] = i + w }
            }
            if (r - l >= 5 && b - t >= 5) out.add(SelBox(l.toFloat(), t.toFloat(), r + 1f, b + 1f))
        }
        return out
    }
}

/** The size of a pinned picture. One number, the width, decides both sides, so the picture can never be stretched. */
object PinSize {
    /** [wanted] brought inside what fits: at least [minSide] wide, never wider than [maxW] or taller than [maxH]. */
    fun width(wanted: Float, bitmapW: Int, bitmapH: Int, minSide: Int, maxW: Int, maxH: Int): Float {
        val widest = max(1f, min(maxW.toFloat(), maxH.toFloat() * bitmapW / bitmapH))
        return wanted.coerceIn(min(minSide.toFloat(), widest), widest)
    }

    fun height(width: Float, bitmapW: Int, bitmapH: Int): Int = max(1, (width * bitmapH / bitmapW + 0.5f).toInt())
}
