package com.appname.onehand.core.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Makes a highlighter follow the words it is swiped over. */
object TextSnap {
    /** [lines] are the boxes of the words of each line; the result is one box per line the [stroke] ran along. */
    fun boxes(lines: List<List<SelBox>>, stroke: List<Pt>): List<SelBox> {
        if (stroke.isEmpty()) return emptyList()
        // Points between the samples of a quick swipe count too.
        val path = ArrayList<Pt>()
        path.add(stroke.first())
        stroke.zipWithNext().forEach { (a, b) ->
            val steps = (hypot(b.x - a.x, b.y - a.y) / 4f).toInt().coerceIn(1, 400)
            for (i in 1..steps) path.add(Pt(a.x + (b.x - a.x) * i / steps, a.y + (b.y - a.y) * i / steps))
        }
        return lines.mapNotNull { words ->
            if (words.isEmpty()) return@mapNotNull null
            val top = words.minOf { it.t }
            val bottom = words.maxOf { it.b }
            val slack = (bottom - top) * 0.15f
            val on = path.filter { it.y >= top - slack && it.y <= bottom + slack }
            if (on.isEmpty()) return@mapNotNull null
            val left = on.minOf { it.x }
            val right = on.maxOf { it.x }
            val touched = words.filter { it.r >= left && it.l <= right }
            if (touched.isEmpty()) null
            else SelBox(touched.minOf { it.l }, touched.minOf { it.t }, touched.maxOf { it.r }, touched.maxOf { it.b })
        }
    }
}

/** Colours read from a picture, to cover something so that it does not show. Pixels are ARGB. */
object ColorSample {
    private fun channel(pixels: IntArray, shift: Int): Int {
        val values = IntArray(pixels.size) { pixels[it] shr shift and 0xFF }
        values.sort()
        return values[values.size / 2]
    }

    /** The usual colour of [pixels] (the median, so a few strays do not matter). */
    fun usual(pixels: IntArray): Int =
        if (pixels.isEmpty()) -1
        else (0xFF shl 24) or (channel(pixels, 16) shl 16) or (channel(pixels, 8) shl 8) or channel(pixels, 0)

    private fun far(a: Int, b: Int) =
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) + abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) + abs((a and 0xFF) - (b and 0xFF))

    /** The colour the words are written in: what differs most from the [background]. */
    fun ink(pixels: IntArray, background: Int): Int {
        val most = pixels.maxOfOrNull { far(it, background) } ?: 0
        if (most < 40) {
            // Nothing stands out: black or white, whichever can be read.
            val light = (background shr 16 and 0xFF) * 3 + (background shr 8 and 0xFF) * 6 + (background and 0xFF)
            return if (light > 1280) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        // Edges of letters are blends; only the strongest pixels give the true colour.
        return usual(pixels.filter { far(it, background) >= most * 3 / 4 }.toIntArray())
    }
}

/** Fills a box from the pixels around it, which hides things well on plain and softly shaded backgrounds. */
object Inpaint {
    /** [pixels] is a [w] by [h] area whose one-pixel rim is kept; everything inside is made up from the rim. */
    fun fill(pixels: IntArray, w: Int, h: Int): IntArray {
        if (w < 3 || h < 3) return pixels.copyOf()
        val out = pixels.copyOf()
        for (y in 1 until h - 1) {
            val left = pixels[y * w]
            val right = pixels[y * w + w - 1]
            val v = y / (h - 1f)
            for (x in 1 until w - 1) {
                val top = pixels[x]
                val bottom = pixels[(h - 1) * w + x]
                val u = x / (w - 1f)
                // The nearer pair of sides counts for more.
                val across = 1f / ((w - 1f) * (w - 1f))
                val down = 1f / ((h - 1f) * (h - 1f))
                var color = 0xFF shl 24
                for (shift in intArrayOf(16, 8, 0)) {
                    val a = (left shr shift and 0xFF) * (1 - u) + (right shr shift and 0xFF) * u
                    val b = (top shr shift and 0xFF) * (1 - v) + (bottom shr shift and 0xFF) * v
                    color = color or (((a * across + b * down) / (across + down)).roundToInt().coerceIn(0, 255) shl shift)
                }
                out[y * w + x] = color
            }
        }
        return out
    }
}

/** What a measuring line says: the value typed on it, or its length in the unit of a line that has one. */
object Calibration {
    private val number = Regex("^\\s*([0-9]+(?:[.,٫][0-9]+)?)\\s*(.*)$")

    private fun latin(text: String) = text.map { c ->
        when (c) {
            in '٠'..'٩' -> '0' + (c - '٠')
            in '۰'..'۹' -> '0' + (c - '۰')
            else -> c
        }
    }.joinToString("")

    /** "20 cm" is 20 and "cm"; null when the text does not start with a number above zero. */
    fun parse(text: String): Pair<Float, String>? {
        val found = number.find(latin(text)) ?: return null
        val value = found.groupValues[1].replace(',', '.').replace('٫', '.').toFloatOrNull() ?: return null
        return if (value > 0f) value to found.groupValues[2].trim() else null
    }

    /** [reference] is the length in pixels of the line that was given a value, and that value. */
    fun label(length: Float, reference: Pair<Float, Pair<Float, String>>?): String {
        if (reference == null || reference.first <= 0f) return "${length.roundToInt()} px"
        val (pixels, known) = reference
        val value = length * known.first / pixels
        val tenths = (value * 10).roundToInt()
        val shown = if (tenths % 10 == 0 || value >= 100f) value.roundToInt().toString() else "${tenths / 10}.${tenths % 10}"
        return if (known.second.isEmpty()) shown else "$shown ${known.second}"
    }
}

/** The look around a picture that is about to be shared. */
data class FrameStyle(val background: Int = 0, val padding: Int = 1, val round: Boolean = true, val shadow: Boolean = true, val phone: Boolean = false) {
    companion object {
        /** Pairs of gradient colours; both zero means see-through. */
        val backgrounds: List<Pair<Int, Int>> = listOf(
            0xFF7F7FD5.toInt() to 0xFF86E3CE.toInt(),
            0xFFFF9A8B.toInt() to 0xFFFF6A88.toInt(),
            0xFF30CFD0.toInt() to 0xFF330867.toInt(),
            0xFFF6D365.toInt() to 0xFFFDA085.toInt(),
            0xFF232526.toInt() to 0xFF414345.toInt(),
            0xFFFFFFFF.toInt() to 0xFFFFFFFF.toInt(),
            0 to 0,
        )
    }
}

enum class Corner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, CENTER }

object Placement {
    /** Where the left top of a [boxW] by [boxH] box goes inside a [w] by [h] picture. */
    fun corner(w: Float, h: Float, boxW: Float, boxH: Float, corner: Corner, margin: Float): Pt {
        val left = margin
        val right = max(margin, w - boxW - margin)
        val top = margin
        val bottom = max(margin, h - boxH - margin)
        return when (corner) {
            Corner.TOP_LEFT -> Pt(left, top)
            Corner.TOP_RIGHT -> Pt(right, top)
            Corner.BOTTOM_LEFT -> Pt(left, bottom)
            Corner.BOTTOM_RIGHT -> Pt(right, bottom)
            Corner.CENTER -> Pt((w - boxW) / 2f, (h - boxH) / 2f)
        }
    }

    /** One mark moved one place up (+1) or down (-1) in the pile. */
    fun <T> step(all: List<T>, index: Int, by: Int): List<T> {
        val to = min(all.lastIndex, max(0, index + by))
        if (index !in all.indices || to == index) return all
        return all.toMutableList().also { it.add(to, it.removeAt(index)) }
    }
}
