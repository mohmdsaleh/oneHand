package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import com.appname.onehand.core.model.BarBox
import com.appname.onehand.core.model.BarMath
import com.appname.onehand.core.model.BarPlace
import com.appname.onehand.core.model.QuickSliderLook
import com.appname.onehand.core.model.SwipeSector
import com.appname.onehand.core.model.SwipeSectors
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

internal class BarColors(val fill: Int, val back: Int, val text: Int)

private fun Paint.pill(canvas: Canvas, r: RectF, color: Int) {
    this.style = Paint.Style.FILL
    this.color = color
    val radius = kotlin.math.min(r.width(), r.height()) / 2f
    canvas.drawRoundRect(r, radius, radius, this)
}

/** Draws the bar (or two) of a swipe, and the big number that says where it stands. */
internal open class BarView(context: Context, var colors: BarColors) : View(context) {
    class Bar(var box: BarBox, val label: String, var value: Float)

    var bars: List<Bar> = emptyList()
    var active = 0
    var showPercent = true
    /** Where the finger is, when the number should follow it; null puts the number by the bar. */
    var finger: Pair<Float, Float>? = null
    protected val d = resources.displayMetrics.density
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val at = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        // Positions are given for the whole screen; the window may start lower.
        getLocationOnScreen(at)
        canvas.save()
        canvas.translate(-at[0].toFloat(), -at[1].toFloat())
        bars.forEachIndexed { i, bar -> draw(canvas, bar, i == active) }
        val bar = bars.getOrNull(active)
        if (showPercent && bar != null) number(canvas, bar)
        canvas.restore()
    }

    private fun draw(canvas: Canvas, bar: Bar, on: Boolean) {
        val b = bar.box
        val whole = RectF(b.left, b.top, b.right, b.bottom)
        val rim = 5 * d
        paint.pill(canvas, RectF(whole).apply { inset(-rim, -rim) }, colors.back)
        paint.pill(canvas, whole, (colors.text and 0x00FFFFFF) or 0x2A000000)
        val filled = if (b.horizontal) RectF(b.left, b.top, b.left + b.length * bar.value, b.bottom)
        else RectF(b.left, b.bottom - b.length * bar.value, b.right, b.bottom)
        canvas.save()
        val radius = b.thickness / 2f
        canvas.clipPath(android.graphics.Path().apply { addRoundRect(whole, radius, radius, android.graphics.Path.Direction.CW) })
        paint.style = Paint.Style.FILL
        paint.color = if (on) colors.fill else (colors.fill and 0x00FFFFFF) or 0x80000000.toInt()
        canvas.drawRect(filled, paint)
        canvas.restore()
        paint.color = colors.text
        paint.textSize = 12 * d
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT
        paint.setShadowLayer(3 * d, 0f, 0f, colors.back)
        canvas.drawText(bar.label, b.cx, if (b.bottom + 22 * d < height) b.bottom + 18 * d else b.top - 12 * d, paint)
        paint.clearShadowLayer()
    }

    private fun number(canvas: Canvas, bar: Bar) {
        val text = "${(bar.value * 100).roundToInt()}%"
        paint.textSize = 30 * d
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        val w = paint.measureText(text) + 32 * d
        val h = 52 * d
        val near = finger
        // Above the finger, where the hand doesn't cover it.
        var x = near?.first ?: bar.box.cx
        var y = if (near != null) near.second - 110 * d else bar.box.top - 46 * d
        val screenW = resources.displayMetrics.widthPixels.toFloat()
        x = x.coerceIn(w / 2f + 4 * d, max(w / 2f + 4 * d, screenW - w / 2f - 4 * d))
        y = y.coerceAtLeast(h)
        paint.pill(canvas, RectF(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f), colors.back)
        paint.color = colors.text
        canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}

