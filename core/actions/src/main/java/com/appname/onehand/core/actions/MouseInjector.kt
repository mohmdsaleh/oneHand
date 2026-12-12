package com.appname.onehand.core.actions

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import com.appname.onehand.core.model.MouseButton
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A virtual mouse. It sends genuine mouse events (source MOUSE, tool type MOUSE, hover moves, button
 * press and release, wheel) through Shizuku, so apps see a real mouse and not a finger. Events are
 * sent from a worker thread and pointer moves are merged, so a fast finger never queues up.
 *
 * The system draws no pointer for injected events; the overlay draws one at the same position.
 */
@Singleton
class MouseInjector @Inject constructor(private val shell: ShizukuShell) {
    private val thread = HandlerThread("mouse-input").apply { start() }
    private val handler = Handler(thread.looper)
    private val movePosted = AtomicBoolean(false)

    /** Meta state (Ctrl, Shift, Alt, Win) of the on-screen keyboard; mouse events carry it, so Ctrl+click works. */
    @Volatile var meta = 0

    /** Ctrl/Shift tapped on the mouse pad itself; added to the keyboard's meta on pointer events. */
    @Volatile var padMeta = 0

    @Volatile private var moveX = 0f
    @Volatile private var moveY = 0f

    // Only touched on the worker thread.
    private var buttons = 0
    private var downTime = 0L
    private var deviceId = 0

    val available: Boolean get() = shell.isGranted()

    init {
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("") }
        handler.post {
            deviceId = InputDevice.getDeviceIds().firstOrNull { id ->
                InputDevice.getDevice(id)?.supportsSource(InputDevice.SOURCE_MOUSE) == true
            } ?: 0
        }
    }

    /** Moves the pointer to ([x],[y]) in screen pixels: a hover move, or a drag while a button is held. */
    fun move(x: Float, y: Float) {
        moveX = x
        moveY = y
        if (movePosted.compareAndSet(false, true)) {
            handler.post {
                movePosted.set(false)
                send(if (buttons == 0) MotionEvent.ACTION_HOVER_MOVE else MotionEvent.ACTION_MOVE, moveX, moveY)
            }
        }
    }

    fun press(button: MouseButton, x: Float, y: Float) {
        handler.post {
            val first = buttons == 0
            buttons = buttons or button.androidMask()
            if (first) downTime = SystemClock.uptimeMillis()
            if (first) send(MotionEvent.ACTION_DOWN, x, y)
            send(MotionEvent.ACTION_BUTTON_PRESS, x, y, actionButton = button.androidMask())
        }
    }

    fun release(button: MouseButton, x: Float, y: Float) {
        handler.post {
            if (buttons and button.androidMask() == 0) return@post
            buttons = buttons and button.androidMask().inv()
            send(MotionEvent.ACTION_BUTTON_RELEASE, x, y, actionButton = button.androidMask())
            if (buttons == 0) {
                send(MotionEvent.ACTION_UP, x, y)
                send(MotionEvent.ACTION_HOVER_MOVE, x, y)
            }
        }
    }

    /** Wheel movement in notches at ([x],[y]); positive [v] = wheel up, positive [h] = wheel right. */
    fun scroll(h: Float, v: Float, x: Float, y: Float) {
        handler.post { send(MotionEvent.ACTION_SCROLL, x, y, scrollH = h, scrollV = v) }
    }

    private val keyDownTimes = HashMap<Int, Long>()

    /** One key event from a keyboard: [down] press or release, [repeat] > 0 for auto-repeat while held. */
    fun key(keyCode: Int, down: Boolean, meta: Int, repeat: Int = 0) {
        handler.post {
            val now = SystemClock.uptimeMillis()
            if (down && repeat == 0) keyDownTimes[keyCode] = now
            val downTime = keyDownTimes[keyCode] ?: now
            if (!down) keyDownTimes.remove(keyCode)
            val event = android.view.KeyEvent(
                downTime, now, if (down) android.view.KeyEvent.ACTION_DOWN else android.view.KeyEvent.ACTION_UP,
                keyCode, repeat, meta, android.view.KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
            )
            shell.injectInputEvent(event)
        }
    }

    /** Lets go of everything that is still held. */
    fun releaseAll(x: Float, y: Float) {
        handler.post {
            if (buttons == 0) return@post
            val held = buttons
            buttons = 0
            send(MotionEvent.ACTION_BUTTON_RELEASE, x, y, actionButton = held)
            send(MotionEvent.ACTION_UP, x, y)
        }
    }

    private fun send(
        action: Int, x: Float, y: Float, actionButton: Int = 0, scrollH: Float = 0f, scrollV: Float = 0f,
    ) {
        val now = SystemClock.uptimeMillis()
        val props = arrayOf(MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        })
        val coords = arrayOf(MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = if (buttons != 0) 1f else 0f
            size = 1f
            if (action == MotionEvent.ACTION_SCROLL) {
                setAxisValue(MotionEvent.AXIS_HSCROLL, scrollH)
                setAxisValue(MotionEvent.AXIS_VSCROLL, scrollV)
            }
        })
        val event = MotionEvent.obtain(
            if (downTime == 0L) now else downTime, now, action, 1, props, coords,
            meta or padMeta, buttons, 1f, 1f, deviceId, 0, InputDevice.SOURCE_MOUSE, 0,
        )
        try {
            if (actionButton != 0) setActionButton(event, actionButton)
            shell.injectInputEvent(event)
        } finally {
            event.recycle()
        }
    }

    /** MotionEvent.setActionButton is hidden, but needed so apps can tell which button changed. */
    private fun setActionButton(event: MotionEvent, button: Int) {
        runCatching {
            MotionEvent::class.java.getMethod("setActionButton", Int::class.javaPrimitiveType).invoke(event, button)
        }
    }

    private fun MouseButton.androidMask(): Int = when (this) {
        MouseButton.LEFT -> MotionEvent.BUTTON_PRIMARY
        MouseButton.RIGHT -> MotionEvent.BUTTON_SECONDARY
        MouseButton.MIDDLE -> MotionEvent.BUTTON_TERTIARY
        MouseButton.BACK -> MotionEvent.BUTTON_BACK
        MouseButton.FORWARD -> MotionEvent.BUTTON_FORWARD
    }
}
