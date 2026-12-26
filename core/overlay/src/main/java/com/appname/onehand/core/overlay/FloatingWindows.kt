package com.appname.onehand.core.overlay

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.ModuleIds
import com.appname.onehand.core.model.WindowRect

/** Where each floating window was left, per screen resolution, so DeX and the phone keep their own layouts. */
class WindowPositions(context: Context) {
    private val prefs = context.getSharedPreferences("floating_windows", Context.MODE_PRIVATE)

    fun get(displayKey: String, id: String): WindowRect? =
        runCatching { WindowRect.decode(prefs.getString("$displayKey|$id", null)) }.getOrNull()

    fun put(displayKey: String, id: String, r: WindowRect) {
        runCatching { prefs.edit().putString("$displayKey|$id", r.encode()).apply() }
    }

    fun getPoint(displayKey: String, id: String): Pair<Int, Int>? = get(displayKey, id)?.let { it.x to it.y }

    fun putPoint(displayKey: String, id: String, x: Int, y: Int) = put(displayKey, id, WindowRect(x, y, 0, 0))
}

/**
 * Several panels (notes, calculator, notifications …) open at once as real windows that can be dragged by their
 * title bar and resized from the bottom-right corner. They do not dim the screen or take touches outside themselves.
 */
/** True inside a floating window: the content then fills the window instead of sizing itself. */
internal val LocalInFloating = androidx.compose.runtime.compositionLocalOf { false }

