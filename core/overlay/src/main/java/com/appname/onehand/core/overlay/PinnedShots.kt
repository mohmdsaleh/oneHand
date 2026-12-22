package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.data.AppLog
import kotlin.math.hypot

/**
 * Cut-outs pinned on top of everything. Drag to move, pinch to resize, tap for the buttons. Linked pins move
 * together, and all of them can be arranged, joined into one picture or sent at once.
 */
internal class PinnedShots(
    private val ui: Context,
    private val wm: WindowManager,
    private val scheme: () -> ColorScheme,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val onReadText: (Bitmap) -> Unit,
    private val onEdit: (Bitmap, android.graphics.RectF, (Bitmap) -> Unit) -> Unit,
) {
    private class Pin(val id: Int, picture: Bitmap) {
        var shot = mutableStateOf(picture)
        val bitmap: Bitmap get() = shot.value
        lateinit var view: TrackingComposeView
        lateinit var lp: WindowManager.LayoutParams
        var width = mutableStateOf(0)
        var menu = mutableStateOf(false)
        var small = mutableStateOf(false)
        var alpha = mutableStateOf(1f)
        var linked = mutableStateOf(false)
        var locked = mutableStateOf(false)
        var ox = 0
        var oy = 0
    }

    /** Bottom first: the last one is drawn over the others. */
    private val pins = ArrayList<Pin>()
    private var nextId = 0
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val count = mutableStateOf(0)

    private val density: Float get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    fun add(bitmap: Bitmap, x: Int? = null, y: Int? = null) {
        if (pins.size >= MAX) { Toast.makeText(ui, R.string.snip_pin_limit, Toast.LENGTH_SHORT).show(); return }
        val (sw, sh) = screen()
        val pin = Pin(nextId++, bitmap)
        // Its own size on screen, but never more than most of the screen.
        val fit = minOf(1f, sw * 0.8f / bitmap.width, sh * 0.5f / bitmap.height)
        pin.width.value = minOf(widest(bitmap), maxOf(dp(MIN_DP), (bitmap.width * fit).toInt()))
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        pin.lp = params(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, flags).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x ?: (dp(24) + dp(28) * (pins.size % 5))
            this.y = y ?: (dp(96) + dp(28) * (pins.size % 5))
        }
        pin.view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { PinContent(pin) } }
        }
        lifecycle.attach(pin.view)
        runCatching { wm.addView(pin.view, pin.lp) }
            .onSuccess { pins.add(pin); count.value = pins.size }
            .onFailure { AppLog.log("Snip", "Pin failed: ${it.message}") }
    }

    val isEmpty: Boolean get() = pins.isEmpty()

    fun closeAll() = pins.toList().forEach(::close)

    /** Out of the way while a picture of the screen is taken. */
    fun setHidden(hidden: Boolean) = pins.forEach { it.view.visibility = if (hidden) View.GONE else View.VISIBLE }

    fun reclamp() = pins.forEach { move(it, it.lp.x, it.lp.y) }

    private fun close(pin: Pin) {
        if (!pins.remove(pin)) return
        count.value = pins.size
        runCatching { wm.removeViewImmediate(pin.view) }
    }

    /** Keeps at least a corner of the window on the screen. */
    private fun move(pin: Pin, x: Int, y: Int) {
        val (sw, sh) = screen()
        pin.lp.x = x.coerceIn(-(pin.width.value - dp(48)).coerceAtLeast(0), (sw - dp(48)).coerceAtLeast(0))
        pin.lp.y = y.coerceIn(0, (sh - dp(48)).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(pin.view, pin.lp) }
    }

    private fun group(pin: Pin): List<Pin> = if (pin.linked.value) pins.filter { it.linked.value } else listOf(pin)

    private fun begin(pin: Pin) = group(pin).forEach { it.ox = it.lp.x; it.oy = it.lp.y }

    private fun drag(pin: Pin, dx: Float, dy: Float) = group(pin).forEach { move(it, it.ox + dx.toInt(), it.oy + dy.toInt()) }

    /**
     * The largest width that still shows the whole picture. A window cannot be larger than the screen, so both
     * sides limit it; limiting only one would stretch the other.
     */
    private fun widest(bitmap: Bitmap): Int {
        val (sw, sh) = screen()
        return maxOf(1, minOf(sw.toLong(), sh * 9L / 10 * bitmap.width / bitmap.height).toInt())
    }

    private fun scale(pin: Pin, factor: Float) {
        val max = widest(pin.bitmap)
        pin.width.value = (pin.width.value * factor).toInt().coerceIn(minOf(dp(MIN_DP), max), max)
    }

    private fun edit(pin: Pin) {
        pin.menu.value = false
        val height = (pin.width.value.toLong() * pin.bitmap.height / pin.bitmap.width).toInt()
        val home = android.graphics.RectF(
            pin.lp.x.toFloat(), pin.lp.y.toFloat(), (pin.lp.x + pin.width.value).toFloat(), (pin.lp.y + height).toFloat(),
        )
        onEdit(pin.bitmap, home) { changed ->
            pin.shot.value = changed
            pin.width.value = minOf(pin.width.value, widest(changed))
        }
    }

    /** Adds the window again, which puts it above the others. Posted: the tap that asked for it is still being handled. */
    private fun reattach(pin: Pin) {
        main.post {
            if (pin !in pins) return@post
            runCatching { wm.removeViewImmediate(pin.view) }
            lifecycle.attach(pin.view)
            runCatching { wm.addView(pin.view, pin.lp) }
        }
    }

    private fun toFront(pin: Pin) {
        if (!pins.remove(pin)) return
        pins.add(pin)
        reattach(pin)
    }

    private fun toBack(pin: Pin) {
        if (!pins.remove(pin)) return
        pins.add(0, pin)
        pins.drop(1).forEach(::reattach)
    }

    /** Two columns from the top, all at the same width. */
    private fun arrange() {
        val (sw, sh) = screen()
        val gap = dp(8)
        val width = (sw - gap * 3) / 2
        val heights = intArrayOf(dp(72), dp(72))
        for (p in pins) {
            val column = if (heights[0] <= heights[1]) 0 else 1
            p.menu.value = false
            p.small.value = false
            p.width.value = minOf(width, widest(p.bitmap))
            val height = p.width.value * p.bitmap.height / p.bitmap.width
            move(p, gap + column * (width + gap), minOf(heights[column], sh - dp(96)))
            heights[column] += height + gap
        }
    }

    private fun chosenForAll(): List<Pin> = pins.filter { it.linked.value }.takeIf { it.size >= 2 } ?: pins.toList()

    private fun combine() {
        val joined = SnipImages.combine(chosenForAll().map { it.bitmap })
        if (joined == null) Toast.makeText(ui, R.string.snip_failed, Toast.LENGTH_SHORT).show() else add(joined)
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun PinContent(pin: Pin) {
        var width by pin.width
        var menu by pin.menu
        var small by pin.small
        var alpha by pin.alpha
        var linked by pin.linked
        var locked by pin.locked
        val total by count
        val shot by pin.shot
        val image = remember(shot) { shot.asImageBitmap() }
        val shownWidth = if (small) dp(MIN_DP) else width
        val shownHeight = if (small) dp(MIN_DP) else (width.toLong() * shot.height / shot.width).toInt().coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(if (small) 28.dp else 10.dp),
                border = BorderStroke(if (linked) 3.dp else 1.dp, if (linked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp,
                modifier = Modifier.alpha(alpha).pointerInput(pin) {
                    awaitEachGesture {
                        awaitFirstDown()
                        val start = Offset(pin.view.rawX, pin.view.rawY)
                        val slop = viewConfiguration.touchSlop
                        var moved = false
                        var pinched = false
                        var last = 0f
                        begin(pin)
                        while (true) {
                            val pressed = awaitPointerEvent().changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val a = pressed[0].position
                                val b = pressed[1].position
                                val distance = hypot(a.x - b.x, a.y - b.y)
                                if (last > 0f && distance > 0f && !pin.small.value && !pin.locked.value) scale(pin, distance / last)
                                last = distance
                                pinched = true
                            } else if (!pinched) {
                                val dx = pin.view.rawX - start.x
                                val dy = pin.view.rawY - start.y
                                if (!moved && !pin.locked.value && hypot(dx, dy) > slop) moved = true
                                if (moved) drag(pin, dx, dy)
                            }
                            pressed.forEach { it.consume() }
                        }
                        if (!moved && !pinched) {
                            if (pin.small.value) pin.small.value = false else pin.menu.value = !pin.menu.value
                        }
                    }
                },
            ) {
                Image(
                    image, stringResource(R.string.shelf_image),
                    Modifier.size((shownWidth / density).dp, (shownHeight / density).dp),
                    contentScale = if (small) ContentScale.Crop else ContentScale.FillBounds,
                )
            }
            if (menu && !small) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
                    FlowRow(Modifier.widthIn(max = 260.dp).padding(4.dp)) {
                        IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 36) { SnipImages.copy(ui, pin.bitmap); menu = false }
                        IconAct(Icons.Rounded.Share, R.string.snip_share, size = 36) { menu = false; SnipImages.share(ui, listOf(pin.bitmap)) }
                        IconAct(Icons.Rounded.SaveAlt, R.string.snip_save, size = 36) { SnipImages.save(ui, pin.bitmap); menu = false }
                        IconAct(Icons.Rounded.Edit, R.string.snip_draw, size = 36) { edit(pin) }
                        IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text, size = 36) { menu = false; onReadText(pin.bitmap) }
                        IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf, size = 36) { keep(pin.bitmap); menu = false }
                        IconAct(Icons.Rounded.ZoomIn, R.string.snip_bigger, size = 36) { scale(pin, 1.25f) }
                        IconAct(Icons.Rounded.ZoomOut, R.string.snip_smaller, size = 36) { scale(pin, 0.8f) }
                        IconAct(Icons.Rounded.Opacity, R.string.snip_opacity, size = 36) { alpha = if (alpha > 0.85f) 0.7f else if (alpha > 0.55f) 0.4f else 1f }
                        IconAct(Icons.Rounded.FlipToFront, R.string.snip_front, size = 36) { toFront(pin) }
                        IconAct(Icons.Rounded.FlipToBack, R.string.snip_back, size = 36) { toBack(pin) }
                        IconAct(if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, R.string.snip_lock, selected = locked, size = 36) { locked = !locked }
                        if (total > 1) IconAct(if (linked) Icons.Rounded.LinkOff else Icons.Rounded.Link, if (linked) R.string.snip_unlink else R.string.snip_link, selected = linked, size = 36) { linked = !linked }
                        IconAct(Icons.Rounded.Remove, R.string.snip_minimize, size = 36) { menu = false; small = true }
                        IconAct(Icons.Rounded.Close, R.string.snip_close, size = 36) { close(pin) }
                        if (total > 1) {
                            IconAct(Icons.Rounded.GridView, R.string.snip_arrange, size = 36) { arrange() }
                            IconAct(Icons.Rounded.Layers, R.string.snip_combine, size = 36) { menu = false; combine() }
                            IconAct(Icons.Rounded.DynamicFeed, R.string.snip_share_all, size = 36) { menu = false; SnipImages.share(ui, chosenForAll().map { it.bitmap }) }
                            IconAct(Icons.Rounded.DeleteSweep, R.string.snip_close_all, size = 36) { closeAll() }
                        }
                    }
                }
            }
        }
    }

    private fun keep(bitmap: Bitmap) {
        val app = ui.applicationContext
        Thread {
            val ok = ShelfStore.addBitmap(app, bitmap)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                Toast.makeText(ui, if (ok) R.string.shelf_added else R.string.shelf_add_failed, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private companion object {
        const val MAX = 12
        const val MIN_DP = 64
    }
}
