package com.appname.onehand.core.model

import kotlin.math.abs

/** Makes the sides of the selection box stick to the sides of things on screen that are close by. */
object EdgeSnap {
    /**
     * [box] with the sides that [g] is moving pulled onto a side of one of [targets], or onto the screen's edge,
     * when it is within [near]. NONE stands for a box being drawn: all four sides may stick.
     */
    fun snap(box: SelBox, g: BoxGrab, targets: List<SelBox>, near: Float, w: Float, h: Float): SelBox {
        // Only things next to the box count: a picture far below must not catch its left side.
        val across = mutableListOf(0f, w)
        val down = mutableListOf(0f, h)
        for (t in targets) {
            if (t.b >= box.t - near && t.t <= box.b + near) { across.add(t.l); across.add(t.r) }
            if (t.r >= box.l - near && t.l <= box.r + near) { down.add(t.t); down.add(t.b) }
        }
        fun pull(value: Float, lines: List<Float>): Float? =
            lines.minByOrNull { abs(it - value) }?.takeIf { abs(it - value) <= near }

        if (g == BoxGrab.MOVE) {
            // The box keeps its size: it shifts by whichever side is closest to something.
            fun shift(a: Float, b: Float, lines: List<Float>): Float =
                listOfNotNull(pull(a, lines)?.minus(a), pull(b, lines)?.minus(b)).minByOrNull { abs(it) } ?: 0f
            val dx = shift(box.l, box.r, across).coerceIn(-box.l, w - box.r)
            val dy = shift(box.t, box.b, down).coerceIn(-box.t, h - box.b)
            return SelBox(box.l + dx, box.t + dy, box.r + dx, box.b + dy)
        }
        val all = g == BoxGrab.NONE
        var l = if (all || g == BoxGrab.L || g == BoxGrab.TL || g == BoxGrab.BL) pull(box.l, across) ?: box.l else box.l
        var r = if (all || g == BoxGrab.R || g == BoxGrab.TR || g == BoxGrab.BR) pull(box.r, across) ?: box.r else box.r
        var t = if (all || g == BoxGrab.T || g == BoxGrab.TL || g == BoxGrab.TR) pull(box.t, down) ?: box.t else box.t
        var b = if (all || g == BoxGrab.B || g == BoxGrab.BL || g == BoxGrab.BR) pull(box.b, down) ?: box.b else box.b
        // Never let two sides meet on the same line.
        if (r - l < near) { l = box.l; r = box.r }
        if (b - t < near) { t = box.t; b = box.b }
        return SelBox(l, t, r, b)
    }
}
