package com.appname.onehand.core.overlay

import android.content.Context
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy

/**
 * Hosts Compose content and remembers where the finger is on the *screen*. A window that follows the finger
 * must not measure the finger inside itself: that position lags behind the window and makes it shake left and right.
 */
class TrackingComposeView(context: Context) : FrameLayout(context) {
    private val compose = ComposeView(context).also { addView(it, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT) }

    var rawX = 0f
        private set
    var rawY = 0f
        private set

    fun setViewCompositionStrategy(strategy: ViewCompositionStrategy) = compose.setViewCompositionStrategy(strategy)

    fun setContent(content: @Composable () -> Unit) = compose.setContent(content)

    /** Drags from other apps, taken by the window itself before the content can swallow them. */
    var dragHandler: android.view.View.OnDragListener? = null

    override fun dispatchDragEvent(event: android.view.DragEvent): Boolean =
        dragHandler?.onDrag(this, event) ?: super.dispatchDragEvent(event)

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        rawX = ev.rawX
        rawY = ev.rawY
        return super.dispatchTouchEvent(ev)
    }
}