private class Button(val label: String, val box: RectF = RectF()) {
    fun draw(canvas: Canvas, paint: Paint, colors: BarColors, cx: Float, cy: Float, d: Float) {
        paint.textSize = 16 * d
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        val w = paint.measureText(label) + 44 * d
        box.set(cx - w / 2f, cy - 22 * d, cx + w / 2f, cy + 22 * d)
        paint.pill(canvas, box, colors.fill)
        paint.color = colors.back or 0xFF000000.toInt()
        canvas.drawText(label, cx, cy - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}

/**
 * The bar placed and sized by hand: drag it to move it, drag the round knob for its length and the square one for
 * its thickness. Saving pins it where it was left.
 */
internal class BarEditView(
    context: Context,
    colors: BarColors,
    private var look: QuickSliderLook,
    private val label: String,
    private val screenW: Float,
    private val screenH: Float,
    saveText: String,
    cancelText: String,
    private val help: String,
    private val onSave: (QuickSliderLook) -> Unit,
    private val onCancel: () -> Unit,
) : BarView(context, colors) {
    private val save = Button(saveText)
    private val cancel = Button(cancelText)
    private var holding = 0
    /** Where on the bar it was taken hold of, so it doesn't jump and slow drags aren't lost to rounding. */
    private var grabX = 0f
    private var grabY = 0f
    private var box = BarMath.box(look, screenW, screenH, resources.displayMetrics.density, true, screenW * 0.85f, screenH / 2f)

    init {
        look = look.copy(
            custom = true, place = BarPlace.FIXED,
            xPercent = (box.cx / screenW * 100).roundToInt(), yPercent = (box.cy / screenH * 100).roundToInt(),
        )
        showPercent = false
        rebuild()
    }

    private fun rebuild() {
        box = BarMath.box(look, screenW, screenH, d, true, 0f, 0f)
        bars = listOf(Bar(box, label, 0.6f))
        invalidate()
    }

    private fun lengthKnob() = if (box.horizontal) box.right + 26 * d to box.cy else box.cx to box.top - 26 * d
    private fun thickKnob() = if (box.horizontal) box.cx to box.top - 26 * d else box.left - 30 * d to box.cy

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0x88000000.toInt())
        super.onDraw(canvas)
        val at = IntArray(2).also { getLocationOnScreen(it) }
        canvas.save()
        canvas.translate(-at[0].toFloat(), -at[1].toFloat())
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        lengthKnob().let { canvas.drawCircle(it.first, it.second, 13 * d, paint) }
        thickKnob().let { canvas.drawRect(it.first - 11 * d, it.second - 11 * d, it.first + 11 * d, it.second + 11 * d, paint) }
        paint.textSize = 14 * d
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT
        canvas.drawText(help, screenW / 2f, 70 * d, paint)
        canvas.restore()
        canvas.save()
        canvas.translate(-at[0].toFloat(), -at[1].toFloat())
        save.draw(canvas, paint, colors, screenW / 2f - 70 * d, 110 * d, d)
        cancel.draw(canvas, paint, colors, screenW / 2f + 70 * d, 110 * d, d)
        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.rawX
        val y = e.rawY
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                fun near(p: Pair<Float, Float>) = hypot(x - p.first, y - p.second) < 30 * d
                holding = when {
                    save.box.contains(x, y) -> 4
                    cancel.box.contains(x, y) -> 5
                    near(lengthKnob()) -> 2
                    near(thickKnob()) -> 3
                    x in (box.left - 24 * d)..(box.right + 24 * d) && y in (box.top - 24 * d)..(box.bottom + 24 * d) -> 1
                    else -> 0
                }
                grabX = x - box.cx
                grabY = y - box.cy
            }
            MotionEvent.ACTION_MOVE -> {
                when (holding) {
                    1 -> look = look.copy(
                        xPercent = ((x - grabX) / screenW * 100).roundToInt().coerceIn(0, 100),
                        yPercent = ((y - grabY) / screenH * 100).roundToInt().coerceIn(0, 100),
                    )
                    2, 3 -> {
                        // Both knobs grow from the middle, so the finger's distance from it is half the size.
                        val along = if (box.horizontal == (holding == 2)) kotlin.math.abs(x - box.cx) else kotlin.math.abs(y - box.cy)
                        look = if (holding == 2) {
                            look.copy(lengthPercent = ((along - 26 * d) * 2 / (220 * d) * 100).roundToInt().coerceIn(20, 400))
                        } else {
                            look.copy(thicknessPercent = ((along - (if (box.horizontal) 26 else 30) * d) * 2 / (22 * d) * 100 + 100).roundToInt().coerceIn(40, 300))
                        }
                    }
                    else -> return true
                }
                rebuild()
            }
            MotionEvent.ACTION_UP -> {
                if (holding == 4 && save.box.contains(x, y)) onSave(look)
                if (holding == 5 && cancel.box.contains(x, y)) onCancel()
                holding = 0
                return true
            }
        }
        return true
    }
}