class FloatingWindows(
    private val ui: Context,
    private val wm: WindowManager,
    private val scheme: () -> ColorScheme,
    private val screen: () -> Pair<Int, Int>,
    private val displayKey: () -> String,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val positions: WindowPositions,
    private val titleOf: (String) -> String,
    private val onViewCreated: (String, android.view.View) -> Unit = { _, _ -> },
    private val content: @Composable (id: String, close: () -> Unit) -> Unit,
) {
    private class Entry(val view: TrackingComposeView, val lp: WindowManager.LayoutParams) {
        var ox = 0; var oy = 0; var ow = 0; var oh = 0
    }

    /** A window whose content is given by the caller (snippet options, user button panels) instead of a module. */
    class Custom(
        val title: String, val widthDp: Int, val heightDp: Int, val remember: Boolean,
        val focusable: Boolean = false,
        val body: @Composable (close: () -> Unit) -> Unit,
    )

    private val customs = HashMap<String, Custom>()
    private val open = LinkedHashMap<String, Entry>()
    private val density: Float get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    fun isOpen(id: String) = open.containsKey(id)

    /** Opening a module that is already open closes it again. */
    fun toggle(id: String) = if (isOpen(id)) close(id) else show(id)

    /** Opens (or replaces) a window with caller-provided content. */
    fun showCustom(id: String, custom: Custom) {
        if (isOpen(id)) close(id)
        customs[id] = custom
        show(id)
    }

    fun show(id: String) {
        if (isOpen(id)) return
        val (sw, sh) = screen()
        val custom = customs[id]
        val wide = id == ModuleIds.NOTES || id == ModuleIds.NOTIFICATION_LIST || id == ModuleIds.OCR_RESULT || id == ModuleIds.SHELF
        val tall = custom == null && id == ModuleIds.NOTIFICATION_LIST
        val defW = minOf(dp(custom?.widthDp ?: if (wide) 380 else 320), sw)
        // The notification list is tall by default: most of the screen's height, against the right edge.
        val docked = tall && NotificationPrefsBridge.prefs.value.dockSide
        val defH = if (docked) sh else if (tall) (sh * 0.82f).toInt() else dp(custom?.heightDp ?: if (wide) 460 else 400)
        val n = open.size
        val start = if (custom != null && custom.focusable && !custom.remember) {
            // Text windows start high, clear of the keyboard.
            WindowRect((sw - defW) / 2 + dp(20) * (n % 4), dp(64) + dp(28) * (n % 4), defW, defH)
        } else if (custom != null && !custom.remember) {
            // Option lists sit low on the screen, near where the keyboard and the text being typed usually are.
            WindowRect((sw - defW) / 2, (sh * 0.45f).toInt(), defW, defH)
        } else if (tall) {
            if (docked) WindowRect(sw - defW, 0, defW, defH) else WindowRect(sw - defW - dp(8), (sh * 0.06f).toInt(), defW, defH)
        } else {
            WindowRect((sw - defW) / 2 + dp(36) * n, dp(72) + dp(36) * n, defW, defH)
        }
        val saved = if (docked) null else if (custom == null || custom.remember) positions.get(displayKey(), id)?.takeIf { it.w > 0 } else null
        val rect = (saved ?: start).clamp(sw, sh, dp(MIN_W_DP), dp(MIN_H_DP))
        // Only text windows may take focus, so the on-screen keyboard works there while everything else leaves the app underneath alone.
        val focusable = custom?.focusable == true || id == ModuleIds.SHELF || id == ModuleIds.NOTES || id == ModuleIds.OCR_RESULT || id == ModuleIds.NOTIFICATION_LIST
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val p = params(rect.w, rect.h, flags).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = rect.x; y = rect.y
            if (focusable) {
                @Suppress("DEPRECATION")
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }
        val view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MaterialTheme(colorScheme = scheme()) {
                    Frame(
                        title = custom?.title ?: titleOf(id),
                        raw = { Offset(rawX, rawY) },
                        onStart = { begin(id) },
                        onMove = { dx, dy -> move(id, dx, dy) },
                        onResize = { dx, dy -> resize(id, dx, dy) },
                        onCommit = { save(id) },
                        onClose = { close(id) },
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalInFloating provides true) {
                            if (custom != null) custom.body { close(id) } else content(id) { close(id) }
                        }
                    }
                }
            }
        }
        onViewCreated(id, view)
        // A keyboard closes the window with Esc; the content's own keys come first.
        val own = view.keyHandler
        view.keyHandler = { e ->
            own?.invoke(e) == true || (e.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE && run {
                if (e.action == android.view.KeyEvent.ACTION_UP) close(id)
                true
            })
        }
        lifecycle.attach(view)
        runCatching { wm.addView(view, p); open[id] = Entry(view, p) }
            .onFailure { AppLog.log("Floating", "Window failed: ${it.message}") }
    }

    fun close(id: String) {
        val e = open.remove(id) ?: return
        customs.remove(id)
        beforeLift.remove(id)
        runCatching { wm.removeViewImmediate(e.view) }
    }

    fun closeAll() = open.keys.toList().forEach(::close)

    fun setHidden(id: String, hidden: Boolean) {
        open[id]?.view?.visibility = if (hidden) android.view.View.GONE else android.view.View.VISIBLE
    }

    private val beforeLift = HashMap<String, Pair<Int, Int>>()

    /** Overlay windows cover the keyboard, so while one is typed in it moves to the top and stays out of its way. */
    fun lift(id: String, on: Boolean) {
        val e = open[id] ?: return
        val (_, sh) = screen()
        if (on) {
            if (id !in beforeLift) beforeLift[id] = e.lp.y to e.lp.height
            e.lp.y = dp(28)
            e.lp.height = minOf(e.lp.height, (sh * 0.45f).toInt())
        } else {
            val (y, h) = beforeLift.remove(id) ?: return
            e.lp.y = y
            e.lp.height = h
        }
        runCatching { wm.updateViewLayout(e.view, e.lp) }
    }

    /** After a rotation or a resolution change: keeps every window reachable. */
    fun reclamp() {
        val (sw, sh) = screen()
        for ((id, e) in open) {
            val r = WindowRect(e.lp.x, e.lp.y, e.lp.width, e.lp.height).clamp(sw, sh, dp(MIN_W_DP), dp(MIN_H_DP))
            e.lp.x = r.x; e.lp.y = r.y; e.lp.width = r.w; e.lp.height = r.h
            runCatching { wm.updateViewLayout(e.view, e.lp) }
            @Suppress("UNUSED_VARIABLE") val unused = id
        }
    }

    /** Remembers where the window was when a drag started; the drag is then measured on the screen, not in the window. */
    private fun begin(id: String) {
        val e = open[id] ?: return
        e.ox = e.lp.x; e.oy = e.lp.y; e.ow = e.lp.width; e.oh = e.lp.height
    }

    private fun move(id: String, dx: Float, dy: Float) {
        val e = open[id] ?: return
        val (sw, sh) = screen()
        val r = WindowRect(e.ox + dx.toInt(), e.oy + dy.toInt(), e.lp.width, e.lp.height).clamp(sw, sh, dp(MIN_W_DP), dp(MIN_H_DP))
        if (r.x == e.lp.x && r.y == e.lp.y) return
        e.lp.x = r.x; e.lp.y = r.y
        runCatching { wm.updateViewLayout(e.view, e.lp) }
    }

    private fun resize(id: String, dx: Float, dy: Float) {
        val e = open[id] ?: return
        val (sw, sh) = screen()
        val r = WindowRect(e.lp.x, e.lp.y, e.ow + dx.toInt(), e.oh + dy.toInt()).clamp(sw, sh, dp(MIN_W_DP), dp(MIN_H_DP))
        if (r.w == e.lp.width && r.h == e.lp.height) return
        e.lp.width = r.w; e.lp.height = r.h
        runCatching { wm.updateViewLayout(e.view, e.lp) }
    }

    private fun save(id: String) {
        val e = open[id] ?: return
        if (customs[id]?.remember == false) return
        positions.put(displayKey(), id, WindowRect(e.lp.x, e.lp.y, e.lp.width, e.lp.height))
    }

    private companion object {
        const val MIN_W_DP = 220
        const val MIN_H_DP = 160
    }
}

/** Drag measured with the finger's position on the screen ([raw]), so the moving window cannot feed back into it. */
private fun Modifier.dragBy(raw: () -> Offset, onStart: () -> Unit, onDelta: (Float, Float) -> Unit, onEnd: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown()
        val start = raw()
        onStart()
        do {
            val ev = awaitPointerEvent()
            val ch = ev.changes.firstOrNull() ?: break
            if (ch.pressed) {
                val now = raw()
                onDelta(now.x - start.x, now.y - start.y)
                ch.consume()
            }
        } while (ev.changes.any { it.pressed })
        onEnd()
    }
}

@Composable
private fun Frame(
    title: String,
    raw: () -> Offset,
    onStart: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    onCommit: () -> Unit,
    onClose: () -> Unit,
    body: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).fillMaxSize().dragBy(raw, onStart, onMove, onCommit).padding(start = 16.dp), contentAlignment = Alignment.CenterStart) {
                    Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, androidx.compose.ui.res.stringResource(R.string.panel_close), Modifier.size(18.dp)) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.fillMaxSize().padding(12.dp)) { body() }
                Box(
                    Modifier.align(Alignment.BottomEnd).size(32.dp).dragBy(raw, onStart, onResize, onCommit),
                    contentAlignment = Alignment.BottomEnd,
                ) { Text("◢", color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(end = 6.dp, bottom = 2.dp)) }
            }
        }
    }
}
