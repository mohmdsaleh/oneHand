package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.View

/**
 * The mouse pointer. It fills a window that lets every touch through and draws an arrow whose tip is
 * at ([x], [y]). The system draws no pointer for injected mouse events, so this stands in for it.
 */
class CursorView(
    context: Context,
    private val sizePx: Float,
    private val accent: Int,
    private val shape: com.appname.onehand.core.model.CursorShape = com.appname.onehand.core.model.CursorShape.ARROW,
    /** A fading line of dots behind the pointer, so it is easier to follow on a big screen. */
    private val trail: Boolean = false,
) : View(context) {
    private val trailX = FloatArray(TRAIL)
    private val trailY = FloatArray(TRAIL)
    private var trailCount = 0

    var tipX = 0f
        private set
    var tipY = 0f
        private set

    /** True while a button is held; the arrow shrinks and takes the accent color. */
    var isDown = false
        set(value) {
            if (field != value) {
                field = value
                invalidate(bounds())
            }
        }

    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.BLACK
        strokeWidth = 1.6f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x55000000
    }
    private val arrow = Path()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        // Tip at the origin, the way a pointer points: up and to the left.
        val pts = floatArrayOf(0f, 0f, 0f, 0.86f, 0.2f, 0.68f, 0.34f, 1.0f, 0.5f, 0.93f, 0.36f, 0.62f, 0.64f, 0.62f)
        arrow.moveTo(pts[0] * sizePx, pts[1] * sizePx)
        for (i in 2 until pts.size step 2) arrow.lineTo(pts[i] * sizePx, pts[i + 1] * sizePx)
        arrow.close()
    }

    private fun bounds(): Rect {
        if (shape != com.appname.onehand.core.model.CursorShape.ARROW) {
            val r = (sizePx * 0.6f + 6 * density).toInt()
            return Rect((tipX - r).toInt(), (tipY - r).toInt(), (tipX + r).toInt(), (tipY + r).toInt())
        }
        val pad = (4 * density).toInt()
        return Rect(
            (tipX - pad).toInt(), (tipY - pad).toInt(),
            (tipX + sizePx * 0.7f + pad * 2).toInt(), (tipY + sizePx * 1.05f + pad * 2).toInt(),
        )
    }

    /** Moves the tip to ([nx],[ny]) in this view's pixels, redrawing only the two small areas. */
    fun moveTo(nx: Float, ny: Float) {
        val old = bounds()
        if (trail) {
            System.arraycopy(trailX, 0, trailX, 1, TRAIL - 1)
            System.arraycopy(trailY, 0, trailY, 1, TRAIL - 1)
            trailX[0] = tipX; trailY[0] = tipY
            trailCount = (trailCount + 1).coerceAtMost(TRAIL)
        }
        tipX = nx
        tipY = ny
        if (trail) { invalidate(); return }
        old.union(bounds())
        invalidate(old)
    }

    override fun onDraw(canvas: Canvas) {
        if (trail) {
            fill.color = accent
            for (i in 0 until trailCount) {
                fill.alpha = (150 * (1f - i / TRAIL.toFloat())).toInt().coerceIn(0, 255)
                canvas.drawCircle(trailX[i], trailY[i], sizePx * 0.18f * (1f - i / (TRAIL * 1.4f)), fill)
            }
            fill.alpha = 255
        }
        if (shape != com.appname.onehand.core.model.CursorShape.ARROW) { drawSymbol(canvas); return }
        val scale = if (isDown) 0.92f else 1f
        canvas.save()
        canvas.translate(tipX + 1.5f * density, tipY + 2f * density)
        canvas.scale(scale, scale)
        canvas.drawPath(arrow, shadow)
        canvas.restore()
        canvas.save()
        canvas.translate(tipX, tipY)
        canvas.scale(scale, scale)
        fill.color = if (isDown) accent else Color.WHITE
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, outline)
        canvas.restore()
    }

    /** Dot, ring and crosshair: the pointer's hot spot is the center. */
    private fun drawSymbol(canvas: Canvas) {
        val r = sizePx * (if (isDown) 0.3f else 0.38f)
        val dark = Paint(outline).apply { strokeWidth = 4.2f * density }
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = if (isDown) accent else Color.WHITE; strokeWidth = 2.4f * density; strokeCap = Paint.Cap.ROUND
        }
        when (shape) {
            com.appname.onehand.core.model.CursorShape.DOT -> {
                fill.color = if (isDown) accent else Color.WHITE
                canvas.drawCircle(tipX, tipY, r * 0.7f, fill)
                canvas.drawCircle(tipX, tipY, r * 0.7f, outline)
            }
            com.appname.onehand.core.model.CursorShape.RING -> {
                canvas.drawCircle(tipX, tipY, r, dark)
                canvas.drawCircle(tipX, tipY, r, light)
                fill.color = if (isDown) accent else Color.WHITE
                canvas.drawCircle(tipX, tipY, 2f * density, fill)
            }
            else -> {
                for (p in listOf(dark, light)) {
                    canvas.drawLine(tipX - r, tipY, tipX + r, tipY, p)
                    canvas.drawLine(tipX, tipY - r, tipX, tipY + r, p)
                }
            }
        }
    }

    private companion object { const val TRAIL = 9 }
}
