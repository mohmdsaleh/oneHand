package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInbox
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.ClipboardHistory
import kotlinx.coroutines.flow.MutableStateFlow

/** Collect mode: while it is on, whatever is copied or screenshotted goes to the shelf. */
internal object CollectMode {
    val active = MutableStateFlow(false)
    val count = MutableStateFlow(0)
}

/**
 * Android only lets a focused window read the clipboard. This puts a one-pixel window up for a moment, reads,
 * and takes it away again; the keyboard of the app underneath stays where it is.
 */
internal class ClipboardGrabber(
    private val service: Context,
    private val wm: WindowManager,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
) {
    private val main = Handler(Looper.getMainLooper())
    private var probe: View? = null

    fun grab(done: (ClipData?) -> Unit) {
        if (probe != null) return
        val view = View(service)
        val p = params(
            1, 1,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        if (runCatching { wm.addView(view, p) }.isFailure) return
        probe = view
        main.postDelayed({
            val clip = runCatching { service.getSystemService(ClipboardManager::class.java)?.primaryClip }.getOrNull()
            // Passwords are marked as sensitive by the app that copied them; those are left alone.
            val secret = clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
            if (!secret) ClipboardHistory.capture(service)
            runCatching { wm.removeViewImmediate(view) }
            probe = null
            done(clip.takeUnless { secret })
        }, 220)
    }
}

/** Runs collect mode and its small counter bubble: tap to take the clipboard now, hold to stop. */
internal class ShelfCollector(
    private val ui: Context,
    private val service: Context,
    private val wm: WindowManager,
    private val scheme: () -> ColorScheme,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val lifecycle: OverlayLifecycleOwner,
    private val grabber: ClipboardGrabber,
) {
    private val main = Handler(Looper.getMainLooper())
    private var bubble: View? = null
    private var last: String? = null

    fun toggle() = if (CollectMode.active.value) stop() else start()

    fun start() {
        if (CollectMode.active.value) return
        CollectMode.active.value = true
        CollectMode.count.value = 0
        // Remember what is on the clipboard already, so only what is copied from now on is collected.
        grabber.grab { last = signature(it) }
        val view = TrackingComposeView(ui).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { MaterialTheme(colorScheme = scheme()) { Bubble() } }
        }
        lifecycle.attach(view)
        val p = params(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply {
            gravity = Gravity.TOP or Gravity.RIGHT
            x = (8 * ui.resources.displayMetrics.density).toInt()
            y = (72 * ui.resources.displayMetrics.density).toInt()
        }
        runCatching { wm.addView(view, p); bubble = view }
        Toast.makeText(service, R.string.collect_started, Toast.LENGTH_LONG).show()
    }

    fun stop() {
        if (!CollectMode.active.value) return
        CollectMode.active.value = false
        // Posted: stopping is asked for by the bubble itself.
        val view = bubble
        bubble = null
        if (view != null) main.post { runCatching { wm.removeViewImmediate(view) } }
        Toast.makeText(service, service.getString(R.string.collect_stopped, CollectMode.count.value), Toast.LENGTH_SHORT).show()
    }

    /** The app underneath looks like it just copied something. */
    fun copyDetected() {
        main.removeCallbacks(take)
        main.postDelayed(take, 450)
    }

    private val take = Runnable { grabNow(false) }

    private fun grabNow(asked: Boolean) {
        grabber.grab { clip ->
            val sig = signature(clip)
            if (!CollectMode.active.value) return@grab
            if (clip == null || sig == null || (sig == last && !asked)) return@grab
            last = sig
            add(clip)
        }
    }

    private fun add(clip: ClipData) {
        val app = service.applicationContext
        val source = ShelfStore.currentSource()
        Thread {
            var added = 0
            for (i in 0 until minOf(clip.itemCount, 10)) {
                val entry = clip.getItemAt(i)
                val uri = entry.uri
                if (uri != null && uri.scheme == "content" && uri.authority != app.packageName + ".shelf" &&
                    ShelfStore.addUri(app, uri, null, source)
                ) added++
                else entry.text?.toString()?.let { if (ShelfStore.addText(app, it, source)) added++ }
            }
            main.post { CollectMode.count.value += added }
        }.start()
    }

    fun screenshot(bitmap: android.graphics.Bitmap) {
        if (!CollectMode.active.value) return
        val app = service.applicationContext
        val source = ShelfStore.currentSource()
        Thread { if (ShelfStore.addBitmap(app, bitmap, source)) main.post { CollectMode.count.value++ } }.start()
    }

    private fun signature(clip: ClipData?): String? {
        if (clip == null || clip.itemCount == 0) return null
        val first = clip.getItemAt(0)
        return first.uri?.toString() ?: first.text?.toString()
    }

    @OptIn(ExperimentalFoundationApi::class)
    @androidx.compose.runtime.Composable
    private fun Bubble() {
        val count by CollectMode.count.collectAsState()
        Surface(
            shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primary, shadowElevation = 6.dp,
            modifier = Modifier.combinedClickable(onClick = { grabNow(true) }, onLongClick = { stop() }),
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AllInbox, stringResource(R.string.collect_mode), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                Text("$count", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
