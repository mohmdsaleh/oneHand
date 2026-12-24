package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.DragEvent
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow

/** Taking what is dragged from other apps. */
internal object ShelfDrop {
    /** True while something is held over the shelf window. */
    val hovering = MutableStateFlow(false)

    fun accepts(description: ClipDescription?): Boolean =
        // Everything from outside: what can't be used is reported when it is let go.
        description != null && description.label != "OneHand"

    /** Copies the dropped entries off the main thread, then reports how many were kept. */
    fun take(context: Context, clip: ClipData, done: (added: Int, total: Int) -> Unit) {
        val app = context.applicationContext
        val mime = clip.description.filterMimeTypes("*/*")?.firstOrNull { it != "text/plain" && it != "text/uri-list" }
        Thread {
            var added = 0
            val total = minOf(clip.itemCount, 20)
            for (i in 0 until total) {
                val entry = clip.getItemAt(i)
                val uri = entry.uri
                var ok = false
                if (uri != null && uri.scheme == "content" && uri.authority != app.packageName + ".shelf") {
                    ok = runCatching { ShelfStore.addUri(app, uri, mime) }.getOrDefault(false)
                }
                if (!ok) {
                    val text = entry.text?.toString() ?: entry.htmlText?.let { android.text.Html.fromHtml(it, 0).toString() } ?: uri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString()
                    ok = text != null && ShelfStore.addText(app, text)
                }
                if (ok) added++
            }
            Handler(Looper.getMainLooper()).post { done(added, total) }
        }.start()
    }

    /**
     * For the floating shelf window. Text arrives fully; Android only lets an activity open another app's
     * picture, so a picture that cannot be read is answered with how to receive it.
     */
    fun listener(context: Context) = View.OnDragListener { _, event ->
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED -> accepts(event.clipDescription)
            DragEvent.ACTION_DRAG_ENTERED -> { hovering.value = true; true }
            DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> { hovering.value = false; true }
            DragEvent.ACTION_DROP -> {
                hovering.value = false
                event.clipData?.let { clip ->
                    take(context, clip) { added, total ->
                        val message = if (added == total) R.string.shelf_added else R.string.shelf_drop_blocked
                        Toast.makeText(context, message, if (added == total) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
                        // Open the strip that is allowed to read pictures, so a second drag succeeds.
                        if (added < total) runCatching {
                            context.startActivity(android.content.Intent(context, ShelfDropActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
                true
            }
            else -> true
        }
    }
}

/**
 * A small window at the bottom of the screen to drop pictures and files of other apps on. Being an activity it
 * may ask for permission to read them; the app above stays usable.
 */
class ShelfDropActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val label = TextView(this).apply {
            setText(R.string.shelf_drop_here)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
        }
        val done = Button(this).apply {
            setText(R.string.snip_done)
            setOnClickListener { finish() }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label)
            addView(done)
        }
        setContentView(root)
        setFinishOnTouchOutside(false)
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setGravity(Gravity.BOTTOM)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        window.decorView.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> ShelfDrop.accepts(event.clipDescription)
                DragEvent.ACTION_DRAG_ENTERED -> { label.setText(R.string.shelf_drop_release); true }
                DragEvent.ACTION_DRAG_EXITED -> { label.setText(R.string.shelf_drop_here); true }
                DragEvent.ACTION_DROP -> {
                    val permission = requestDragAndDropPermissions(event)
                    val clip = event.clipData
                    if (clip != null) {
                        ShelfDrop.take(this, clip) { added, _ ->
                            permission?.release()
                            label.text = if (added > 0) getString(R.string.shelf_drop_count, added) else getString(R.string.shelf_add_failed)
                        }
                    }
                    true
                }
                else -> true
            }
        }
    }
}
