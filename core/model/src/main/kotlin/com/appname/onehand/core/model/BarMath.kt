package com.appname.onehand.core.model

import kotlin.math.max
import kotlin.math.min

/** Where a swipe's bar shows: beside the finger and staying there, moving along with it, or always at one spot. */
enum class BarPlace { AT_FINGER, FOLLOW, FIXED }

/** A bar on the screen: its middle, how long and how thick, and which way it runs. All in pixels. */
data class BarBox(val cx: Float, val cy: Float, val length: Float, val thickness: Float, val horizontal: Boolean) {
    val left: Float get() = cx - (if (horizontal) length else thickness) / 2f
    val top: Float get() = cy - (if (horizontal) thickness else length) / 2f
    val right: Float get() = cx + (if (horizontal) length else thickness) / 2f
    val bottom: Float get() = cy + (if (horizontal) thickness else length) / 2f
}

object BarMath {
    private const val LENGTH_DP = 220f
    private const val THICK_DP = 22f
    private const val GAP_DP = 56f
    private const val SPACING_DP = 30f

    /** The settings that count: the handle's own when it has any, otherwise the usual ones. */
    fun effective(look: QuickSliderLook): QuickSliderLook = if (look.custom) look else QuickSliderLook()

    fun length(look: QuickSliderLook, density: Float, screen: Float): Float =
        min(LENGTH_DP * density * look.lengthPercent / 100f, screen * 0.9f)

    fun thickness(look: QuickSliderLook, density: Float): Float = THICK_DP * density * look.thicknessPercent / 100f

    /** The box of bar number [index] (0, or 1 for the second of two) for a finger at ([x], [y]). */
    fun box(
        look: QuickSliderLook, screenW: Float, screenH: Float, density: Float, rightEdge: Boolean,
        x: Float, y: Float, index: Int = 0,
    ): BarBox {
        val horizontal = look.style == SliderStyle.HORIZONTAL
        val length = length(look, density, if (horizontal) screenW else screenH)
        val thick = thickness(look, density)
        val inward = if (rightEdge) -1f else 1f
        val step = index * (thick + SPACING_DP * density)
        val gap = (if (look.edgeGapDp < 0) GAP_DP else look.edgeGapDp.toFloat()) * density
        var cx: Float
        var cy: Float
        if (look.place == BarPlace.FIXED) {
            cx = screenW * look.xPercent / 100f
            cy = screenH * look.yPercent / 100f
        } else if (horizontal) {
            cx = x
            cy = y - gap - look.shiftDp * density
        } else {
            cx = x + inward * gap
            cy = y - look.shiftDp * density
        }
        // The second bar sits further from the edge, or above the first one.
        if (horizontal) cy -= step else cx += inward * step
        val halfW = (if (horizontal) length else thick) / 2f
        val halfH = (if (horizontal) thick else length) / 2f
        cx = cx.coerceIn(halfW, max(halfW, screenW - halfW))
        cy = cy.coerceIn(halfH, max(halfH, screenH - halfH))
        return BarBox(cx, cy, length, thick, horizontal)
    }

    /** The value after the finger moved ([dx], [dy]) since the bar showed: up or right raises it. */
    fun value(start: Float, dx: Float, dy: Float, box: BarBox, speedPercent: Int): Float =
        (start + (if (box.horizontal) dx else -dy) / max(1f, box.length) * speedPercent / 100f).coerceIn(0f, 1f)
}
