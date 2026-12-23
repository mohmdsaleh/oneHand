package com.appname.onehand.core.model

import kotlin.math.abs

/**
 * Joining screen pictures taken while a page scrolls. Each row of a picture is reduced to a few brightness
 * values; comparing those finds how far the page moved, and which rows at the top and bottom never move.
 */
object Stitch {
    /** [data] holds [buckets] brightness values for each of the [height] rows. */
    class Frame(val height: Int, val buckets: Int, val data: IntArray) {
        /** Rows that are one flat colour fit anywhere, so they cannot tell how far the page moved. */
        fun textured(row: Int): Boolean {
            var low = 255
            var high = 0
            for (k in 0 until buckets) {
                val v = data[row * buckets + k]
                if (v < low) low = v
                if (v > high) high = v
            }
            return high - low > 12
        }
    }

    private fun same(a: Frame, i: Int, b: Frame, j: Int, tolerance: Int): Boolean {
        var total = 0
        for (k in 0 until a.buckets) total += abs(a.data[i * a.buckets + k] - b.data[j * b.buckets + k])
        return total <= tolerance * a.buckets
    }

    /** Nothing moved: the page is at its end, or does not scroll. */
    fun unchanged(a: Frame, b: Frame): Boolean =
        (0 until a.height).count { same(a, it, b, it, 3) } >= a.height * 0.985f

    /** Rows at the top that stay put, such as a title bar. */
    fun header(a: Frame, b: Frame): Int {
        var n = 0
        while (n < a.height / 3 && same(a, n, b, n, 3)) n++
        return n
    }

    /** Rows at the bottom that stay put, such as a button bar. */
    fun footer(a: Frame, b: Frame): Int {
        var n = 0
        while (n < a.height / 4 && same(a, a.height - 1 - n, b, b.height - 1 - n, 3)) n++
        return n
    }

    /**
     * How many rows the page moved up from [previous] to [next] between [top] and [bottom], or null when the two
     * cannot be matched. Among equally good answers (repeating lists) the one nearest [expected] wins.
     */
    fun shift(previous: Frame, next: Frame, top: Int, bottom: Int, expected: Int): Int? {
        val region = bottom - top
        if (region < 16) return null
        val useful = BooleanArray(next.height) { it in top until bottom && next.textured(it) }
        val minOverlap = maxOf(8, region / 8)
        val scores = FloatArray(region)
        var best = 0f
        for (d in 1..region - minOverlap) {
            var seen = 0
            var good = 0
            for (y in top until bottom - d) {
                if (!useful[y]) continue
                seen++
                if (same(previous, y + d, next, y, 6)) good++
            }
            if (seen < 6) continue
            scores[d] = good.toFloat() / seen
            if (scores[d] > best) best = scores[d]
        }
        if (best < 0.8f) return null
        return (1 until region).filter { scores[it] >= best - 0.02f }.minByOrNull { abs(it - expected) }
    }
}
