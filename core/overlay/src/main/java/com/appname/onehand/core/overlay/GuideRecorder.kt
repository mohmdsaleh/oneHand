package com.appname.onehand.core.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.ActionHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Turns what is done on the screen into the steps of a guide. A see-through layer takes each touch, takes a
 * picture with the place marked on it, then passes the same touch on to the app underneath.
 */
internal class GuideRecorder(
    private val ui: Context,
    private val service: Context,
    private val wm: WindowManager,
    private val scope: CoroutineScope,
    private val host: ActionHost,
    private val scheme: () -> ColorScheme,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val screen: () -> Pair<Int, Int>,
    private val hideOwn: (Boolean) -> Unit,
    private val onFinished: () -> Unit,
) {
    private var layer: View? = null
    private var layerParams: WindowManager.LayoutParams? = null
    private var control: View? = null
    private var busy = false
    private var taken by mutableStateOf(0)
    private var paused by mutableStateOf(false)

    val isOn: Boolean get() = layer != null

    fun toggle() = if (isOn) stop() else start()

    fun start() {
        if (isOn) return
        val gestures = service as? AccessibilityService
        if (gestures == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            Toast.makeText(service, R.string.ocr_capture_failed, Toast.LENGTH_LONG).show()
            return
        }
        if (GuideStore.load(service).full) {
            Toast.makeText(service, R.string.guide_full, Toast.LENGTH_SHORT).show()
            return
        }
        taken = 0
        paused = false
        busy = false
        var downX = 0f
        var downY = 0f
        var downAt = 0L
        val touch = View(ui)
        touch.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; downAt = e.eventTime }
                MotionEvent.ACTION_UP -> if (!busy) record(gestures, downX, downY, e.rawX, e.rawY, e.eventTime - downAt)
            }
            true
        }
        val p = params(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        val pill = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { Control() } }
        }
        lifecycle.attach(pill)
        val pillParams = params(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply {
            gravity = Gravity.TOP or Gravity.RIGHT
            x = (8 * ui.resources.displayMetrics.density).toInt()
            y = (40 * ui.resources.displayMetrics.density).toInt()
        }
        hideOwn(true)
        runCatching {
            wm.addView(touch, p)
            layer = touch
            layerParams = p
            wm.addView(pill, pillParams)
            control = pill
        }
        if (control == null) {
            remove()
            Toast.makeText(service, R.string.snip_failed, Toast.LENGTH_SHORT).show()
        } else Toast.makeText(service, R.string.record_started, Toast.LENGTH_LONG).show()
    }

    private fun passThrough(on: Boolean) {
        val v = layer ?: return
        val p = layerParams ?: return
        p.flags = if (on) p.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else p.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun record(gestures: AccessibilityService, x1: Float, y1: Float, x2: Float, y2: Float, held: Long) {
        busy = true
        scope.launch {
            try {
                val swipe = hypot(x2 - x1, y2 - y1) > 24 * ui.resources.displayMetrics.density
                val label = if (swipe) null else host.labelAt(x1.toInt(), y1.toInt())
                // Our button must not be in the picture.
                control?.visibility = View.INVISIBLE
                delay(130)
                var shot = host.captureScreen()
                if (shot == null) {
                    // The system allows only so many pictures a second.
                    delay(900)
                    shot = host.captureScreen()
                }
                control?.visibility = View.VISIBLE
                if (shot != null) {
                    val caption = caption(swipe, held, label)
                    val number = withContext(Dispatchers.IO) {
                        GuideStore.add(service, marked(shot, x1, y1, x2, y2, swipe), caption)
                    }
                    if (number > 0) taken++
                } else Toast.makeText(service, R.string.record_missed, Toast.LENGTH_SHORT).show()
                if (layer == null) return@launch
                passThrough(true)
                delay(90)
                send(gestures, x1, y1, if (swipe) x2 else x1, if (swipe) y2 else y1, if (swipe) held.coerceIn(60, 800) else if (held > 450) 700 else 60)
                delay(200)
                if (!paused) passThrough(false)
                if (GuideStore.load(service).full) stop()
            } finally {
                control?.visibility = View.VISIBLE
                busy = false
            }
        }
    }

    private fun caption(swipe: Boolean, held: Long, label: String?): String {
        val name = label?.replace('\n', ' ')?.trim()?.take(60).orEmpty()
        val verb = when {
            swipe -> R.string.record_swipe
            held > 450 -> R.string.record_hold
            else -> R.string.record_tap
        }
        return ui.getString(verb) + if (name.isEmpty()) "" else " «$name»"
    }

    private suspend fun send(gestures: AccessibilityService, x1: Float, y1: Float, x2: Float, y2: Float, duration: Long) =
        suspendCancellableCoroutine<Unit> { cont ->
            fun done() { if (cont.isActive) cont.resume(Unit) {} }
            val path = Path().apply {
                moveTo(x1.coerceAtLeast(0f), y1.coerceAtLeast(0f))
                if (x2 != x1 || y2 != y1) lineTo(x2.coerceAtLeast(0f), y2.coerceAtLeast(0f))
            }
            val sent = gestures.dispatchGesture(
                GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, duration)).build(),
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) = done()
                    override fun onCancelled(gestureDescription: GestureDescription?) = done()
                },
                null,
            )
            if (!sent) done()
        }

    /** A ring on the place touched; an arrow for a swipe. */
    private fun marked(shot: Bitmap, x1: Float, y1: Float, x2: Float, y2: Float, swipe: Boolean): Bitmap {
        val out = shot.copy(Bitmap.Config.ARGB_8888, true) ?: return shot
        val size = screen()
        val k = out.width.toFloat() / size.first.coerceAtLeast(1)
        val canvas = Canvas(out)
        val unit = out.width / 100f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ax = x1 * k
        val ay = y1 * k
        fun both(width: Float, draw: () -> Unit) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = 0xFFFFFFFF.toInt()
            paint.strokeWidth = width + unit * 0.8f
            draw()
            paint.color = 0xFFE53935.toInt()
            paint.strokeWidth = width
            draw()
        }
        if (swipe) {
            val bx = x2 * k
            val by = y2 * k
            val angle = atan2(by - ay, bx - ax)
            both(unit * 1.2f) {
                canvas.drawLine(ax, ay, bx, by, paint)
                for (side in listOf(-1, 1)) {
                    val a = angle + Math.PI.toFloat() + side * 0.5f
                    canvas.drawLine(bx, by, bx + cos(a) * unit * 5, by + sin(a) * unit * 5, paint)
                }
            }
            both(unit) { canvas.drawCircle(ax, ay, unit * 3, paint) }
        } else {
            paint.style = Paint.Style.FILL
            paint.color = 0x44E53935
            canvas.drawCircle(ax, ay, unit * 6, paint)
            both(unit) { canvas.drawCircle(ax, ay, unit * 6, paint) }
        }
        return out
    }

    fun stop() {
        if (!isOn) return
        val count = taken
        remove()
        Toast.makeText(service, ui.getString(R.string.record_done, count), Toast.LENGTH_LONG).show()
        if (count > 0) onFinished()
    }

    private fun remove() {
        val v = layer
        layer = null
        layerParams = null
        v?.let { runCatching { wm.removeViewImmediate(it) } }
        control?.let { runCatching { wm.removeViewImmediate(it) } }
        control = null
        hideOwn(false)
    }

    fun cancel() {
        if (isOn) remove()
    }

    @androidx.compose.runtime.Composable
    private fun Control() {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.errorContainer, shadowElevation = 6.dp) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (paused) "❚❚ $taken" else "● $taken", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelLarge)
                IconAct(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, R.string.record_pause, size = 38) {
                    paused = !paused
                    passThrough(paused)
                }
                IconAct(Icons.Rounded.Stop, R.string.record_stop, size = 38) { stop() }
            }
        }
    }
}
