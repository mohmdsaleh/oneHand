package com.appname.onehand.core.overlay

import android.accessibilityservice.AccessibilityService
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.appname.onehand.core.actions.MouseInjector
import com.appname.onehand.core.data.AppLog
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.MouseButton
import com.appname.onehand.core.model.MouseCommand
import com.appname.onehand.core.model.SizeContext

/**
 * The virtual mouse: a pointer drawn over everything, a touchpad window to drive it, and the
 * [MouseInjector] that sends real mouse events to wherever the pointer is.
 *
 * Keep the pointer outside the pad window: an event sent to a spot under the pad would reach the pad.
 */
class MouseController(
    private val service: AccessibilityService,
    private val wm: WindowManager,
    private val injector: MouseInjector,
    private val settings: () -> AppSettings,
    private val scheme: () -> ColorScheme,
    private val sizes: () -> SizeContext,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val toggleKeyboard: () -> Unit = {},
    /** Modifier state of the on-screen keyboard, sent with every pointer press. */
    private val keyMeta: () -> Int = { 0 },
    /** The app in front, whose input profile applies. */
    private val currentPackage: () -> String? = { null },
    /** Three-finger swipe: switch app, Recents or Home. */
    private val onSwipe: (com.appname.onehand.core.model.SwipeDir) -> Unit = {},
    /** Remembered top-left of the pad on this screen, and where to store it. */
    private val savedPos: () -> Pair<Int, Int>? = { null },
    private val savePos: (Int, Int) -> Unit = { _, _ -> },
    /** Remembered size (width, height in pixels) and transparency (percent) of the pad on this screen. */
    private val savedSize: () -> Pair<Int, Int>? = { null },
    private val saveSize: (Int, Int) -> Unit = { _, _ -> },
    private val savedOpacity: () -> Int? = { null },
    private val saveOpacity: (Int) -> Unit = {},
) : MousePadListener {
    private var cursor: CursorView? = null
    private var pad: MousePadView? = null
    private var padParams: WindowManager.LayoutParams? = null
    private var x = 0f
    private var y = 0f
    private val density: Float get() = service.resources.displayMetrics.density

    val isShown: Boolean get() = pad != null

    fun toggle() = if (isShown) hide() else show()

    fun show() {
        if (isShown) return
        val (sw, sh) = screen()
        val s = settings()
        val sz = sizes()
        val c = scheme()
        val d = density

        val cursorView = CursorView(service, sz.dp(s.mouseCursorSizeDp).coerceAtLeast(12f) * d, c.primary.toArgb(), s.cursorShape, s.cursorTrail)
        x = sw / 2f
        y = sh / 2f
        cursorView.moveTo(x, y)

        val colors = MousePadColors(
            surface = c.surfaceContainerHigh.toArgb(),
            pad = c.surfaceContainerHighest.toArgb(),
            outline = c.outline.toArgb(),
            text = c.onSurface.toArgb(),
            accent = c.primary.toArgb(),
            onAccent = c.onPrimary.toArgb(),
            danger = c.error.toArgb(),
        )
        val labels = MousePadView.Labels(
            service.getString(R.string.mouse_left), service.getString(R.string.mouse_right),
            service.getString(R.string.mouse_hint), service.getString(R.string.mouse_close),
            service.getString(R.string.mouse_middle), service.getString(R.string.mouse_lock), service.getString(R.string.mouse_keys),
            service.getString(R.string.mouse_back), service.getString(R.string.mouse_forward),
        )
        val padView = MousePadView(
            service, colors, labels, this,
            speed = { settings().inputFor(currentPackage()).speedPercent / 100f },
            scrollSpeed = { settings().inputFor(currentPackage()).scrollPercent / 100f },
            natural = { settings().inputFor(currentPackage()).naturalScroll },
            cornerTaps = { settings().mouseCornerTaps },
            threeFingerSwipe = { settings().mouseThreeFingerSwipe },
            acceleration = { settings().mouseAccelerationPercent / 100f },
            tapToClick = { settings().mouseTapToClick },
            haptics = { settings().mouseHaptics },
            showSideRow = s.mouseShowSideRow,
        ).apply { alpha = (savedOpacity() ?: s.mousePadOpacityPercent).coerceIn(30, 100) / 100f }

        val savedWh = savedSize()
        val padW = (savedWh?.first ?: (sz.dp(s.mousePadWidthDp) * d).toInt()).coerceIn((200 * d).toInt(), sw - (16 * d).toInt())
        val padH = (savedWh?.second ?: (sz.dp(s.mousePadHeightDp) * d).toInt()).coerceIn((150 * d).toInt(), sh - (16 * d).toInt())

        val cursorParams = params(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        val padLp = params(
            padW, padH,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            val saved = savedPos()
            this.x = (saved?.first ?: ((sw - padW) / 2)).coerceIn(0, (sw - padW).coerceAtLeast(0))
            this.y = (saved?.second ?: (sh - padH - 72 * d).toInt()).coerceIn(0, (sh - padH).coerceAtLeast(0))
        }
        runCatching {
            wm.addView(cursorView, cursorParams)
            wm.addView(padView, padLp)
            cursor = cursorView
            pad = padView
            padParams = padLp
            injector.move(x, y)
        }.onFailure {
            AppLog.log("Mouse", "Windows failed: ${it.message}")
            runCatching { wm.removeViewImmediate(cursorView) }
            cursor = null
            pad = null
        }
    }

    fun hide() {
        padParams?.let { savePos(it.x, it.y) }
        pad?.release()
        injector.padMeta = 0
        injector.releaseAll(x, y)
        pad?.let { runCatching { wm.removeViewImmediate(it) } }
        cursor?.let { runCatching { wm.removeViewImmediate(it) } }
        pad = null
        cursor = null
        padParams = null
    }

    // ------------------------------------------------------------------ MousePadListener

    override fun onCommands(commands: List<MouseCommand>) {
        val (sw, sh) = screen()
        for (c in commands) {
            when (c) {
                is MouseCommand.Move -> {
                    x = (x + c.dx).coerceIn(0f, (sw - 1).toFloat())
                    y = (y + c.dy).coerceIn(0f, (sh - 1).toFloat())
                    cursor?.moveTo(x, y)
                    injector.move(x, y)
                }

                is MouseCommand.Down -> press(c.button)
                is MouseCommand.Up -> release(c.button)
                is MouseCommand.Scroll -> injector.scroll(c.h, c.v, x, y)
                is MouseCommand.Zoom -> zoom(c.notches)
                is MouseCommand.Swipe -> onSwipe(c.dir)
            }
        }
    }

    /** Pinch zoom as a real Ctrl + wheel, which is what browsers, maps and editors zoom with. */
    private fun zoom(notches: Float) {
        val held = keyMeta() and CTRL_MASK != 0
        if (!held) injector.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, true, CTRL_MASK)
        injector.scroll(0f, notches, x, y)
        if (!held) injector.key(com.appname.onehand.core.model.Keys.CTRL_LEFT, false, 0)
    }

    override fun onKeyboard() = toggleKeyboard()

    override fun onModifiers(meta: Int) { injector.padMeta = meta }

    override fun onButton(button: MouseButton, down: Boolean) = if (down) press(button) else release(button)

    private fun press(button: MouseButton) {
        cursor?.isDown = true
        injector.press(button, x, y)
    }

    private fun release(button: MouseButton) {
        cursor?.isDown = false
        injector.release(button, x, y)
    }

    override fun onMoveWindow(dx: Float, dy: Float) {
        val view = pad ?: return
        val lp = padParams ?: return
        val (sw, sh) = screen()
        lp.x = (lp.x + dx).toInt().coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = (lp.y + dy).toInt().coerceIn(0, (sh - lp.height).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, lp) }
    }

    override fun onResizeWindow(dw: Float, dh: Float) {
        val view = pad ?: return
        val lp = padParams ?: return
        val (sw, sh) = screen()
        lp.width = (lp.width + dw).toInt().coerceIn((200 * density).toInt(), (sw - lp.x).coerceAtLeast((200 * density).toInt()))
        lp.height = (lp.height + dh).toInt().coerceIn((150 * density).toInt(), (sh - lp.y).coerceAtLeast((150 * density).toInt()))
        runCatching { wm.updateViewLayout(view, lp) }
    }

    override fun onResizeEnd() {
        padParams?.let { saveSize(it.width, it.height) }
    }

    override fun onOpacity() {
        val view = pad ?: return
        val now = (view.alpha * 100).toInt()
        val next = when { now > 85 -> 80; now > 65 -> 60; now > 45 -> 40; else -> 100 }
        view.alpha = next / 100f
        saveOpacity(next)
    }

    override fun onClose() = hide()

    private companion object {
        const val CTRL_MASK = 0x1000 or 0x2000
    }
}
