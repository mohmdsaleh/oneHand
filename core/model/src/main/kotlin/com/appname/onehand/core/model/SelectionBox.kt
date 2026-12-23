package com.appname.onehand.core.model

/** A box drawn on the screen picture, in pixels. */
data class SelBox(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w: Float get() = r - l
    val h: Float get() = b - t
}

/** Which part of the box the finger took hold of. */
enum class BoxGrab { NONE, MOVE, L, T, R, B, TL, TR, BL, BR }

/** Moving and resizing the box with one finger: drag a corner or an edge to resize, the inside to move it. */
object SelectionBox {
    fun grab(box: SelBox, x: Float, y: Float, slop: Float): BoxGrab {
        val nl = kotlin.math.abs(x - box.l) <= slop
        val nr = kotlin.math.abs(x - box.r) <= slop
        val nt = kotlin.math.abs(y - box.t) <= slop
        val nb = kotlin.math.abs(y - box.b) <= slop
        val inX = x >= box.l - slop && x <= box.r + slop
        val inY = y >= box.t - slop && y <= box.b + slop
        return when {
            nl && nt -> BoxGrab.TL
            nr && nt -> BoxGrab.TR
            nl && nb -> BoxGrab.BL
            nr && nb -> BoxGrab.BR
            nl && inY -> BoxGrab.L
            nr && inY -> BoxGrab.R
            nt && inX -> BoxGrab.T
            nb && inX -> BoxGrab.B
            x > box.l && x < box.r && y > box.t && y < box.b -> BoxGrab.MOVE
            else -> BoxGrab.NONE
        }
    }

    /**
     * The point of the box that [g] is holding, for the magnifier: a corner, or the spot on an edge beside the
     * finger at ([x], [y]). Null when the whole box is being moved or nothing is held.
     */
    fun held(box: SelBox, g: BoxGrab, x: Float, y: Float): Pair<Float, Float>? = when (g) {
        BoxGrab.TL -> box.l to box.t
        BoxGrab.TR -> box.r to box.t
        BoxGrab.BL -> box.l to box.b
        BoxGrab.BR -> box.r to box.b
        BoxGrab.L -> box.l to y.coerceIn(box.t, box.b)
        BoxGrab.R -> box.r to y.coerceIn(box.t, box.b)
        BoxGrab.T -> x.coerceIn(box.l, box.r) to box.t
        BoxGrab.B -> x.coerceIn(box.l, box.r) to box.b
        BoxGrab.MOVE, BoxGrab.NONE -> null
    }

    /** The box after the finger moved by ([dx], [dy]); it stays inside a [w] by [h] picture and never gets smaller than [min]. */
    fun drag(box: SelBox, g: BoxGrab, dx: Float, dy: Float, w: Float, h: Float, min: Float): SelBox {
        if (g == BoxGrab.NONE) return box
        if (g == BoxGrab.MOVE) {
            val mx = dx.coerceIn(-box.l, w - box.r)
            val my = dy.coerceIn(-box.t, h - box.b)
            return SelBox(box.l + mx, box.t + my, box.r + mx, box.b + my)
        }
        var l = box.l; var t = box.t; var r = box.r; var b = box.b
        if (g == BoxGrab.L || g == BoxGrab.TL || g == BoxGrab.BL) l = (l + dx).coerceIn(0f, r - min)
        if (g == BoxGrab.R || g == BoxGrab.TR || g == BoxGrab.BR) r = (r + dx).coerceIn(l + min, w)
        if (g == BoxGrab.T || g == BoxGrab.TL || g == BoxGrab.TR) t = (t + dy).coerceIn(0f, b - min)
        if (g == BoxGrab.B || g == BoxGrab.BL || g == BoxGrab.BR) b = (b + dy).coerceIn(t + min, h)
        return SelBox(l, t, r, b)
    }
}
