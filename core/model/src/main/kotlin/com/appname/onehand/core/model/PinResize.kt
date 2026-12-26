package com.appname.onehand.core.model

import kotlin.math.abs

/** Sizing a pinned picture by pulling one of its edges or corners. Its shape never changes. */
object PinResize {
    data class Edges(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
        val any: Boolean get() = left || top || right || bottom
    }

    /** The edges within [reach] of the point, never more than a quarter of the side, so the middle still moves it. */
    fun edges(x: Float, y: Float, width: Float, height: Float, reach: Float): Edges {
        val rx = minOf(reach, width / 4f)
        val ry = minOf(reach, height / 4f)
        return Edges(left = x < rx, top = y < ry, right = x > width - rx, bottom = y > height - ry)
    }

    /** The new width after the held edges moved by [dx], [dy]; [aspect] is height over width. */
    fun width(start: Float, aspect: Float, edges: Edges, dx: Float, dy: Float): Float {
        val byX = if (edges.right) dx else if (edges.left) -dx else 0f
        val byY = if (edges.bottom) dy / aspect else if (edges.top) -dy / aspect else 0f
        return start + if (abs(byX) >= abs(byY)) byX else byY
    }
}
