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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
) {
    private class Pin(val id: Int, val bitmap: Bitmap) {
        lateinit var view: TrackingComposeView
        lateinit var lp: WindowManager.LayoutParams
        var width = mutableStateOf(0)
        var menu = mutableStateOf(false)
        var small = mutableStateOf(false)
        var alpha = mutableStateOf(1f)
        var linked = mutableStateOf(false)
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
        pin.width.value = maxOf(dp(MIN_DP), (bitmap.width * fit).toInt())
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

    private fun scale(pin: Pin, factor: Float) {
        val (sw, _) = screen()
        pin.width.value = (pin.width.value * factor).toInt().coerceIn(dp(MIN_DP), maxOf(dp(MIN_DP), sw))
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
            p.width.value = width
            val height = width * p.bitmap.height / p.bitmap.width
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
        val total by count
        val image = remember(pin) { pin.bitmap.asImageBitmap() }
        val shownWidth = if (small) dp(MIN_DP) else width
        val shownHeight = if (small) dp(MIN_DP) else (width.toLong() * pin.bitmap.height / pin.bitmap.width).toInt().coerceAtLeast(1)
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
                                if (last > 0f && distance > 0f && !pin.small.value) scale(pin, distance / last)
                                last = distance
                                pinched = true
                            } else if (!pinched) {
                                val dx = pin.view.rawX - start.x
                                val dy = pin.view.rawY - start.y
                                if (!moved && hypot(dx, dy) > slop) moved = true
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
                    FlowRow(Modifier.widthIn(max = 300.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(R.string.shelf_copy) { SnipImages.copy(ui, pin.bitmap); menu = false }
                        Chip(R.string.snip_share) { menu = false; SnipImages.share(ui, listOf(pin.bitmap)) }
                        Chip(R.string.snip_save) { SnipImages.save(ui, pin.bitmap); menu = false }
                        Chip(R.string.snip_text) { menu = false; onReadText(pin.bitmap) }
                        Chip(R.string.snip_to_shelf) { keep(pin.bitmap); menu = false }
                        Chip(R.string.snip_bigger) { scale(pin, 1.25f) }
                        Chip(R.string.snip_smaller) { scale(pin, 0.8f) }
                        Chip(R.string.snip_opacity) { alpha = if (alpha > 0.85f) 0.7f else if (alpha > 0.55f) 0.4f else 1f }
                        Chip(R.string.snip_front) { toFront(pin) }
                        Chip(R.string.snip_back) { toBack(pin) }
                        if (total > 1) Chip(if (linked) R.string.snip_unlink else R.string.snip_link) { linked = !linked }
                        Chip(R.string.snip_minimize) { menu = false; small = true }
                        Chip(R.string.snip_close) { close(pin) }
                        if (total > 1) {
                            Chip(R.string.snip_arrange) { arrange() }
                            Chip(R.string.snip_combine) { menu = false; combine() }
                            Chip(R.string.snip_share_all) { menu = false; SnipImages.share(ui, chosenForAll().map { it.bitmap }) }
                            Chip(R.string.snip_close_all) { closeAll() }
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

    @Composable
    private fun Chip(label: Int, onClick: () -> Unit) = AssistChip(onClick = onClick, label = { Text(stringResource(label)) })

    private companion object {
        const val MAX = 12
        const val MIN_DP = 64
    }
}
