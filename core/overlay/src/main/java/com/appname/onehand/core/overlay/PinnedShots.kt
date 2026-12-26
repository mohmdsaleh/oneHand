package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Layers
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
import com.appname.onehand.core.model.PinResize
import com.appname.onehand.core.model.PinSize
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
    /** Lets a color be taken from anywhere on the screen. */
    private val pickColor: ((Int?) -> Unit) -> Unit,
) {
    private class Pin(val id: Int, picture: Bitmap) {
        var shot = mutableStateOf(picture)
        val bitmap: Bitmap get() = shot.value
        lateinit var view: TrackingComposeView
        lateinit var lp: WindowManager.LayoutParams
        /** On screen, in pixels; the height always follows from it. */
        var width = 0f
        /** The buttons live in a window of their own, so they never change the picture's size. */
        var menu: TrackingComposeView? = null
        var menuLp: WindowManager.LayoutParams? = null
        var small = mutableStateOf(false)
        var alpha = mutableStateOf(1f)
        var linked = mutableStateOf(false)
        var locked = mutableStateOf(false)
        /** Dragging the picture takes a copy into another app instead of moving it. */
        var dragOut = mutableStateOf(false)
        /** Being drawn on. */
        var drawing = mutableStateOf<QuickDrawing?>(null)
        /** As it was pinned. */
        val original: Bitmap = picture
        /** What the loose strokes lie on: the original, or what the full editor made of it. */
        var base: Bitmap = picture
        var strokes: List<QuickStroke> = emptyList()
        var ink: QuickInk? = null
        val changed: Boolean get() = strokes.isNotEmpty() || base !== original
        var ox = 0
        var oy = 0
    }

    /** Bottom first: the last one is drawn over the others. */
    private val pins = ArrayList<Pin>()
    private var nextId = 0
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val count = mutableStateOf(0)
    /** The pin whose picture is being dragged to another app. */
    private var dragging: Pin? = null
    private var dragged: List<Bitmap> = emptyList()
    /** Several pins are being chosen, to act on them together. */
    private val selecting = mutableStateOf(false)
    private var bar: TrackingComposeView? = null
    private val giveUp = Runnable { endDrag(accepted = true) }

    private val density: Float get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    fun add(bitmap: Bitmap, x: Int? = null, y: Int? = null) {
        if (pins.size >= MAX) { Toast.makeText(ui, R.string.snip_pin_limit, Toast.LENGTH_SHORT).show(); return }
        val (sw, sh) = screen()
        val pin = Pin(nextId++, bitmap)
        // Its own size on screen, but never more than most of the screen.
        val fit = minOf(1f, sw * 0.8f / bitmap.width, sh * 0.5f / bitmap.height)
        pin.width = fitted(bitmap, bitmap.width * fit)
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        // An exact size in pixels. Android caps the width of a "wrap content" window but not its height,
        // which stretched large pictures.
        pin.lp = params(pin.width.toInt(), PinSize.height(pin.width, bitmap.width, bitmap.height), flags).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x ?: (dp(24) + dp(28) * (pins.size % 5))
            this.y = y ?: (dp(96) + dp(28) * (pins.size % 5))
        }
        pin.view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { PinContent(pin) } }
        }
        pin.view.dragHandler = View.OnDragListener { _, event ->
            if (dragging !== pin) return@OnDragListener false
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> true
                android.view.DragEvent.ACTION_DRAG_ENDED -> { endDrag(event.result); true }
                else -> false
            }
        }
        mouse(pin)
        lifecycle.attach(pin.view)
        runCatching { wm.addView(pin.view, pin.lp) }
            .onSuccess { pins.add(pin); count.value = pins.size }
            .onFailure { AppLog.log("Snip", "Pin failed: ${it.message}") }
    }

    /** The wheel sizes the picture around the pointer, the other buttons open its menu or close it. */
    private fun mouse(pin: Pin) {
        pin.view.scrollHandler = scroll@{ e ->
            val turn = e.getAxisValue(android.view.MotionEvent.AXIS_VSCROLL)
            if (turn == 0f) return@scroll false
            val factor = Math.pow(1.1, turn.toDouble()).toFloat()
            val drawing = pin.drawing.value
            when {
                e.metaState and (android.view.KeyEvent.META_CTRL_ON or android.view.KeyEvent.META_SHIFT_ON) != 0 ->
                    group(pin).forEach { it.alpha.value = (it.alpha.value + turn * 0.1f).coerceIn(0.2f, 1f); it.ink?.alpha = it.alpha.value }
                drawing != null && drawing.selected >= 0 -> drawing.grow(factor)
                drawing != null -> scale(pin, factor, e.rawX, e.rawY)
                !pin.locked.value -> group(pin).forEach { if (it === pin) scale(it, factor, e.rawX, e.rawY) else scale(it, factor) }
            }
            true
        }
        pin.view.buttonHandler = { button ->
            if (button and android.view.MotionEvent.BUTTON_TERTIARY != 0) close(pin) else if (pin.drawing.value == null) toggleMenu(pin)
            true
        }
        pin.view.iconAt = icon@{ x, y ->
            if (pin.drawing.value != null) return@icon android.view.PointerIcon.TYPE_CROSSHAIR
            if (pin.small.value || pin.locked.value) return@icon android.view.PointerIcon.TYPE_HAND
            val e = PinResize.edges(x, y, pin.view.width.toFloat(), pin.view.height.toFloat(), dp(EDGE_DP).toFloat())
            when {
                (e.left && e.top) || (e.right && e.bottom) -> android.view.PointerIcon.TYPE_TOP_LEFT_DIAGONAL_DOUBLE_ARROW
                (e.right && e.top) || (e.left && e.bottom) -> android.view.PointerIcon.TYPE_TOP_RIGHT_DIAGONAL_DOUBLE_ARROW
                e.left || e.right -> android.view.PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW
                e.top || e.bottom -> android.view.PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW
                else -> android.view.PointerIcon.TYPE_ALL_SCROLL
            }
        }
    }

    val isEmpty: Boolean get() = pins.isEmpty()

    fun closeAll() = pins.toList().forEach(::close)

    /** The buttons go, the pictures stay: a screenshot should have them in it. */
    fun hideMenus() {
        endSelecting()
        finishDrawings()
        pins.forEach(::hideMenu)
    }

    /** Where each pinned picture is on screen, so it can be picked whole in a screenshot. */
    fun bounds(): List<com.appname.onehand.core.model.SelBox> = pins.filter { it.view.visibility == View.VISIBLE }.map {
        val at = IntArray(2)
        it.view.getLocationOnScreen(at)
        com.appname.onehand.core.model.SelBox(at[0].toFloat(), at[1].toFloat(), (at[0] + it.view.width).toFloat(), (at[1] + it.view.height).toFloat())
    }

    private fun startDrawing(pin: Pin) {
        hideMenu(pin)
        pin.dragOut.value = false
        // What was drawn before is picked up again, so it can still be undone or erased.
        val drawing = QuickDrawing(pin.strokes)
        pin.shot.value = pin.base
        val ink = QuickInk(ui, drawing) { pin.base.width }
        ink.alpha = pin.alpha.value
        pin.ink = ink
        drawing.onChange = { ink.invalidate() }
        drawing.onTyping = { typingOn(pin, it) }
        pin.drawing.value = drawing
        pin.view.addView(ink, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        openBeside(pin) {
            QuickDrawBar(
                drawing, canRestore = pin.changed, onRestore = { restore(pin) },
                onPickScreen = {
                    // The bar steps out of the picture of the screen.
                    pin.menu?.visibility = View.GONE
                    pickColor { color ->
                        pin.menu?.visibility = View.VISIBLE
                        if (color != null) drawing.paint(color.toLong() and 0xFFFFFFFFL)
                    }
                },
                onDone = { finishDrawing(pin) },
            )
        }
    }

    /** Leaving the drawing keeps it, however it is left. */
    private fun finishDrawing(pin: Pin) {
        val drawing = pin.drawing.value ?: return
        drawing.end()
        drawing.stopTyping()
        pin.strokes = drawing.strokes
        pin.shot.value = QuickRender.bake(pin.base, pin.strokes)
        pin.drawing.value = null
        pin.ink?.let { pin.view.removeView(it) }
        pin.ink = null
        hideMenu(pin)
    }

    /** The picture as it was pinned. */
    private fun restore(pin: Pin) {
        pin.base = pin.original
        pin.strokes = emptyList()
        pin.drawing.value?.clear()
        pin.shot.value = pin.original
        pin.width = fitted(pin.original, pin.width)
        apply(pin)
    }

    /** The bar takes the keyboard while text is typed, and moves to the top where the keyboard can't reach it. */
    private fun typingOn(pin: Pin, on: Boolean) {
        val view = pin.menu ?: return
        val p = pin.menuLp ?: return
        p.flags = if (on) p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() else p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { wm.updateViewLayout(view, p) }
        placeMenu(pin)
    }

    private fun finishDrawings() = pins.forEach { finishDrawing(it) }

    private var hidden = false
    private var locked = false

    /** Out of the way while a picture of the screen is taken. */
    fun setHidden(hidden: Boolean) {
        if (hidden) endSelecting()
        this.hidden = hidden
        show()
    }

    /** Not over the lock screen; they come back when the phone is unlocked. */
    fun setLocked(locked: Boolean) {
        if (this.locked == locked) return
        this.locked = locked
        if (locked) hideMenus()
        show()
    }

    private fun show() = pins.forEach {
        val visibility = if (hidden || locked) View.GONE else View.VISIBLE
        it.view.visibility = visibility
        it.menu?.visibility = visibility
    }

    fun reclamp() = pins.forEach {
        it.width = fitted(it.bitmap, it.width)
        it.lp.x = it.lp.x.coerceAtMost((screen().first - dp(48)).coerceAtLeast(0))
        apply(it)
    }

    private fun close(pin: Pin) {
        if (!pins.remove(pin)) return
        hideMenu(pin)
        count.value = pins.size
        runCatching { wm.removeViewImmediate(pin.view) }
        if (selecting.value && pins.none { it.linked.value }) endSelecting()
    }

    /** Keeps at least a corner of the window on the screen. */
    private fun move(pin: Pin, x: Int, y: Int) {
        val (sw, sh) = screen()
        pin.lp.x = x.coerceIn(-(pin.lp.width - dp(48)).coerceAtLeast(0), (sw - dp(48)).coerceAtLeast(0))
        pin.lp.y = y.coerceIn(0, (sh - dp(48)).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(pin.view, pin.lp) }
        placeMenu(pin)
    }

    /** Gives the window exactly the size of what it shows. */
    private fun apply(pin: Pin) {
        if (pin.small.value) {
            pin.lp.width = dp(MIN_DP)
            pin.lp.height = dp(MIN_DP)
        } else {
            pin.lp.width = pin.width.toInt().coerceAtLeast(1)
            pin.lp.height = PinSize.height(pin.width, pin.bitmap.width, pin.bitmap.height)
        }
        move(pin, pin.lp.x, pin.lp.y)
    }

    private fun group(pin: Pin): List<Pin> = if (selecting.value && pin.linked.value) pins.filter { it.linked.value } else listOf(pin)

    private fun begin(pin: Pin) = group(pin).forEach { it.ox = it.lp.x; it.oy = it.lp.y }

    private fun drag(pin: Pin, dx: Float, dy: Float) = group(pin).forEach { move(it, it.ox + dx.toInt(), it.oy + dy.toInt()) }

    /** The whole picture stays visible: both sides of the screen limit it, through the width. */
    private fun fitted(bitmap: Bitmap, wanted: Float): Float {
        val (sw, sh) = screen()
        return PinSize.width(wanted, bitmap.width, bitmap.height, dp(MIN_DP), sw, sh * 9 / 10)
    }

    /** Grows or shrinks around the middle of the picture, or around the point ([atX], [atY]). */
    private fun scale(pin: Pin, factor: Float, atX: Float? = null, atY: Float? = null) {
        if (pin.small.value) return
        val oldW = pin.lp.width.coerceAtLeast(1)
        val oldH = pin.lp.height
        pin.width = fitted(pin.bitmap, pin.width * factor)
        val k = pin.width.toInt().toFloat() / oldW
        if (atX != null && atY != null) {
            pin.lp.x = (atX - (atX - pin.lp.x) * k).toInt()
            pin.lp.y = (atY - (atY - pin.lp.y) * k).toInt()
        } else {
            pin.lp.x += (oldW - pin.width.toInt()) / 2
            pin.lp.y += (oldH - PinSize.height(pin.width, pin.bitmap.width, pin.bitmap.height)) / 2
        }
        apply(pin)
    }

    /** An edge or corner was pulled; the opposite side stays where it is. */
    private fun resize(pin: Pin, edges: PinResize.Edges, startX: Int, startY: Int, startW: Int, startH: Int, dx: Float, dy: Float) {
        val aspect = startH.toFloat() / startW.coerceAtLeast(1)
        pin.width = fitted(pin.bitmap, PinResize.width(startW.toFloat(), aspect, edges, dx, dy))
        val height = PinSize.height(pin.width, pin.bitmap.width, pin.bitmap.height)
        pin.lp.x = if (edges.left) startX + startW - pin.width.toInt() else startX
        pin.lp.y = if (edges.top) startY + startH - height else startY
        apply(pin)
    }

    private fun chosen(): List<Pin> = pins.filter { it.linked.value }

    private fun select(pin: Pin) {
        if (!selecting.value) {
            hideMenus()
            selecting.value = true
            pin.linked.value = true
            showBar()
        } else {
            pin.linked.value = !pin.linked.value
            if (chosen().isEmpty()) endSelecting()
        }
    }

    private fun endSelecting() {
        if (!selecting.value) return
        selecting.value = false
        pins.forEach { it.linked.value = false }
        bar?.let { runCatching { wm.removeViewImmediate(it) } }
        bar = null
    }

    private fun closeChosen() {
        chosen().forEach(::close)
        endSelecting()
    }

    private fun moveChosen(dx: Int, dy: Int) = chosen().forEach { move(it, it.lp.x + dx, it.lp.y + dy) }

    private fun copyChosen() {
        val list = chosen().map { it.bitmap }
        val one = if (list.size == 1) list[0] else SnipImages.combine(list)
        if (one != null) SnipImages.copy(ui, one)
    }

    /** The bar of the chosen pins, at the top of the screen. It takes the keyboard while it is up. */
    private fun showBar() {
        val view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { SelectionBar() } }
        }
        view.keyHandler = keys@{ e ->
            val ctrl = e.isCtrlPressed
            val step = if (e.isShiftPressed) 1 else dp(16)
            val down = e.action == android.view.KeyEvent.ACTION_DOWN
            val known: (() -> Unit)? = when (e.keyCode) {
                android.view.KeyEvent.KEYCODE_ESCAPE, android.view.KeyEvent.KEYCODE_BACK -> ({ endSelecting() })
                android.view.KeyEvent.KEYCODE_FORWARD_DEL, android.view.KeyEvent.KEYCODE_DEL -> ({ closeChosen() })
                android.view.KeyEvent.KEYCODE_A -> if (ctrl) ({ pins.forEach { it.linked.value = true } }) else null
                android.view.KeyEvent.KEYCODE_C -> if (ctrl) ({ copyChosen() }) else null
                android.view.KeyEvent.KEYCODE_PLUS, android.view.KeyEvent.KEYCODE_EQUALS, android.view.KeyEvent.KEYCODE_NUMPAD_ADD -> ({ chosen().forEach { scale(it, 1.15f) } })
                android.view.KeyEvent.KEYCODE_MINUS, android.view.KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> ({ chosen().forEach { scale(it, 1f / 1.15f) } })
                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> ({ moveChosen(-step, 0) })
                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> ({ moveChosen(step, 0) })
                android.view.KeyEvent.KEYCODE_DPAD_UP -> ({ moveChosen(0, -step) })
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> ({ moveChosen(0, step) })
                else -> null
            }
            if (known != null && down) known()
            known != null
        }
        val p = params(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(40) }
        lifecycle.attach(view)
        if (runCatching { wm.addView(view, p) }.isSuccess) bar = view else endSelecting()
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun SelectionBar() {
        val total by count
        val chosen = chosen()
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
            Column(Modifier.widthIn(max = 300.dp).padding(6.dp)) {
                Text(stringResource(R.string.pin_selected, chosen.size, total), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                FlowRow {
                    IconAct(Icons.Rounded.SelectAll, R.string.pin_select_all, size = 38) { pins.forEach { it.linked.value = true } }
                    IconAct(Icons.Rounded.ZoomIn, R.string.snip_bigger, size = 38) { chosen().forEach { scale(it, 1.2f) } }
                    IconAct(Icons.Rounded.ZoomOut, R.string.snip_smaller, size = 38) { chosen().forEach { scale(it, 1f / 1.2f) } }
                    IconAct(Icons.Rounded.Opacity, R.string.snip_opacity, size = 38) {
                        chosen().forEach { it.alpha.value = if (it.alpha.value > 0.85f) 0.7f else if (it.alpha.value > 0.55f) 0.4f else 1f }
                    }
                    IconAct(Icons.Rounded.GridView, R.string.snip_arrange, size = 38) { arrange(chosen()) }
                    IconAct(Icons.Rounded.Share, R.string.snip_share, size = 38) { val list = chosen().map { it.bitmap }; endSelecting(); SnipImages.share(ui, list) }
                    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 38) { copyChosen() }
                    IconAct(Icons.Rounded.SaveAlt, R.string.snip_save, size = 38) { chosen().forEach { SnipImages.save(ui, it.bitmap) } }
                    IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf, size = 38) { chosen().forEach { keep(it.bitmap) } }
                    IconAct(Icons.Rounded.Layers, R.string.snip_combine, size = 38) { combine() }
                    IconAct(Icons.Rounded.Remove, R.string.snip_minimize, size = 38) { chosen().forEach { it.small.value = true; apply(it) }; endSelecting() }
                    IconAct(Icons.Rounded.DeleteSweep, R.string.pin_close_selected, size = 38) { closeChosen() }
                    IconAct(Icons.Rounded.Check, R.string.quick_done, selected = true, size = 38) { endSelecting() }
                }
            }
        }
    }

    private fun edit(pin: Pin) {
        finishDrawings()
        hideMenu(pin)
        val home = android.graphics.RectF(
            pin.lp.x.toFloat(), pin.lp.y.toFloat(), (pin.lp.x + pin.lp.width).toFloat(), (pin.lp.y + pin.lp.height).toFloat(),
        )
        onEdit(pin.bitmap, home) { changed ->
            // The full editor's result becomes what later strokes lie on.
            pin.base = changed
            pin.strokes = emptyList()
            pin.shot.value = changed
            pin.width = fitted(changed, pin.width)
            apply(pin)
        }
    }

    /** Hands the picture to the system's drag and drop, and gets the windows out of the way. */
    private fun startDrag(pin: Pin, clip: ClipData, bitmaps: List<Bitmap>) {
        if (dragging != null) return
        hideMenus()
        dragging = pin
        dragged = bitmaps
        val started = runCatching {
            pin.view.startDragAndDrop(
                clip, Thumb(pin.view, bitmaps), null, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ,
            )
        }.getOrDefault(false)
        if (!started) { dragging = null; offer(pin, bitmaps); return }
        for (p in pins) {
            p.lp.alpha = 0.25f
            p.lp.flags = p.lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (p === pin) {
                val small = minOf(dp(96), p.lp.width)
                p.lp.height = (p.lp.height * small.toFloat() / p.lp.width).toInt().coerceAtLeast(1)
                p.lp.width = small
            }
            runCatching { wm.updateViewLayout(p.view, p.lp) }
        }
        // In case the system never says that the drag ended.
        main.postDelayed(giveUp, 60_000)
    }

    private fun endDrag(accepted: Boolean) {
        val pin = dragging ?: return
        dragging = null
        main.removeCallbacks(giveUp)
        val bitmaps = dragged
        dragged = emptyList()
        // Posted: changing windows while the drag event is still being delivered is asking for trouble.
        main.post {
            for (p in pins) {
                p.lp.alpha = 1f
                p.lp.flags = p.lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                apply(p)
            }
            if (accepted) pin.dragOut.value = false else if (pin in pins) offer(pin, bitmaps)
        }
    }

    /** Nothing took the picture: offer the other ways of getting it there. */
    private fun offer(pin: Pin, bitmaps: List<Bitmap>) {
        hideMenu(pin)
        val view = openBeside(pin) { Rejected(pin, bitmaps) } ?: return
        main.postDelayed({ if (pin.menu === view) hideMenu(pin) }, 10_000)
    }

    private fun toggleMenu(pin: Pin) {
        if (pin.menu != null) { hideMenu(pin); return }
        hideMenus()
        openBeside(pin) { PinMenu(pin) }
    }

    /** A small window next to the picture, for its buttons. */
    private fun openBeside(pin: Pin, content: @Composable () -> Unit): TrackingComposeView? {
        val view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { content() } }
        }
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val p = params(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, flags).apply {
            gravity = Gravity.TOP or Gravity.LEFT
        }
        pin.menu = view
        pin.menuLp = p
        position(pin, p, dp(200))
        lifecycle.attach(view)
        runCatching { wm.addView(view, p) }.onFailure { pin.menu = null; pin.menuLp = null }
        // Its height changes when tools are shown or hidden.
        view.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop && pin.menu === view) view.post { placeMenu(pin) }
        }
        // Once measured, it can sit exactly against the picture.
        view.post { placeMenu(pin) }
        return pin.menu
    }

    private fun hideMenu(pin: Pin) {
        val view = pin.menu ?: return
        pin.menu = null
        pin.menuLp = null
        runCatching { wm.removeViewImmediate(view) }
    }

    /** Under the picture if there is room, else above it, else at the bottom of the screen. */
    private fun position(pin: Pin, p: WindowManager.LayoutParams, height: Int) {
        val (sw, sh) = screen()
        val gap = dp(6)
        p.x = pin.lp.x.coerceIn(0, (sw - dp(270)).coerceAtLeast(0))
        val under = pin.lp.y + pin.lp.height + gap
        p.y = when {
            under + height <= sh -> under
            pin.lp.y - height - gap >= 0 -> pin.lp.y - height - gap
            // No room either way: the far end of the screen covers the least of the picture.
            pin.lp.y + pin.lp.height / 2 < sh / 2 -> (sh - height - dp(24)).coerceAtLeast(0)
            else -> dp(32)
        }
    }

    private fun placeMenu(pin: Pin) {
        val view = pin.menu ?: return
        val p = pin.menuLp ?: return
        position(pin, p, view.height.takeIf { it > 0 } ?: dp(200))
        if ((pin.drawing.value?.typing ?: -1) >= 0) p.y = dp(36)
        runCatching { wm.updateViewLayout(view, p) }
    }

    /** Adds the window again, which puts it above the others. Posted: the tap that asked for it is still being handled. */
    private fun reattach(pin: Pin) {
        main.post {
            if (pin !in pins) return@post
            runCatching { wm.removeViewImmediate(pin.view) }
            lifecycle.attach(pin.view)
            runCatching { wm.addView(pin.view, pin.lp) }
            // The buttons stay above their picture (not while drawing: that bar is added after).
            if (pin.menu != null) { hideMenu(pin); toggleMenu(pin) }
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
    private fun arrange(which: List<Pin> = pins.toList()) {
        finishDrawings()
        val (sw, sh) = screen()
        val gap = dp(8)
        val width = (sw - gap * 3) / 2
        val heights = intArrayOf(dp(72), dp(72))
        for (p in which) {
            val column = if (heights[0] <= heights[1]) 0 else 1
            hideMenu(p)
            p.small.value = false
            p.width = fitted(p.bitmap, width.toFloat())
            val height = PinSize.height(p.width, p.bitmap.width, p.bitmap.height)
            p.lp.x = gap + column * (width + gap)
            p.lp.y = minOf(heights[column], sh - dp(96))
            apply(p)
            heights[column] += height + gap
        }
    }

    private fun chosenForAll(): List<Pin> = pins.filter { it.linked.value }.takeIf { it.size >= 2 } ?: pins.toList()

    private fun combine() {
        finishDrawings()
        val joined = SnipImages.combine(chosenForAll().map { it.bitmap })
        if (joined == null) Toast.makeText(ui, R.string.snip_failed, Toast.LENGTH_SHORT).show() else add(joined)
    }

    @Composable
    private fun PinContent(pin: Pin) {
        var alpha by pin.alpha
        var linked by pin.linked
        var small by pin.small
        val shot by pin.shot
        val dragOut by pin.dragOut
        val drawing by pin.drawing
        val image = remember(shot) { shot.asImageBitmap() }
        Box(Modifier.fillMaxSize()) {
            Surface(
                shape = RoundedCornerShape(if (small) 28.dp else 10.dp),
                border = BorderStroke(
                    if (linked || dragOut || drawing != null) 3.dp else 1.dp,
                    when {
                        drawing != null -> MaterialTheme.colorScheme.tertiary
                        linked || dragOut -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    },
                ),
                modifier = Modifier.fillMaxSize().alpha(alpha).pointerInput(pin) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val pen = pin.drawing.value
                        if (pen != null && !pin.small.value) {
                            // One finger draws; a second one resizes the picture and takes the stroke back.
                            fun inPicture(p: Offset) = Offset(p.x * pin.bitmap.width / size.width, p.y * pin.bitmap.height / size.height)
                            pen.begin(inPicture(down.position), density * pin.bitmap.width / size.width)
                            var pinched = false
                            var last = 0f
                            while (true) {
                                val pressed = awaitPointerEvent().changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    if (!pinched) pen.cancel()
                                    pinched = true
                                    val distance = hypot(pressed[0].position.x - pressed[1].position.x, pressed[0].position.y - pressed[1].position.y)
                                    if (last > 0f && distance > 0f && !pin.locked.value) scale(pin, distance / last)
                                    last = distance
                                } else if (!pinched) {
                                    pen.extend(inPicture(pressed[0].position))
                                }
                                pressed.forEach { it.consume() }
                            }
                            if (!pinched) pen.end()
                            return@awaitEachGesture
                        }
                        val start = Offset(pin.view.rawX, pin.view.rawY)
                        val slop = viewConfiguration.touchSlop
                        val edges = PinResize.edges(down.position.x, down.position.y, size.width.toFloat(), size.height.toFloat(), dp(EDGE_DP).toFloat())
                        if (edges.any && !pin.small.value && !pin.locked.value && !pin.dragOut.value) {
                            // Held by an edge: pulling it sizes the picture. Nothing is drawn there.
                            val fromX = pin.lp.x
                            val fromY = pin.lp.y
                            val fromW = pin.lp.width
                            val fromH = pin.lp.height
                            var pulled = false
                            while (true) {
                                val changes = awaitPointerEvent().changes
                                changes.forEach { it.consume() }
                                if (changes.none { it.pressed }) break
                                val dx = pin.view.rawX - start.x
                                val dy = pin.view.rawY - start.y
                                if (!pulled && hypot(dx, dy) > slop) pulled = true
                                if (pulled) resize(pin, edges, fromX, fromY, fromW, fromH, dx, dy)
                            }
                            if (!pulled) { if (selecting.value) select(pin) else toggleMenu(pin) } else placeMenu(pin)
                            return@awaitEachGesture
                        }
                        if (pin.dragOut.value && !pin.small.value) {
                            val bitmaps = group(pin).map { it.bitmap }
                            var clip: ClipData? = null
                            // Writing the picture out takes a moment, so it starts as soon as the finger lands.
                            val app = ui.applicationContext
                            Thread { val made = SnipImages.dragClip(app, bitmaps); main.post { clip = made } }.start()
                            var moved = false
                            var started = false
                            while (true) {
                                val changes = awaitPointerEvent().changes
                                changes.forEach { it.consume() }
                                if (changes.none { it.pressed }) break
                                if (hypot(pin.view.rawX - start.x, pin.view.rawY - start.y) > slop) moved = true
                                val ready = clip
                                if (!started && moved && ready != null) {
                                    started = true
                                    startDrag(pin, ready, bitmaps)
                                }
                            }
                            if (!moved) toggleMenu(pin)
                            return@awaitEachGesture
                        }
                        var moved = false
                        var pinched = false
                        var last = 0f
                        var upAt = down.uptimeMillis
                        begin(pin)
                        while (true) {
                            val event = awaitPointerEvent()
                            upAt = event.changes.firstOrNull()?.uptimeMillis ?: upAt
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            if (pressed.size >= 2) {
                                val a = pressed[0].position
                                val b = pressed[1].position
                                val distance = hypot(a.x - b.x, a.y - b.y)
                                if (last > 0f && distance > 0f && !pin.small.value && !pin.locked.value) group(pin).forEach { scale(it, distance / last) }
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
                            val ctrl = pin.view.metaState and android.view.KeyEvent.META_CTRL_ON != 0
                            when {
                                selecting.value -> select(pin)
                                // Holding (or Ctrl and a click) starts choosing several.
                                ctrl || upAt - down.uptimeMillis > 450 -> select(pin)
                                pin.small.value -> { pin.small.value = false; apply(pin) }
                                else -> toggleMenu(pin)
                            }
                        }
                    }
                },
            ) {
                // Fit, never stretch: the window already has the picture's shape.
                Image(image, stringResource(R.string.shelf_image), Modifier.fillMaxSize(), contentScale = if (small) ContentScale.Crop else ContentScale.Fit)
            }
            if (dragOut && !small) {
                Surface(
                    shape = CircleShape, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(4.dp),
                ) {
                    Text(
                        stringResource(R.string.pin_drag_on), Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }

    @Composable
    private fun Rejected(pin: Pin, bitmaps: List<Bitmap>) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
            Column(Modifier.widthIn(max = 260.dp).padding(8.dp)) {
                Text(stringResource(R.string.pin_drag_refused), style = MaterialTheme.typography.bodySmall)
                Row {
                    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 36) {
                        // The clipboard takes one picture: several are joined first.
                        val one = if (bitmaps.size == 1) bitmaps[0] else SnipImages.combine(bitmaps)
                        if (one != null) SnipImages.copy(ui, one)
                        hideMenu(pin)
                    }
                    IconAct(Icons.Rounded.Share, R.string.snip_share, size = 36) { hideMenu(pin); SnipImages.share(ui, bitmaps) }
                    IconAct(Icons.Rounded.Close, R.string.snip_close, size = 36) { hideMenu(pin) }
                }
            }
        }
    }

    /** What travels under the finger: a small copy of the picture, with a number when there are several. */
    private class Thumb(view: View, private val bitmaps: List<Bitmap>) : View.DragShadowBuilder(view) {
        private val density = view.resources.displayMetrics.density
        private val first = bitmaps[0]
        private val scale = minOf(110 * density / first.width, 110 * density / first.height)
        private val width = (first.width * scale).toInt().coerceAtLeast(1)
        private val height = (first.height * scale).toInt().coerceAtLeast(1)

        override fun onProvideShadowMetrics(size: android.graphics.Point, touch: android.graphics.Point) {
            size.set(width, height)
            // Held by the bottom edge, so the finger does not cover the picture.
            touch.set(width / 2, height)
        }

        override fun onDrawShadow(canvas: android.graphics.Canvas) {
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(first, null, android.graphics.Rect(0, 0, width, height), paint)
            if (bitmaps.size < 2) return
            val r = 13 * density
            paint.color = 0xFF1A73E8.toInt()
            canvas.drawCircle(r, r, r, paint)
            paint.color = 0xFFFFFFFF.toInt()
            paint.textSize = 15 * density
            paint.textAlign = android.graphics.Paint.Align.CENTER
            canvas.drawText(bitmaps.size.toString(), r, r + 5 * density, paint)
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun PinMenu(pin: Pin) {
        var alpha by pin.alpha
        var locked by pin.locked
        var small by pin.small
        var dragOut by pin.dragOut
        val total by count
        // Read so that the buttons are remade when the picture changes.
        pin.shot.value
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp) {
            FlowRow(Modifier.widthIn(max = 260.dp).padding(4.dp)) {
                IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 36) { SnipImages.copy(ui, pin.bitmap); hideMenu(pin) }
                IconAct(Icons.Rounded.Share, R.string.snip_share, size = 36) { hideMenu(pin); SnipImages.share(ui, listOf(pin.bitmap)) }
                IconAct(Icons.Rounded.SaveAlt, R.string.snip_save, size = 36) { SnipImages.save(ui, pin.bitmap); hideMenu(pin) }
                IconAct(Icons.Rounded.Gesture, R.string.pin_quick_draw, size = 36) { startDrawing(pin) }
                if (pin.changed) IconAct(Icons.Rounded.Restore, R.string.quick_original, size = 36) { restore(pin); hideMenu(pin) }
                IconAct(Icons.Rounded.NorthEast, R.string.pin_drag, selected = dragOut, size = 36) {
                    dragOut = !dragOut
                    if (dragOut) Toast.makeText(ui, R.string.pin_drag_hint, Toast.LENGTH_SHORT).show()
                    hideMenu(pin)
                }
                IconAct(Icons.Rounded.Edit, R.string.snip_draw, size = 36) { edit(pin) }
                IconAct(Icons.Rounded.DocumentScanner, R.string.snip_text, size = 36) { hideMenu(pin); onReadText(pin.bitmap) }
                IconAct(Icons.Rounded.Inventory2, R.string.snip_to_shelf, size = 36) { keep(pin.bitmap); hideMenu(pin) }
                IconAct(Icons.Rounded.ZoomIn, R.string.snip_bigger, size = 36) { scale(pin, 1.25f) }
                IconAct(Icons.Rounded.ZoomOut, R.string.snip_smaller, size = 36) { scale(pin, 0.8f) }
                IconAct(Icons.Rounded.Opacity, R.string.snip_opacity, size = 36) { alpha = if (alpha > 0.85f) 0.7f else if (alpha > 0.55f) 0.4f else 1f }
                IconAct(Icons.Rounded.FlipToFront, R.string.snip_front, size = 36) { toFront(pin) }
                IconAct(Icons.Rounded.FlipToBack, R.string.snip_back, size = 36) { toBack(pin) }
                IconAct(if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, R.string.snip_lock, selected = locked, size = 36) { locked = !locked }
                if (total > 1) IconAct(Icons.Rounded.Checklist, R.string.pin_select, size = 36) { select(pin) }
                IconAct(Icons.Rounded.Remove, R.string.snip_minimize, size = 36) { hideMenu(pin); small = true; apply(pin) }
                IconAct(Icons.Rounded.Close, R.string.snip_close, size = 36) { close(pin) }
                if (total > 1) {
                    IconAct(Icons.Rounded.GridView, R.string.snip_arrange, size = 36) { arrange() }
                    IconAct(Icons.Rounded.Layers, R.string.snip_combine, size = 36) { hideMenu(pin); combine() }
                    IconAct(Icons.Rounded.DynamicFeed, R.string.snip_share_all, size = 36) { hideMenu(pin); SnipImages.share(ui, chosenForAll().map { it.bitmap }) }
                    IconAct(Icons.Rounded.DeleteSweep, R.string.snip_close_all, size = 36) { closeAll() }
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
        const val EDGE_DP = 18
    }
}
