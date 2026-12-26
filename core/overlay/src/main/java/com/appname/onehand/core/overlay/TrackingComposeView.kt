package com.appname.onehand.core.overlay

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy

/**
 * Hosts Compose content and remembers where the finger is on the *screen*. A window that follows the finger
 * must not measure the finger inside itself: that position lags behind the window and makes it shake left and right.
 * It is also where a window takes the mouse and the keyboard, as on DeX.
 */
class TrackingComposeView(context: Context) : FrameLayout(context) {
    private val compose = ComposeView(context).also { addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    var rawX = 0f
        private set
    var rawY = 0f
        private set
    /** Ctrl, Shift and the like as they were at the last touch. */
    var metaState = 0
        private set

    fun setViewCompositionStrategy(strategy: ViewCompositionStrategy) = compose.setViewCompositionStrategy(strategy)

    fun setContent(content: @Composable () -> Unit) = compose.setContent(content)

    /** Drags from other apps, taken by the window itself before the content can swallow them. */
    var dragHandler: android.view.View.OnDragListener? = null

    /** The mouse wheel over the window; true when it was used. */
    var scrollHandler: ((MotionEvent) -> Boolean)? = null

    /** A right or middle mouse button pressed on the window; true when it was used. */
    var buttonHandler: ((button: Int) -> Boolean)? = null

    /** Keys taken before the content, such as arrows that would otherwise only move the focus. */
    var earlyKeys: ((KeyEvent) -> Boolean)? = null

    /** Keys the content did not use itself. */
    var keyHandler: ((KeyEvent) -> Boolean)? = null

    /** The pointer to show over a place of the window (a system [PointerIcon] type), or null for the usual one. */
    var iconAt: ((x: Float, y: Float) -> Int?)? = null

    private var taken = false

    override fun dispatchDragEvent(event: android.view.DragEvent): Boolean =
        dragHandler?.onDrag(this, event) ?: super.dispatchDragEvent(event)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        rawX = ev.rawX
        rawY = ev.rawY
        metaState = ev.metaState
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            val button = ev.buttonState and (MotionEvent.BUTTON_SECONDARY or MotionEvent.BUTTON_TERTIARY)
            taken = button != 0 && buttonHandler?.invoke(button) == true
        }
        if (taken) return true
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_SCROLL && scrollHandler?.invoke(event) == true) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        earlyKeys?.invoke(event) == true || super.dispatchKeyEvent(event) || keyHandler?.invoke(event) == true

    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? {
        val type = iconAt?.invoke(event.getX(pointerIndex), event.getY(pointerIndex))
        return if (type != null) PointerIcon.getSystemIcon(context, type) else super.onResolvePointerIcon(event, pointerIndex)
    }
}
