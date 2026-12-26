package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager

/** Takes a color from anywhere on the screen: a frozen picture of it, with a magnifier under the finger or mouse. */
internal class ColorDropper(
    private val ui: Context,
    private val wm: WindowManager,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val screen: () -> Pair<Int, Int>,
) {
    private var view: View? = null
    private var done: ((Int?) -> Unit)? = null

    fun show(shot: Bitmap, onDone: (Int?) -> Unit) {
        close(null)
        done = onDone
        val picker = Picker(shot)
        val p = params(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        if (runCatching { wm.addView(picker, p) }.isFailure) { done = null; onDone(null); return }
        view = picker
    }

    fun close(color: Int?) {
        val old = view ?: return
        view = null
        runCatching { wm.removeViewImmediate(old) }
        done?.invoke(color)
        done = null
    }

    private inner class Picker(private val shot: Bitmap) : View(ui) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val at = IntArray(2)
        private var x = -1f
        private var y = -1f

        init {
            isFocusable = true
        }

        private fun colorAt(px: Float, py: Float): Int {
            val (w, h) = screen()
            val bx = (px * shot.width / w).toInt().coerceIn(0, shot.width - 1)
            val by = (py * shot.height / h).toInt().coerceIn(0, shot.height - 1)
            return shot.getPixel(bx, by) or (0xFF shl 24)
        }

        private fun aim(e: MotionEvent) {
            x = e.rawX
            y = e.rawY
            invalidate()
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_CANCEL) return true
            // The other mouse button gives up.
            if (e.buttonState and MotionEvent.BUTTON_SECONDARY != 0) { close(null); return true }
            aim(e)
            if (e.actionMasked == MotionEvent.ACTION_UP) close(colorAt(x, y))
            return true
        }

        override fun onHoverEvent(e: MotionEvent): Boolean {
            aim(e)
            return true
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                if (event.action == KeyEvent.ACTION_UP) close(null)
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            val (w, h) = screen()
            getLocationOnScreen(at)
            canvas.save()
            canvas.translate(-at[0].toFloat(), -at[1].toFloat())
            paint.style = Paint.Style.FILL
            paint.color = -1
            canvas.drawBitmap(shot, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint)
            val d = resources.displayMetrics.density
            if (x >= 0f) {
                val r = 62 * d
                val cx = x.coerceIn(r, w - r)
                val cy = if (y > r * 2.4f) y - r * 1.5f else y + r * 1.5f
                canvas.save()
                canvas.clipPath(Path().apply { addCircle(cx, cy, r, Path.Direction.CW) })
                canvas.drawColor(0xFF000000.toInt())
                canvas.translate(cx, cy)
                canvas.scale(8f, 8f)
                canvas.translate(-x, -y)
                paint.isFilterBitmap = false
                canvas.drawBitmap(shot, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint)
                paint.isFilterBitmap = true
                canvas.restore()
                val color = colorAt(x, y)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 14 * d
                paint.color = color
                canvas.drawCircle(cx, cy, r, paint)
                paint.strokeWidth = 2 * d
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(cx, cy, r + 8 * d, paint)
                canvas.drawRect(cx - 5 * d, cy - 5 * d, cx + 5 * d, cy + 5 * d, paint)
                paint.style = Paint.Style.FILL
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = 14 * d
                paint.setShadowLayer(4 * d, 0f, 0f, 0xFF000000.toInt())
                canvas.drawText("#%06X".format(color and 0xFFFFFF), cx, cy + r + 26 * d, paint)
                paint.clearShadowLayer()
            }
            canvas.restore()
        }
    }
}
