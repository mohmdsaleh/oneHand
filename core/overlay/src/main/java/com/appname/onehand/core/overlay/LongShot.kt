package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import com.appname.onehand.core.actions.ActionHost
import com.appname.onehand.core.model.Stitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A screenshot longer than the screen: take a picture, scroll the page a little, take another, and keep only
 * what is new. It ends at the bottom of the page, at the size limit, or when the screen or the stop pill is touched.
 */
internal class LongShot(
    private val ui: Context,
    private val service: Context,
    private val wm: WindowManager,
    private val scope: CoroutineScope,
    private val host: ActionHost,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    /** Hides (true) or restores the app's own windows, which must not be in the picture. */
    private val hideOwn: (Boolean) -> Unit,
    private val onDone: (Bitmap) -> Unit,
) {
    private var job: Job? = null
    private var stopRequested = false
    private var pill: TextView? = null

    val isRunning: Boolean get() = job?.isActive == true

    /** [region] is the part of the screen that scrolls, chosen by the user; null takes all of it. */
    fun start(region: Rect?) {
        if (isRunning) return
        stopRequested = false
        job = scope.launch {
            val parts = ArrayList<Bitmap>()
            try {
                hideOwn(true)
                delay(350)
                capture(region, parts)
            } finally {
                removePill()
                hideOwn(false)
            }
            val joined = withContext(Dispatchers.Default) { join(parts) }
            if (joined == null) toast(R.string.long_failed) else onDone(joined)
        }
    }

    fun cancel() {
        job?.cancel()
        removePill()
    }

    private suspend fun frame(region: Rect?): Bitmap? {
        pill?.visibility = View.INVISIBLE
        delay(80)
        val shot = host.captureScreen()
        pill?.visibility = View.VISIBLE
        if (shot == null || region == null) return shot
        val l = region.left.coerceIn(0, shot.width - 1)
        val t = region.top.coerceIn(0, shot.height - 1)
        return Bitmap.createBitmap(shot, l, t, region.width().coerceIn(1, shot.width - l), region.height().coerceIn(1, shot.height - t))
    }

    private suspend fun capture(region: Rect?, parts: MutableList<Bitmap>) {
        var previous = frame(region) ?: return
        var before = withContext(Dispatchers.Default) { rows(previous) }
        val area = region ?: Rect(0, 0, previous.width, previous.height)
        val x = area.exactCenterX()
        val from = area.top + area.height() * 0.74f
        val to = area.top + area.height() * 0.36f
        val limit = minOf(MAX_HEIGHT.toLong(), MAX_PIXELS / previous.width).toInt()
        var footer = -1
        var total = previous.height
        showPill()
        for (step in 1..MAX_STEPS) {
            if (stopRequested) break
            // A false answer means the finger touched the screen while it was scrolling: that is a stop too.
            if (!host.dragScroll(x, from, to)) break
            delay(if (step == 1) 750 else 650)
            var next = frame(region) ?: break
            var now = withContext(Dispatchers.Default) { rows(next) }
            if (Stitch.unchanged(before, now)) break
            val top = Stitch.header(before, now)
            val cutFooter = if (footer >= 0) footer else Stitch.footer(before, now)
            var moved = withContext(Dispatchers.Default) { Stitch.shift(before, now, top, now.height - cutFooter, (from - to).toInt()) }
            if (moved == null) {
                // Pictures may still be loading; look once more before giving up.
                delay(900)
                next = frame(region) ?: break
                now = withContext(Dispatchers.Default) { rows(next) }
                moved = withContext(Dispatchers.Default) { Stitch.shift(before, now, top, now.height - cutFooter, (from - to).toInt()) }
            }
            if (moved == null) { toast(R.string.long_lost); break }
            val cut = previous.height - cutFooter
            if (footer < 0) {
                // The first picture without its fixed bottom bar; the bar is added back at the very end.
                footer = cutFooter
                parts.add(Bitmap.createBitmap(previous, 0, 0, previous.width, cut))
            }
            val added = minOf(moved, cut)
            parts.add(Bitmap.createBitmap(next, 0, cut - added, next.width, added))
            total += added
            previous = next
            before = now
            pill?.text = ui.getString(R.string.long_stop, step + 1)
            if (total >= limit) { toast(R.string.long_limit); break }
        }
        if (parts.isEmpty()) parts.add(previous)
        else if (footer > 0) parts.add(Bitmap.createBitmap(previous, 0, previous.height - footer, previous.width, footer))
    }

    private fun join(parts: List<Bitmap>): Bitmap? = runCatching {
        if (parts.isEmpty()) return null
        val out = Bitmap.createBitmap(parts[0].width, parts.sumOf { it.height }, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        var y = 0f
        for (p in parts) {
            canvas.drawBitmap(p, 0f, y, null)
            y += p.height
        }
        out
    }.getOrNull()

    /** Each row as a few brightness values, leaving out the edges where scroll bars and handles sit. */
    private fun rows(bitmap: Bitmap): Stitch.Frame {
        val w = bitmap.width
        val h = bitmap.height
        val left = w / 20
        val span = (w - left * 2).coerceAtLeast(BUCKETS)
        val data = IntArray(h * BUCKETS)
        val line = IntArray(w)
        for (y in 0 until h) {
            bitmap.getPixels(line, 0, w, 0, y, w, 1)
            for (k in 0 until BUCKETS) {
                var sum = 0
                var n = 0
                var x = left + span * k / BUCKETS
                val end = left + span * (k + 1) / BUCKETS
                while (x < end && x < w) {
                    val p = line[x]
                    sum += (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8
                    n++
                    x += 3
                }
                data[y * BUCKETS + k] = if (n > 0) sum / n else 0
            }
        }
        return Stitch.Frame(h, BUCKETS, data)
    }

    private fun showPill() {
        val density = ui.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val view = TextView(ui).apply {
            text = ui.getString(R.string.long_stop, 1)
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = dp(22).toFloat()
                setColor(0xEE202124.toInt())
            }
            setOnClickListener { stopRequested = true }
        }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        val p = params(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, flags).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44)
        }
        runCatching { wm.addView(view, p) }.onSuccess { pill = view }
    }

    private fun removePill() {
        val view = pill ?: return
        pill = null
        runCatching { wm.removeViewImmediate(view) }
    }

    private fun toast(res: Int) = android.widget.Toast.makeText(service, ui.getString(res), android.widget.Toast.LENGTH_LONG).show()

    private companion object {
        const val BUCKETS = 24
        const val MAX_STEPS = 40
        const val MAX_HEIGHT = 16000
        /** About 64 MB of picture, under what Android agrees to draw. */
        const val MAX_PIXELS = 16_000_000L
    }
}
