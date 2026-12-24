package com.appname.onehand.core.model

import java.io.OutputStream

/**
 * Writes an animated GIF. All frames share one palette picked from their colours, and each frame after the first
 * stores only the rectangle that changed, which keeps step-by-step drawings small.
 */
class GifWriter(private val out: OutputStream, private val width: Int, private val height: Int, samples: List<IntArray>) {
    private val palette: IntArray = medianCut(samples, 256)
    private val nearest = IntArray(32768) { -1 }
    private var previous: ByteArray? = null

    init {
        out.write("GIF89a".toByteArray())
        word(width); word(height)
        out.write(0xF7); out.write(0); out.write(0)
        for (i in 0 until 256) {
            val c = palette.getOrElse(i) { 0 }
            out.write(c shr 16 and 0xFF); out.write(c shr 8 and 0xFF); out.write(c and 0xFF)
        }
        // Play again and again.
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 11)); out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    private fun word(v: Int) { out.write(v and 0xFF); out.write(v shr 8 and 0xFF) }

    private fun index(color: Int): Int {
        val key = (color shr 9 and 0x7C00) or (color shr 6 and 0x3E0) or (color shr 3 and 0x1F)
        val known = nearest[key]
        if (known >= 0) return known
        var best = 0
        var distance = Int.MAX_VALUE
        for (i in palette.indices) {
            val p = palette[i]
            val r = (p shr 16 and 0xFF) - (color shr 16 and 0xFF)
            val g = (p shr 8 and 0xFF) - (color shr 8 and 0xFF)
            val b = (p and 0xFF) - (color and 0xFF)
            val d = r * r * 2 + g * g * 4 + b * b
            if (d < distance) { distance = d; best = i }
        }
        nearest[key] = best
        return best
    }

    /** [pixels] is one whole picture of [width] by [height]; it stays for [millis]. */
    fun frame(pixels: IntArray, millis: Int) {
        val now = ByteArray(width * height) { index(pixels[it]).toByte() }
        var l = 0
        var t = 0
        var r = width - 1
        var b = height - 1
        val before = previous
        if (before != null) {
            l = width; t = height; r = -1; b = -1
            for (y in 0 until height) for (x in 0 until width) {
                val i = y * width + x
                if (now[i] != before[i]) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
            if (r < 0) { l = 0; t = 0; r = 0; b = 0 }
        }
        previous = now
        val w = r - l + 1
        val h = b - t + 1
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x04))
        word(millis / 10)
        out.write(0); out.write(0)
        out.write(0x2C)
        word(l); word(t); word(w); word(h)
        out.write(0)
        val part = ByteArray(w * h)
        for (y in 0 until h) now.copyInto(part, y * w, (t + y) * width + l, (t + y) * width + l + w)
        compress(part)
    }

    fun finish() {
        out.write(0x3B)
        out.flush()
    }

    private fun compress(data: ByteArray) {
        val block = ByteArray(255)
        var used = 0
        var bits = 0
        var held = 0
        fun byte(v: Int) {
            block[used++] = v.toByte()
            if (used == 255) { out.write(255); out.write(block, 0, 255); used = 0 }
        }
        var size = 9
        fun code(c: Int) {
            held = held or (c shl bits)
            bits += size
            while (bits >= 8) { byte(held and 0xFF); held = held ushr 8; bits -= 8 }
        }
        out.write(8)
        val table = HashMap<Int, Int>(8192)
        var next = 258
        code(256)
        var prefix = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val k = data[i].toInt() and 0xFF
            val key = (prefix shl 8) or k
            val found = table[key]
            if (found != null) { prefix = found; continue }
            code(prefix)
            if (next < 4096) {
                if (next == (1 shl size) && size < 12) size++
                table[key] = next++
            } else {
                code(256)
                table.clear()
                next = 258
                size = 9
            }
            prefix = k
        }
        code(prefix)
        // The reader adds one more entry for that last code before it reads the end mark.
        if (next == (1 shl size) && size < 12) size++
        code(257)
        if (bits > 0) byte(held and 0xFF)
        if (used > 0) { out.write(used); out.write(block, 0, used) }
        out.write(0)
    }

    companion object {
        /** Splits the colours into [count] groups of similar ones and takes the middle of each. */
        fun medianCut(samples: List<IntArray>, count: Int): IntArray {
            val seen = HashMap<Int, Int>()
            for (frame in samples) {
                val step = (frame.size / 60_000).coerceAtLeast(1)
                var i = 0
                while (i < frame.size) { seen.merge(frame[i] and 0xF8F8F8, 1, Int::plus); i += step }
            }
            if (seen.isEmpty()) return intArrayOf(0)
            class Box(val colors: List<Map.Entry<Int, Int>>) {
                val weight = colors.sumOf { it.value }
                val spread = IntArray(3) { c ->
                    val shift = 16 - c * 8
                    colors.maxOf { it.key shr shift and 0xFF } - colors.minOf { it.key shr shift and 0xFF }
                }
                val widest = spread.indices.maxByOrNull { spread[it] } ?: 0
            }
            val boxes = mutableListOf(Box(seen.entries.toList()))
            while (boxes.size < count) {
                val box = boxes.filter { it.colors.size > 1 }.maxByOrNull { it.spread[it.widest].toLong() * it.weight } ?: break
                boxes.remove(box)
                val shift = 16 - box.widest * 8
                val sorted = box.colors.sortedBy { it.key shr shift and 0xFF }
                var half = 0
                var cut = 0
                while (cut < sorted.size - 1 && half < box.weight / 2) half += sorted[cut++].value
                cut = cut.coerceIn(1, sorted.size - 1)
                boxes.add(Box(sorted.subList(0, cut)))
                boxes.add(Box(sorted.subList(cut, sorted.size)))
            }
            return boxes.map { box ->
                var color = 0
                for (shift in intArrayOf(16, 8, 0)) {
                    val sum = box.colors.sumOf { (it.key shr shift and 0xFF).toLong() * it.value }
                    var v = (sum / box.weight).toInt()
                    // The low bits were dropped while counting; pure white must stay pure white.
                    if (v >= 0xF8) v = 0xFF
                    color = color or (v shl shift)
                }
                color
            }.toIntArray()
        }
    }
}
