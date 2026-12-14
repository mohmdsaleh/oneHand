package com.appname.onehand.core.overlay

import android.content.Context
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
        val width = widthFor(scaleState.intValue)
        val compose = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                MaterialTheme(colorScheme = scheme()) {
                    KeyboardUi(
                        engine = engine, tick = tick.intValue, scale = scaleState.intValue / 100f,
                        style = KbStyle(
                            keyHeightDp = s.keyboardKeyHeightDp, opacity = opacityState.intValue / 100f, cornerDp = s.keyboardCornerDp,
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
                        onCombo = { c -> send(engine.combo(c)) },
                        onDragStart = ::beginDrag,
                        onMove = ::move,
                        onClose = ::hide,
                    )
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
            x = (saved?.first ?: ((sw - width) / 2)).coerceIn(0, (sw - width).coerceAtLeast(0))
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
    private fun onKey(def: KeyDef, down: Boolean, repeat: Int) {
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
            p.width = widthFor(scaleState.intValue)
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
        p.width = widthFor(next)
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
    onCombo: (KeyCombo) -> Unit, onDragStart: () -> Unit, onMove: (Float, Float) -> Unit, onClose: () -> Unit,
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
        }
        if (showShortcuts) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyboardLayout.shortcuts.forEach { sc -> Toggle(sc.label, false, fs) { onCombo(sc) } }
        }
        if (showClips) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Toggle("Paste", true, fs) { onPasteLast() } }
            items(clips.take(12)) { clip -> Toggle(clip.replace('\n', ' ').take(18), false, fs) { onPasteText(clip) } }
        }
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
    Box(
        Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (on) c.primary else c.surfaceContainerHighest)
            .pointerInput(Unit) { detectTapGestures { onClick() } }.padding(horizontal = 12.dp),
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

@Composable
private fun Keycap(
    def: KeyDef, shift: Boolean, mod: ModState, h: Dp, fs: TextUnit, style: KbStyle, modifier: Modifier,
    onKey: (KeyDef, Boolean, Int) -> Unit, onModDown: (com.appname.onehand.core.model.Mod) -> Unit, onModUp: (com.appname.onehand.core.model.Mod) -> Unit,
    onSpecial: (com.appname.onehand.core.model.KeySpecial) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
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
    val label: String = if (shift && shiftedLabel != null) shiftedLabel else def.label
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
    val showFn: Boolean, val showNav: Boolean, val extra: String = "", val swapCapsCtrl: Boolean = false,
)

/** What Shift types on this key, shown small on the key; null when it adds nothing. */
private fun altHint(def: KeyDef): String? {
    val raw = def.shiftedText ?: def.shifted ?: return null
    if (raw.isEmpty() || raw == def.label || raw.length > 2) return null
    // A lone combining mark (Arabic diacritics) needs a base to be visible.
    return if (Character.getType(raw[0]) == Character.NON_SPACING_MARK.toInt()) "\u25CC$raw" else raw
}
