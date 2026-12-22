package com.appname.onehand.core.overlay

import android.content.Context
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.data.AppLog

/** The shelf docked to the left or right edge; it folds into a small tab and opens again when something is dragged onto it. */
internal class ShelfDock(
    private val ui: Context,
    private val service: Context,
    private val wm: WindowManager,
    private val scheme: () -> ColorScheme,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
) {
    private var view: TrackingComposeView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var side = ShelfMode.RIGHT
    private var collapsed by mutableStateOf(false)

    val isOpen: Boolean get() = view != null

    private val density: Float get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    private val baseFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    fun show(at: ShelfMode) {
        close()
        side = at
        collapsed = false
        val p = params(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, baseFlags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE).apply {
            gravity = (if (side == ShelfMode.LEFT) Gravity.LEFT else Gravity.RIGHT) or Gravity.CENTER_VERTICAL
        }
        val v = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { Content() } }
        }
        val drop = ShelfDrop.listener(service)
        v.dragHandler = View.OnDragListener { target, event ->
            if (event.action == DragEvent.ACTION_DRAG_ENTERED) collapsed = false
            drop.onDrag(target, event)
        }
        lifecycle.attach(v)
        runCatching { wm.addView(v, p); view = v; lp = p }
            .onFailure { AppLog.log("Shelf", "Dock failed: ${it.message}") }
    }

    @androidx.compose.runtime.Composable
    private fun Content() {
        val shape = if (side == ShelfMode.LEFT) RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp) else RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
        Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
            if (collapsed) {
                Box(Modifier.width(26.dp).height(84.dp).clickable { collapsed = false }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Inventory2, stringResource(R.string.shelf_float), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                }
            } else {
                val (_, sh) = screen()
                Box(Modifier.width(132.dp).height((sh * 0.6f / density).dp)) {
                    ShelfStrip(side, onCollapse = { collapsed = true })
                }
            }
        }
    }

    fun close() {
        val v = view ?: return
        view = null
        lp = null
        runCatching { wm.removeViewImmediate(v) }
    }

    fun setHidden(hidden: Boolean) {
        view?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    /** Takes keyboard focus for a moment: Android only lets the focused window read the clipboard. */
    fun withFocus(block: () -> Unit) {
        val v = view ?: return
        val p = lp ?: return
        p.flags = p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        runCatching { wm.updateViewLayout(v, p) }
        v.postDelayed({
            block()
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (view === v) runCatching { wm.updateViewLayout(v, p) }
        }, 250)
    }
}
