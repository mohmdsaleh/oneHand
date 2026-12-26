package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import com.appname.onehand.core.model.PeekState
import com.appname.onehand.core.model.PeekZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * What a finger can do with an app of the recent list: resting on it shows a small picture of the app, and dragging
 * it away from the list opens it beside the current app or in a free window.
 */
internal class RecentPeek(
    private val ui: Context,
    private val wm: WindowManager,
    private val scope: CoroutineScope,
    private val colors: () -> SheetColors,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val enabled: () -> Pair<Boolean, Boolean>,
    private val snapshot: suspend (String) -> Bitmap?,
    private val open: (String, PeekZone) -> Unit,
) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val d get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val state = PeekState()
    private var waiting: String? = null
    private var card: View? = null
    private var zones: FrameLayout? = null
    private var splitZone: TextView? = null
    private var windowZone: TextView? = null
    private var ghost: ImageView? = null
    private var lastX = 0f
    private var lastY = 0f

    /** An app has been rested on, so a sideways move now drags it. */
    val holding: Boolean get() = state.held != null

    private val rest = Runnable {
        val pkg = waiting ?: return@Runnable
        hold(pkg, lastX, lastY)
    }

    /** The finger is at this place; [pkg] is the app under it, if any. Resting on an app holds it. */
    fun hover(pkg: String?, x: Float, y: Float) {
        lastX = x
        lastY = y
        if (state.held != null) {
            move(x, y, pkg)
            if (state.held != null) return
        }
        if (pkg == waiting) return
        waiting = pkg
        main.removeCallbacks(rest)
        if (pkg != null) main.postDelayed(rest, REST_MS)
    }

    /** The app is held: its picture shows, and moving away sideways starts dragging it. */
    fun hold(pkg: String, x: Float, y: Float) {
        main.removeCallbacks(rest)
        waiting = pkg
        state.hold(pkg, x)
        lastX = x
        lastY = y
        val (peek, _) = enabled()
        removeCard()
        if (!peek) return
        scope.launch {
            val picture = snapshot(pkg) ?: return@launch
            if (state.held == pkg && !state.dragging) showCard(pkg, picture)
        }
    }

    fun move(x: Float, y: Float, under: String? = state.held) {
        lastX = x
        lastY = y
        val held = state.held ?: return
        val (_, drag) = enabled()
        state.move(x, dp(56).toFloat(), drag)
        if (state.dragging) {
            removeCard()
            if (zones == null) showZones(held)
            place(x, y)
        } else if (under != null && under != held) {
            // Moved up or down to another app: that one has to be rested on in turn.
            state.clear()
            removeCard()
            waiting = null
        }
    }

    /** The finger was lifted. True when an app was being dragged, so nothing else should react. */
    fun release(x: Float, y: Float): Boolean {
        val pkg = state.held
        val dragged = state.dragging
        val zone = if (dragged) state.zone(x, y, screen().second.toFloat(), dp(56).toFloat()) else PeekZone.NONE
        end()
        if (pkg != null && zone != PeekZone.NONE) open(pkg, zone)
        return dragged
    }

    fun end() {
        main.removeCallbacks(rest)
        waiting = null
        state.clear()
        removeCard()
        zones?.let { runCatching { wm.removeViewImmediate(it) } }
        zones = null
        splitZone = null
        windowZone = null
        ghost = null
    }

    private fun flags() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    private fun name(pkg: String): String = runCatching {
        ui.packageManager.getApplicationLabel(ui.packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    private fun showCard(pkg: String, picture: Bitmap) {
        val c = colors()
        val (sw, sh) = screen()
        var width = minOf(dp(170), sw / 2)
        var height = width * picture.height / maxOf(1, picture.width)
        val most = (sh * 0.55f).toInt()
        if (height > most) {
            width = width * most / height
            height = most
        }
        val box = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetShape(c.back, dp(18).toFloat())
            setPadding(dp(6), dp(6), dp(6), dp(6))
            clipToOutline = true
        }
        val image = ImageView(ui).apply {
            setImageBitmap(picture)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = sheetShape(c.raised, dp(12).toFloat())
            clipToOutline = true
        }
        box.addView(image, LinearLayout.LayoutParams(width, height))
        box.addView(sheetLabel(ui, name(pkg), 13f, c.text).apply { maxLines = 1 }, LinearLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT))
        val p = params(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, flags()).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            // Across the screen from the finger, so the hand doesn't cover it.
            this.x = if (lastX > sw / 2) dp(16) else sw - width - dp(28)
            this.y = (lastY - height / 2f).toInt().coerceIn(dp(32), maxOf(dp(32), sh - height - dp(60)))
        }
        if (runCatching { wm.addView(box, p) }.isSuccess) card = box
    }

    private fun removeCard() {
        val view = card ?: return
        card = null
        runCatching { wm.removeViewImmediate(view) }
    }

    private fun showZones(pkg: String) {
        val c = colors()
        val (_, sh) = screen()
        val frame = FrameLayout(ui).apply { setBackgroundColor(0x66000000) }
        fun zone(text: Int, top: Float, bottom: Float): TextView {
            val view = sheetLabel(ui, ui.getString(text), 18f, c.text)
            frame.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (sh * (bottom - top)).toInt() - dp(16)).apply {
                topMargin = (sh * top).toInt() + dp(8)
                marginStart = dp(16)
                marginEnd = dp(16)
            })
            return view
        }
        splitZone = zone(R.string.peek_split, 0f, PeekState.SPLIT_BELOW)
        windowZone = zone(R.string.peek_window, PeekState.SPLIT_BELOW, PeekState.WINDOW_BELOW)
        zone(R.string.peek_cancel, PeekState.WINDOW_BELOW, 1f).background = sheetShape(c.back and 0x00FFFFFF or (0x99 shl 24), dp(24).toFloat())
        val icon = ImageView(ui)
        runCatching { icon.setImageDrawable(ui.packageManager.getApplicationIcon(pkg)) }
        frame.addView(icon, FrameLayout.LayoutParams(dp(56), dp(56)))
        val p = params(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, flags() or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            .apply { gravity = Gravity.TOP or Gravity.LEFT }
        if (!runCatching { wm.addView(frame, p) }.isSuccess) return
        zones = frame
        ghost = icon
    }

    /** Moves the dragged icon and lights the zone under it. */
    private fun place(x: Float, y: Float) {
        val frame = zones ?: return
        val at = IntArray(2)
        frame.getLocationOnScreen(at)
        ghost?.translationX = x - at[0] - dp(28)
        ghost?.translationY = y - at[1] - dp(72)
        val c = colors()
        val zone = state.zone(x, y, screen().second.toFloat(), dp(56).toFloat())
        fun paint(view: TextView?, on: Boolean) {
            view?.background = sheetShape(if (on) c.accent else (c.back and 0x00FFFFFF) or (0xCC shl 24), dp(24).toFloat())
            view?.setTextColor(if (on) c.onAccent else c.text)
        }
        paint(splitZone, zone == PeekZone.SPLIT)
        paint(windowZone, zone == PeekZone.WINDOW)
    }

    private companion object {
        const val REST_MS = 450L
    }
}

/** Lets the rows of a panel reach the overlay's [RecentPeek]. */
internal object PeekBridge {
    var peek: RecentPeek? = null
}

/** Holding this row shows the app's picture; dragging it from there opens the app beside or in a window. */
@Composable
internal fun Modifier.peekTarget(pkg: String?): Modifier {
    if (pkg == null) return this
    val view = LocalView.current
    val origin = remember { FloatArray(2) }
    return this
        .onGloballyPositioned {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            val at = it.positionInWindow()
            origin[0] = loc[0] + at.x
            origin[1] = loc[1] + at.y
        }
        .pointerInput(pkg) {
            var now = Offset.Zero
            detectDragGesturesAfterLongPress(
                onDragStart = { start ->
                    now = Offset(origin[0] + start.x, origin[1] + start.y)
                    PeekBridge.peek?.hold(pkg, now.x, now.y)
                },
                onDrag = { change, amount ->
                    change.consume()
                    now += amount
                    PeekBridge.peek?.move(now.x, now.y)
                },
                onDragEnd = { PeekBridge.peek?.release(now.x, now.y) },
                onDragCancel = { PeekBridge.peek?.end() },
            )
        }
}