/** A practice screen: draws the sectors over whatever is showing and says what a swipe would do, without doing it. */
internal class SectorTryView(
    context: Context,
    private val colors: BarColors,
    private val sectors: List<SwipeSector>,
    private val names: List<String>,
    private val longNames: List<String?>,
    private val rightEdge: Boolean,
    private val homeY: Float,
    private val screenW: Float,
    private val needPx: Float,
    private val longPx: Float,
    private val idle: String,
    private val outside: String,
    private val short: String,
    closeText: String,
    private val onClose: () -> Unit,
) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val close = Button(closeText)
    private val tints = intArrayOf(0x4F8CFF, 0x2EC4A0, 0xFFB020, 0xE5547A, 0x9B6CFF, 0x6C7A89)
    private var down: Pair<Float, Float>? = null
    private var now: Pair<Float, Float>? = null

    override fun onDraw(canvas: Canvas) {
        val at = IntArray(2).also { getLocationOnScreen(it) }
        canvas.drawColor(0x99000000.toInt())
        canvas.save()
        canvas.translate(-at[0].toFloat(), -at[1].toFloat())
        val origin = down ?: ((if (rightEdge) screenW else 0f) to homeY)
        val finger = now
        val inward = finger?.let { if (rightEdge) origin.first - it.first else it.first - origin.first } ?: 0f
        val angle = finger?.let { SwipeSectors.angleDeg(max(0f, inward), origin.second - it.second) }
        val current = if (angle != null && inward > 10 * d) SwipeSectors.find(sectors, angle)?.let { sectors.indexOf(it) } ?: -1 else -1
        val reach = max(needPx * 1.6f, 90 * d)
        val oval = RectF(origin.first - reach, origin.second - reach, origin.first + reach, origin.second + reach)
        sectors.forEachIndexed { i, s ->
            paint.style = Paint.Style.FILL
            paint.color = tints[i % tints.size] or (if (i == current) 0xCC000000.toInt() else 0x55000000)
            // Angles grow up the edge; the canvas turns the other way, and the left side is a mirror.
            val start = if (rightEdge) 180f + s.fromDeg else -s.toDeg.toFloat()
            canvas.drawArc(oval, start, (s.toDeg - s.fromDeg).toFloat(), true, paint)
            val mid = Math.toRadians(((s.fromDeg + s.toDeg) / 2f).toDouble())
            val r = reach * 0.72f
            paint.color = 0xFFFFFFFF.toInt()
            paint.textSize = 16 * d
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("${i + 1}", origin.first + (if (rightEdge) -1 else 1) * (cos(mid) * r).toFloat(), origin.second - (sin(mid) * r).toFloat() + 6 * d, paint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2 * d
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawCircle(origin.first, origin.second, needPx, paint)
        if (longNames.any { it != null }) {
            paint.color = 0xFFFFB020.toInt()
            canvas.drawCircle(origin.first, origin.second, longPx, paint)
        }
        if (finger != null) {
            paint.color = 0xFFFFFFFF.toInt()
            canvas.drawLine(origin.first, origin.second, finger.first, finger.second, paint)
            paint.style = Paint.Style.FILL
            canvas.drawCircle(finger.first, finger.second, 10 * d, paint)
        }

        val lines = if (finger == null) listOf(idle) else {
            val percent = (inward / screenW * 100).roundToInt().coerceAtLeast(0)
            val what = when {
                current < 0 -> outside
                inward < needPx -> "${current + 1}: ${names[current]} ($short)"
                inward >= longPx && longNames[current] != null -> "${current + 1}: ${longNames[current]}"
                else -> "${current + 1}: ${names[current]}"
            }
            listOf(what, "${(angle ?: 0f).roundToInt()}°   $percent% / ${(needPx / screenW * 100).roundToInt()}%")
        }
        paint.style = Paint.Style.FILL
        paint.textSize = 17 * d
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        val w = lines.maxOf { paint.measureText(it) } + 32 * d
        paint.pill(canvas, RectF(screenW / 2f - w / 2f, 60 * d, screenW / 2f + w / 2f, 60 * d + (lines.size * 26 + 16) * d), colors.back)
        paint.color = colors.text
        lines.forEachIndexed { i, line -> canvas.drawText(line, screenW / 2f, 60 * d + (28 + i * 26) * d, paint) }
        paint.typeface = Typeface.DEFAULT
        close.draw(canvas, paint, colors, screenW / 2f, 160 * d, d)
        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (close.box.contains(e.rawX, e.rawY)) {
                    onClose()
                    return true
                }
                down = e.rawX to e.rawY
                now = down
            }
            MotionEvent.ACTION_MOVE -> if (down != null) now = e.rawX to e.rawY
        }
        invalidate()
        return true
    }
}
