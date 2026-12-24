package com.appname.onehand.core.overlay

import android.content.Context
import com.appname.onehand.core.model.TextMoves
import com.appname.onehand.core.model.SelectUnit
import com.appname.onehand.core.model.LayoutFix
import com.appname.onehand.core.model.EditState
import com.appname.onehand.core.model.CustomRow
import com.appname.onehand.core.model.CaretUnit
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.detectDragGestures
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import com.appname.onehand.core.model.Keys
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.actions.MouseInjector
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.KeyCombo
import com.appname.onehand.core.model.KeyCommand
import com.appname.onehand.core.model.KeyDef
import com.appname.onehand.core.model.KeyboardEngine
import com.appname.onehand.core.model.KbLayoutId
import com.appname.onehand.core.model.KeyboardLayout
import com.appname.onehand.core.model.ModState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A floating keyboard that sends real key events, so a phone behaves as if a physical keyboard were attached:
 * Ctrl, Shift, Alt and Win are real key presses, and the mouse pad's clicks carry the held modifiers
 * (Ctrl+click, Shift+click). The window never takes focus, so keys go to the app underneath.
 */
class KeyboardController(
    private val ui: Context,
    private val wm: WindowManager,
    private val injector: MouseInjector,
    private val settings: () -> AppSettings,
    private val scheme: () -> ColorScheme,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val currentPackage: () -> String? = { null },
    /** Types text into the focused field; false when that wasn't possible. */
    private val insertText: (String) -> Boolean = { false },
    /** Remembered top-left of the keyboard for this screen, and where to store it. */
    private val savedPos: () -> Pair<Int, Int>? = { null },
    private val savePos: (Int, Int) -> Unit = { _, _ -> },
    /** Remembered size (percent) for this screen, and where to store it. */
    private val savedScale: () -> Int? = { null },
    private val saveScale: (Int) -> Unit = {},
    /** Remembered transparency (percent) of the keyboard on this screen. */
    private val savedOpacity: () -> Int? = { null },
    private val saveOpacity: (Int) -> Unit = {},
    /** Backspace, Enter, arrows through accessibility; used when real key events are not available. */
    private val edit: (com.appname.onehand.core.model.TextEdit) -> Boolean = { false },
    /** Pastes the last copied item. */
    private val pasteLast: () -> Boolean = { false },
    /** Shown above the keys when typing has to go through accessibility. */
    private val noShizukuNotice: () -> String = { "" },
    /** Shift became armed or was let go: the service uses it to select text between two taps. */
    private val onShiftArmed: (Boolean) -> Unit = {},
    /** Rewrites or re-selects the text of the focused field. */
    private val transform: ((EditState) -> EditState?) -> Boolean = { false },
    /** Copy, cut, paste and select all without real key presses. */
    private val fieldCommand: (Char) -> Boolean = { false },
    /** Which side of the screen the keyboard is pushed to: -1 left, 0 free, 1 right. */
    private val savedSide: () -> Int? = { null },
    private val saveSide: (Int) -> Unit = {},
) {
    private val engine = KeyboardEngine()
    private var view: TrackingComposeView? = null
    private var lp: WindowManager.LayoutParams? = null
    private val tick = mutableIntStateOf(0)
    private val layout = androidx.compose.runtime.mutableStateOf(KbLayoutId.EN)
    private val scaleState = mutableIntStateOf(100)
    private val opacityState = mutableIntStateOf(100)
    private val compact = androidx.compose.runtime.mutableStateOf(true)
    private val docked = androidx.compose.runtime.mutableStateOf(false)
    private val side = mutableIntStateOf(0)
    private var undockedX = 0
    private var undockedY = 0
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    val isShown: Boolean get() = view != null

    /** Meta state of the held modifiers. */
    val meta: Int get() = engine.meta

    fun toggle() = if (isShown) hide() else show()

    private fun send(cmds: List<KeyCommand>) {
        // A failing injection (Shizuku stopped) must never stop the keyboard from working or closing.
        for (c in cmds) runCatching { injector.key(c.keyCode, c.down, c.meta, c.repeat) }
        injector.meta = engine.meta
        tick.intValue++
        notifyShift()
    }

    private var shiftReported = false
    private fun notifyShift() {
        val armed = engine.state(com.appname.onehand.core.model.Mod.SHIFT) != ModState.OFF
        if (armed != shiftReported) { shiftReported = armed; onShiftArmed(armed) }
    }

    /** The service used the armed Shift (it selected text): let it go like after a typed key. */
    fun consumeShift() {
        engine.textTyped(); injector.meta = engine.meta; tick.intValue++; notifyShift()
    }

    fun show() {
        if (isShown) return
        val (sw, sh) = screen()
        val d = ui.resources.displayMetrics.density
        val s = settings()
        val input = s.inputFor(currentPackage())
        resized = false
        scaleState.intValue = (savedScale() ?: input.keyboardScale).coerceIn(50, 170)
        opacityState.intValue = (savedOpacity() ?: s.keyboardOpacityPercent).coerceIn(30, 100)
        layout.value = input.layout
        compact.value = when (s.keyboardMode) {
            com.appname.onehand.core.model.KbMode.COMPACT -> true
            com.appname.onehand.core.model.KbMode.FULL -> false
            com.appname.onehand.core.model.KbMode.AUTO -> sw / d < 600f
        }
        docked.value = false
        side.intValue = (savedSide() ?: 0).coerceIn(-1, 1)
        val width = widthNow(scaleState.intValue)
        val compose = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MaterialTheme(colorScheme = scheme()) {
                    CompositionLocalProvider(LocalWordSwipe provides ::swipeDelete) { KeyboardUi(
                        engine = engine, tick = tick.intValue, scale = scaleState.intValue / 100f,
                        style = KbStyle(
                            custom = s.keyboardCustomRow, keyHeightDp = s.keyboardKeyHeightDp, opacity = opacityState.intValue / 100f, cornerDp = s.keyboardCornerDp,
                            haptics = s.keyboardHaptics, repeatDelayMs = s.keyboardRepeatDelayMs.toLong(),
                            showFn = s.keyboardShowFnRow, showNav = s.keyboardShowNavRow, extra = s.keyboardExtraKeys, swapCapsCtrl = s.keyboardSwapCapsCtrl,
                        ),
                        raw = { Offset(view?.rawX ?: 0f, view?.rawY ?: 0f) },
                        onResizeStart = ::beginResize, onResize = ::resize,
                        layout = layout.value, onLayout = { layout.value = it },
                        compact = compact.value, onCompact = { compact.value = !compact.value },
                        docked = docked.value, onDock = ::toggleDock,
                        notice = if (injector.available) null else noShizukuNotice(),
                        onPasteLast = { pasteLast() }, onPasteText = { insertText(it) }, onSpecial = ::onSpecial,
                        onKey = ::onKey,
                        onOpacity = {
                            val now = opacityState.intValue
                            opacityState.intValue = when { now > 85 -> 80; now > 65 -> 60; now > 45 -> 40; else -> 100 }
                            saveOpacity(opacityState.intValue)
                        },
                        onFocusable = ::setFocusable,
                        onSendText = { t -> main.postDelayed({ insertText(t) }, 250) },
                        onModDown = ::modifierDown, onModUp = ::modifierUp,
                        onCombo = ::runCombo,
                        tools = KbTools(side.intValue, ::setSide, ::stepSize, { change -> transform(change) }, { fieldCommand(it) }),
                        onDragStart = ::beginDrag,
                        onMove = ::move,
                        onClose = ::hide,
                    ) }
                }
            }
        }
        lifecycle.attach(compose)
        val p = params(
            width, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            val saved = savedPos()
            x = when (side.intValue) {
                -1 -> 0
                1 -> (sw - width).coerceAtLeast(0)
                else -> (saved?.first ?: ((sw - width) / 2)).coerceIn(0, (sw - width).coerceAtLeast(0))
            }
            y = (saved?.second ?: (sh * 0.45f).toInt()).coerceIn(0, (sh - 120).coerceAtLeast(0))
        }
        runCatching { wm.addView(compose, p); view = compose; lp = p }
            .onFailure { AppLog.log("Keyboard", "Window failed: ${it.message}") }
    }

    /**
     * A key press. Normally it is a real key event. Keys that type text (Arabic letters, symbols, emoji) go to the field as
     * text; with Ctrl, Alt or Win held they are shortcuts and go as key presses. When real key events are not available
     * (Shizuku is off) letters, Backspace, Enter and the arrows still work through accessibility.
     */
    private var swipeCaret = -1
    private var swipeBlocked = false

    /** A swipe from the delete key: the words are selected while the finger moves and removed when it lifts. */
    private fun swipeDelete(words: Int, done: Boolean) {
        fun caret(state: EditState): Int {
            if (swipeCaret < 0) swipeCaret = maxOf(state.start, state.end)
            return swipeCaret
        }
        if (!swipeBlocked) {
            val ok = transform { if (done) TextMoves.cutWords(it, caret(it), words) else TextMoves.backWords(it, caret(it), words) }
            if (!ok) swipeBlocked = true
        }
        if (!done) return
        // Where the field cannot be edited directly, real Ctrl+Backspace does the same.
        if (swipeBlocked && injector.available) repeat(words) { send(engine.combo(KeyCombo("", Keys.DEL, setOf(com.appname.onehand.core.model.Mod.CTRL)))) }
        swipeCaret = -1
        swipeBlocked = false
    }

    private fun onKey(def: KeyDef, down: Boolean, repeat: Int) {
        val combo = def.combo
        if (combo != null) {
            if (down && repeat == 0) runCombo(combo)
            return
        }
        if (def.code == com.appname.onehand.core.model.Keys.CAPS_LOCK) {
            // Caps Lock works without Shizuku: it locks Shift for letters and symbols.
            if (down && repeat == 0) { engine.toggleLock(com.appname.onehand.core.model.Mod.SHIFT); injector.meta = engine.meta; tick.intValue++; notifyShift() }
            return
        }
        val shortcut = engine.meta and (0x1000 or 0x2 or 0x10000) != 0
        val viaText = def.text != null && !shortcut
        val viaAccessibility = !viaText && !shortcut && !injector.available
        if (!viaText && !viaAccessibility) {
            send(if (down) engine.keyDown(def.code, repeat) else engine.keyUp(def.code))
            return
        }
        if (down) {
            val shifted = engine.meta and 0x1 != 0
            if (viaText) {
                if (repeat == 0) insertText(if (shifted) def.shiftedText ?: def.text.orEmpty() else def.text.orEmpty())
            } else {
                val op = com.appname.onehand.core.model.KeyEdits.forCode(def.code)
                if (op != null) edit(op)
                else if (repeat == 0) com.appname.onehand.core.model.KeyEdits.charFor(def, shifted)?.let { insertText(it) }
            }
        } else {
            // Nothing was pressed for real, so only the one-shot modifiers need using up.
            engine.textTyped(); injector.meta = engine.meta; tick.intValue++; notifyShift()
        }
    }

    /** A shortcut as real keys; without them the clipboard ones still work through accessibility. */
    private fun runCombo(c: KeyCombo) {
        val letter = if (c.code in Keys.A..(Keys.A + 25)) 'a' + (c.code - Keys.A) else null
        if (!injector.available && letter != null && c.mods == setOf(com.appname.onehand.core.model.Mod.CTRL) && fieldCommand(letter)) return
        send(engine.combo(c))
    }

    private fun widthNow(scalePercent: Int): Int {
        val (sw, _) = screen()
        val full = widthFor(scalePercent)
        // Pushed to a side, the far keys stay within reach of one thumb.
        return if (side.intValue == 0) full else minOf(full, (sw * 0.8f).toInt())
    }

    /** Re-applies size and side to the window. */
    private fun place() {
        val v = view ?: return
        val p = lp ?: return
        if (docked.value) return
        val (sw, _) = screen()
        p.width = widthNow(scaleState.intValue)
        val max = (sw - p.width).coerceAtLeast(0)
        p.x = when (side.intValue) { -1 -> 0; 1 -> max; else -> p.x.coerceIn(0, max) }
        runCatching { wm.updateViewLayout(v, p) }
    }

    private fun setSide(to: Int) {
        side.intValue = to
        saveSide(to)
        if (to == 0) lp?.let { it.x = (screen().first - widthNow(scaleState.intValue)) / 2 }
        place()
    }

    private fun stepSize(by: Int) {
        scaleState.intValue = (scaleState.intValue + by).coerceIn(50, 170)
        resized = true
        place()
    }

    private val holdTimers = HashMap<com.appname.onehand.core.model.Mod, Runnable>()

    /** A finger lands on Ctrl/Shift/Alt/Win: it counts straight away, and becomes a real hold if the finger stays. */
    private fun modifierDown(m: com.appname.onehand.core.model.Mod) {
        send(engine.modifierDown(m, android.os.SystemClock.uptimeMillis()))
        val r = Runnable { holdTimers.remove(m); send(engine.modifierHold(m)) }
        holdTimers.put(m, r)?.let { main.removeCallbacks(it) }
        main.postDelayed(r, KeyboardEngine.HOLD_MS)
    }

    private fun modifierUp(m: com.appname.onehand.core.model.Mod) {
        holdTimers.remove(m)?.let { main.removeCallbacks(it) }
        send(engine.modifierUp(m, android.os.SystemClock.uptimeMillis()))
    }

    private fun onSpecial(s: com.appname.onehand.core.model.KeySpecial) {
        layout.value = when (s) {
            com.appname.onehand.core.model.KeySpecial.PAGE_EN -> KbLayoutId.EN
            com.appname.onehand.core.model.KeySpecial.PAGE_AR -> KbLayoutId.AR
            com.appname.onehand.core.model.KeySpecial.PAGE_NUM -> KbLayoutId.NUM
            com.appname.onehand.core.model.KeySpecial.PAGE_EMOJI -> KbLayoutId.EMOJI
            com.appname.onehand.core.model.KeySpecial.SPACER -> layout.value
        }
    }

    /** Docked: the keyboard sits along the bottom edge at full width; undocked it floats where it was. */
    private fun toggleDock() {
        val v = view ?: return
        val p = lp ?: return
        val (sw, _) = screen()
        if (!docked.value) {
            undockedX = p.x; undockedY = p.y
            p.gravity = Gravity.BOTTOM or Gravity.LEFT
            p.x = 0; p.y = 0; p.width = sw
            docked.value = true
        } else {
            p.gravity = Gravity.TOP or Gravity.LEFT
            p.width = widthNow(scaleState.intValue)
            p.x = undockedX; p.y = undockedY
            docked.value = false
        }
        runCatching { wm.updateViewLayout(v, p) }
    }

    /** The text field needs the keyboard (IME) of the system, which only a focusable window gets. */
    private fun setFocusable(on: Boolean) {
        val v = view ?: return
        val p = lp ?: return
        p.flags = if (on) p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() else p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { wm.updateViewLayout(v, p) }
    }

    fun hide() {
        holdTimers.values.forEach { main.removeCallbacks(it) }
        holdTimers.clear()
        send(engine.releaseAll())
        lp?.let { if (docked.value) savePos(undockedX, undockedY) else savePos(it.x, it.y) }
        if (resized) saveScale(scaleState.intValue)
        view?.let { runCatching { wm.removeViewImmediate(it) } }
        view = null
        lp = null
    }

    /** Width of the window for a size in percent: a share of the screen, or what suits the screen when left automatic. */
    private fun widthFor(scalePercent: Int): Int {
        val (sw, _) = screen()
        val d = ui.resources.displayMetrics.density
        val scale = scalePercent / 100f
        val pct = settings().keyboardWidthPercent
        val base = if (pct > 0) sw * pct / 100f * scale else 780 * d * scale
        return minOf(sw - (16 * d).toInt(), base.toInt()).coerceAtLeast((260 * d).toInt())
    }

    private var resized = false
    private var resizeStartScale = 100
    private var resizeStartWidth = 1

    private fun beginResize() {
        if (docked.value) return
        val p = lp ?: return
        resizeStartScale = scaleState.intValue
        resizeStartWidth = p.width.coerceAtLeast(1)
    }

    /** [dx] is how far the corner handle moved on the screen since the drag began. */
    private fun resize(dx: Float) {
        if (docked.value) return
        val v = view ?: return
        val p = lp ?: return
        val next = (resizeStartScale * (resizeStartWidth + dx) / resizeStartWidth).toInt().coerceIn(50, 170)
        if (next == scaleState.intValue) return
        resized = true
        scaleState.intValue = next
        p.width = widthNow(next)
        runCatching { wm.updateViewLayout(v, p) }
    }

    private var originX = 0
    private var originY = 0

    private fun beginDrag() {
        if (docked.value) return
        val p = lp ?: return
        originX = p.x; originY = p.y
    }

    /** [dx], [dy] are measured on the screen from where the drag started. */
    private fun move(dx: Float, dy: Float) {
        if (docked.value) return
        val v = view ?: return
        val p = lp ?: return
        val (sw, sh) = screen()
        val nx = (originX + dx).toInt().coerceIn(0, (sw - p.width).coerceAtLeast(0))
        val ny = (originY + dy).toInt().coerceIn(0, (sh - 120).coerceAtLeast(0))
        if (nx == p.x && ny == p.y) return
        // Dragging it away from the edge frees it from that side.
        if (side.intValue != 0 && nx != p.x) { side.intValue = 0; saveSide(0) }
        p.x = nx; p.y = ny
        runCatching { wm.updateViewLayout(v, p) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyboardUi(
    engine: KeyboardEngine, tick: Int, scale: Float, style: KbStyle, raw: () -> Offset, onResizeStart: () -> Unit, onResize: (Float) -> Unit,
    layout: KbLayoutId, onLayout: (KbLayoutId) -> Unit,
    compact: Boolean, onCompact: () -> Unit, docked: Boolean, onDock: () -> Unit, notice: String?,
    onPasteLast: () -> Boolean, onPasteText: (String) -> Boolean, onSpecial: (com.appname.onehand.core.model.KeySpecial) -> Unit,
    onFocusable: (Boolean) -> Unit, onSendText: (String) -> Unit,
    onKey: (KeyDef, Boolean, Int) -> Unit, onOpacity: () -> Unit, onModDown: (com.appname.onehand.core.model.Mod) -> Unit, onModUp: (com.appname.onehand.core.model.Mod) -> Unit,
    onCombo: (KeyCombo) -> Unit, tools: KbTools, onDragStart: () -> Unit, onMove: (Float, Float) -> Unit, onClose: () -> Unit,
) {
    // The engine is plain Kotlin, so Compose cannot see its changes. Every change bumps [tick]; the states are copied
    // out keyed on it, and every key reads these copies (an unused parameter would not trigger recomposition).
    val mods = remember(tick) { com.appname.onehand.core.model.Mod.entries.associateWith { engine.state(it) } }
    var showTools by remember { mutableStateOf(false) }
    var showFn by remember { mutableStateOf(style.showFn) }
    var showNav by remember { mutableStateOf(style.showNav) }
    var showShortcuts by remember { mutableStateOf(false) }
    val opacity = style.opacity
    var showClips by remember { mutableStateOf(false) }
    var showPad by remember { mutableStateOf(false) }
    var showSelect by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val clips by com.appname.onehand.core.actions.ClipboardHistory.items.collectAsStateWithLifecycle()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val shift = mods[com.appname.onehand.core.model.Mod.SHIFT] != ModState.OFF
    val keyH = (style.keyHeightDp * scale).dp
    val fs = (13 * scale).sp
    val c = MaterialTheme.colorScheme

    val shape = RoundedCornerShape(style.cornerDp.dp)
    Column(
        Modifier.graphicsLayer { alpha = opacity }.clip(shape).background(c.surfaceContainer).border(1.dp, c.outlineVariant, shape).padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // Top bar: pages, tools, a handle to move the window, close.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(KbLayoutId.EN to "EN", KbLayoutId.AR to "ع", KbLayoutId.NUM to "123", KbLayoutId.EMOJI to "☺").forEach { (id, label) ->
                Toggle(label, layout == id, fs) { onLayout(id) }
            }
            Toggle("⋯", showTools, fs) { showTools = !showTools }
            Toggle("✥", showPad, fs) { showPad = !showPad }
            Toggle("◐ ${(opacity * 100).toInt()}%", false, fs) { onOpacity() }
            Box(
                Modifier.weight(1f).height(28.dp)
                    .pointerInput(docked) {
                        if (docked) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown()
                            val start = raw()
                            onDragStart()
                            do {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull() ?: break
                                if (ch.pressed) {
                                    val now = raw()
                                    onMove(now.x - start.x, now.y - start.y)
                                    ch.consume()
                                }
                            } while (ev.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Text(if (docked) "▬▬▬" else "⋮⋮⋮", color = c.outline, fontSize = fs) }
            Toggle("✕", false, fs) { onClose() }
        }
        if (notice != null) Text(notice, color = c.error, fontSize = (11 * scale).sp, modifier = Modifier.padding(horizontal = 4.dp))
        if (showTools) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Toggle(if (compact) "Phone" else "PC", compact, fs) { onCompact() }
            Toggle(if (docked) "Float" else "Dock", docked, fs) { onDock() }
            Toggle("Clip", showClips, fs) { showClips = !showClips }
            Toggle("Fn", showFn, fs) { showFn = !showFn }
            Toggle("Nav", showNav, fs) { showNav = !showNav }
            Toggle("Ctrl+…", showShortcuts, fs) { showShortcuts = !showShortcuts }
            Toggle("Aa", showText, fs) { showText = !showText; if (!showText) { focus.clearFocus(); onFocusable(false) } }
            Toggle(stringResource(R.string.kb_select), showSelect, fs) { showSelect = !showSelect }
            Toggle("ع⇄A", false, fs) { tools.transform(LayoutFix::fix) }
            if (!docked) {
                Toggle("◧", tools.side == -1, fs) { tools.onSide(if (tools.side == -1) 0 else -1) }
                Toggle("◨", tools.side == 1, fs) { tools.onSide(if (tools.side == 1) 0 else 1) }
                Toggle("−", false, fs) { tools.onSize(-10) }
                Toggle("+", false, fs) { tools.onSize(10) }
            }
        }
        if (showPad) CursorPad(tools, fs)
        if (showSelect) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                SelectUnit.WORD to R.string.sel_word, SelectUnit.SENTENCE to R.string.sel_sentence,
                SelectUnit.PARAGRAPH to R.string.sel_paragraph, SelectUnit.ALL to R.string.ocr_select_all,
            ).forEach { (unit, label) -> Toggle(stringResource(label), false, fs) { tools.transform { TextMoves.select(it, unit) } } }
            Toggle(stringResource(R.string.shelf_copy), true, fs) { tools.command('c') }
            Toggle(stringResource(R.string.text_cut), true, fs) { tools.command('x') }
            Toggle(stringResource(R.string.shelf_paste), true, fs) { tools.command('v') }
        }
        if (showShortcuts) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyboardLayout.shortcuts.forEach { sc -> Toggle(sc.label, false, fs) { onCombo(sc) } }
        }
        if (showClips) ClipList(clips, fs, onPasteLast, onPasteText)
        if (showText) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.OutlinedTextField(
                typed, { typed = it },
                Modifier.weight(1f).onFocusChanged { onFocusable(it.isFocused) },
                maxLines = 3, shape = RoundedCornerShape(14.dp),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = fs, textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                placeholder = { Text("Type here, then Send", fontSize = fs) },
            )
            androidx.compose.material3.Button(
                onClick = {
                    val t = typed
                    focus.clearFocus(); onFocusable(false)
                    if (t.isNotEmpty()) onSendText(t)
                    typed = ""
                },
                enabled = typed.isNotEmpty(),
            ) { Text("Send") }
        }
        if (style.custom.isNotBlank()) KeyRow(remember(style.custom) { CustomRow.parse(style.custom) }, shift, mods, keyH, fs, style, onKey, onModDown, onModUp, onSpecial)
        if (style.extra.isNotEmpty() && layout != KbLayoutId.EMOJI) KeyRow(KeyboardLayout.extraRow(style.extra), shift, mods, keyH, fs, style, onKey, onModDown, onModUp, onSpecial)
        if (showFn) KeyRow(KeyboardLayout.functionRow, shift, mods, keyH, fs, style, onKey, onModDown, onModUp, onSpecial)
        KeyboardLayout.rowsFor(layout, compact).let { if (style.swapCapsCtrl) KeyboardLayout.swapCapsCtrl(it) else it }.forEach { row -> KeyRow(row, shift, mods, keyH, fs, style, onKey, onModDown, onModUp, onSpecial) }
        if (showNav) KeyRow(KeyboardLayout.navRow, shift, mods, keyH, fs, style, onKey, onModDown, onModUp, onSpecial)
        // Grip in the bottom corner: drag to make the whole keyboard bigger or smaller.
        if (!docked) Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier.width(56.dp).height(20.dp).pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        val start = raw()
                        onResizeStart()
                        do {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: break
                            if (ch.pressed) {
                                onResize(raw().x - start.x)
                                ch.consume()
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                },
                contentAlignment = Alignment.CenterEnd,
            ) { Text("◢", color = c.outline, fontSize = fs, modifier = Modifier.padding(end = 6.dp)) }
        }
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, fs: TextUnit, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val click by rememberUpdatedState(onClick)
    Box(
        Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (on) c.primary else c.surfaceContainerHighest)
            .pointerInput(Unit) { detectTapGestures { click() } }.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) c.onPrimary else c.onSurface, fontSize = fs, maxLines = 1) }
}

@Composable
private fun KeyRow(
    keys: List<KeyDef>, shift: Boolean, mods: Map<com.appname.onehand.core.model.Mod, ModState>, h: Dp, fs: TextUnit, style: KbStyle,
    onKey: (KeyDef, Boolean, Int) -> Unit, onModDown: (com.appname.onehand.core.model.Mod) -> Unit, onModUp: (com.appname.onehand.core.model.Mod) -> Unit,
    onSpecial: (com.appname.onehand.core.model.KeySpecial) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        keys.forEach { def ->
            if (def.special == com.appname.onehand.core.model.KeySpecial.SPACER) Spacer(Modifier.weight(def.weight).height(h))
            else Keycap(def, shift, def.mod?.let { mods[it] } ?: if (def.code == Keys.CAPS_LOCK) mods[com.appname.onehand.core.model.Mod.SHIFT] ?: ModState.OFF else ModState.OFF, h, fs, style, Modifier.weight(def.weight), onKey, onModDown, onModUp, onSpecial)
        }
    }
}

/** How the delete key hands over a swipe: the number of words, and whether the finger has lifted. */
private val LocalWordSwipe = staticCompositionLocalOf<((Int, Boolean) -> Unit)?> { null }

@Composable
private fun Keycap(
    def: KeyDef, shift: Boolean, mod: ModState, h: Dp, fs: TextUnit, style: KbStyle, modifier: Modifier,
    onKey: (KeyDef, Boolean, Int) -> Unit, onModDown: (com.appname.onehand.core.model.Mod) -> Unit, onModUp: (com.appname.onehand.core.model.Mod) -> Unit,
    onSpecial: (com.appname.onehand.core.model.KeySpecial) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val swipe = LocalWordSwipe.current
    var swiped by remember { mutableStateOf(0) }
    val isLetter = def.mod == null && def.special == null && def.code in Keys.A..(Keys.A + 25)
    val (bg, fg) = when {
        def.mod != null && mod == ModState.LOCKED -> c.tertiary to c.onTertiary
        def.code == Keys.CAPS_LOCK && mod == ModState.LOCKED -> c.tertiary to c.onTertiary
        def.mod != null && mod == ModState.ONCE -> c.primary to c.onPrimary
        pressed -> c.primary to c.onPrimary
        def.mod != null || def.special != null -> c.secondaryContainer to c.onSecondaryContainer
        def.label.length > 1 && def.text == null && !isLetter -> c.surfaceContainerHigh to c.onSurface
        else -> c.surfaceContainerHighest to c.onSurface
    }
    val shiftedLabel = def.shifted
    val label: String = if (swiped > 0) "⌫ $swiped" else if (shift && shiftedLabel != null) shiftedLabel else def.label
    Box(
        modifier.height(h).graphicsLayer { val k = if (pressed) 0.94f else 1f; scaleX = k; scaleY = k }
            .clip(RoundedCornerShape(8.dp)).background(bg)
            .pointerInput(def) {
                if (def.mod != null) {
                    // Acts the moment the finger lands (no waiting for it to lift) and ignores finger drift,
                    // so taps never get lost; keeping the finger down holds the modifier.
                    val m = def.mod!!
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        if (style.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onModDown(m)
                        try {
                            do {
                                val ev = awaitPointerEvent()
                            } while (ev.changes.any { it.pressed })
                        } finally {
                            pressed = false
                            onModUp(m)
                        }
                    }
                } else if (def.code == Keys.DEL && def.combo == null && swipe != null) {
                    // Nothing is deleted until it is clear whether this is a tap, a hold or a swipe to the left.
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        if (style.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val step = 22.dp.toPx()
                        var repeats = 0
                        var swiping = false
                        var finished = false
                        var next = android.os.SystemClock.uptimeMillis() + style.repeatDelayMs
                        try {
                            while (true) {
                                val event = if (swiping) awaitPointerEvent()
                                else withTimeoutOrNull((next - android.os.SystemClock.uptimeMillis()).coerceAtLeast(1L)) { awaitPointerEvent() }
                                if (event == null) {
                                    onKey(def, true, repeats++)
                                    next = android.os.SystemClock.uptimeMillis() + 55
                                    continue
                                }
                                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                                if (!change.pressed) { finished = true; break }
                                val dragged = first.position.x - change.position.x
                                if (repeats == 0 && (swiping || dragged > step)) {
                                    swiping = true
                                    change.consume()
                                    val count = (dragged / step).toInt().coerceIn(0, 40)
                                    if (count != swiped) {
                                        swiped = count
                                        if (style.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        swipe(count, false)
                                    }
                                }
                            }
                            if (finished && !swiping && repeats == 0) onKey(def, true, repeats++)
                        } finally {
                            pressed = false
                            // A cancelled swipe deletes nothing and puts the cursor back.
                            if (swiping) swipe(if (finished) swiped else 0, true)
                            if (repeats > 0) onKey(def, false, 0)
                            swiped = 0
                        }
                    }
                } else if (def.special != null) {
                    detectTapGestures(
                        onPress = { pressed = true; try { tryAwaitRelease() } finally { pressed = false } },
                        onTap = { if (style.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onSpecial(def.special!!) },
                    )
                } else {
                    detectTapGestures(onPress = {
                        pressed = true
                        if (style.haptics) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onKey(def, true, 0)
                        // The key is always let go, even when the gesture is cancelled, so nothing stays pressed.
                        try {
                            coroutineScope {
                                val repeater = if (def.repeat) launch {
                                    delay(style.repeatDelayMs)
                                    var n = 1
                                    while (true) { onKey(def, true, n++); delay(55) }
                                } else null
                                tryAwaitRelease()
                                repeater?.cancel()
                            }
                        } finally {
                            pressed = false
                            onKey(def, false, 0)
                        }
                    })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The other character of the key (what Shift types) as a small hint in the corner, so you know what you will get.
        val alt = if (!shift && def.mod == null && def.special == null && !isLetter) altHint(def) else null
        if (alt != null) Text(
            alt, color = fg.copy(alpha = 0.55f), fontSize = (fs.value * 0.62f).sp, maxLines = 1,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 1.dp, end = 3.dp),
        )
        Text(label, color = fg, fontSize = if (def.label.length > 3 && def.text == null) (fs.value * 0.8f).sp else fs, fontWeight = if (def.mod != null) FontWeight.SemiBold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1)
    }
}

/** How the keyboard looks and feels, from the settings. */
internal data class KbStyle(
    val keyHeightDp: Int, val opacity: Float, val cornerDp: Int, val haptics: Boolean, val repeatDelayMs: Long,
    val showFn: Boolean, val showNav: Boolean, val extra: String = "", val swapCapsCtrl: Boolean = false, val custom: String = "",
)

/** What the extra panels of the keyboard can do. */
internal class KbTools(
    val side: Int,
    val onSide: (Int) -> Unit,
    val onSize: (Int) -> Unit,
    val transform: ((EditState) -> EditState?) -> Unit,
    val command: (Char) -> Unit,
)

/** A strip to slide a finger on: the caret follows by letters, words or lines, selecting when asked to. */
@Composable
private fun CursorPad(tools: KbTools, fs: TextUnit) {
    var unit by remember { mutableStateOf(CaretUnit.CHAR) }
    var selecting by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(tools)
    fun step(by: CaretUnit, times: Int) = latest.transform { TextMoves.move(it, by, times, selecting) }
    val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Toggle(stringResource(R.string.pad_char), unit == CaretUnit.CHAR, fs) { unit = CaretUnit.CHAR }
        Toggle(stringResource(R.string.pad_word), unit == CaretUnit.WORD, fs) { unit = CaretUnit.WORD }
        Toggle(stringResource(R.string.pad_line), unit == CaretUnit.LINE, fs) { unit = CaretUnit.LINE }
        Toggle(stringResource(R.string.kb_select), selecting, fs) { selecting = !selecting }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Toggle("◀", false, fs) { step(unit, -1) }
        Box(
            Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerHighest)
                .pointerInput(unit) {
                    val stepX = (if (unit == CaretUnit.CHAR) 14.dp else 30.dp).toPx()
                    val stepY = 30.dp.toPx()
                    var x = 0f
                    var y = 0f
                    detectDragGestures(onDragStart = { x = 0f; y = 0f }) { change, amount ->
                        change.consume()
                        x += amount.x
                        y += amount.y
                        val across = (x / stepX).toInt()
                        val down = (y / stepY).toInt()
                        // By lines, sliding sideways still goes letter by letter.
                        if (across != 0) { x -= across * stepX; step(if (unit == CaretUnit.LINE) CaretUnit.CHAR else unit, across) }
                        if (down != 0) { y -= down * stepY; step(CaretUnit.LINE, down) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Text("✥", color = c.outline, fontSize = (fs.value * 2).sp) }
        Toggle("▶", false, fs) { step(unit, 1) }
    }
}

/** The clipboard history inside the keyboard: tap to type it, keep the ones used often. */
@Composable
private fun ClipList(history: List<String>, fs: TextUnit, onPasteLast: () -> Boolean, onPasteText: (String) -> Boolean) {
    val context = LocalContext.current
    val kept by remember { com.appname.onehand.core.actions.ClipboardHistory.pinned(context) }.collectAsStateWithLifecycle()
    val pins = kept.orEmpty()
    val c = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Toggle(stringResource(R.string.shelf_paste), true, fs) { onPasteLast() }
        Toggle(stringResource(R.string.clip_clear), false, fs) { com.appname.onehand.core.actions.ClipboardHistory.clear() }
    }
    val all = pins + history.filter { it !in pins }.take(20)
    if (all.isEmpty()) Text(stringResource(R.string.clip_empty), color = c.outline, fontSize = fs)
    else Column(Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        all.forEach { clip ->
            key(clip) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.surfaceContainerHighest)
                            .pointerInput(Unit) { detectTapGestures { onPasteText(clip) } }.padding(horizontal = 10.dp, vertical = 7.dp),
                    ) { Text(clip.replace('\n', ' '), color = c.onSurface, fontSize = fs, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    Toggle("📌", clip in pins, fs) { com.appname.onehand.core.actions.ClipboardHistory.togglePin(context, clip) }
                    if (clip !in pins) Toggle("✕", false, fs) { com.appname.onehand.core.actions.ClipboardHistory.remove(clip) }
                }
            }
        }
    }
}

/** What Shift types on this key, shown small on the key; null when it adds nothing. */
private fun altHint(def: KeyDef): String? {
    val raw = def.shiftedText ?: def.shifted ?: return null
    if (raw.isEmpty() || raw == def.label || raw.length > 2) return null
    // A lone combining mark (Arabic diacritics) needs a base to be visible.
    return if (Character.getType(raw[0]) == Character.NON_SPACING_MARK.toInt()) "\u25CC$raw" else raw
}
