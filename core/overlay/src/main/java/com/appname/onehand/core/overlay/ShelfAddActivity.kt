package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

/** "Add to shelf" in the share sheet and in the menu of selected text. Saves and closes. */
class ShelfAddActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val incoming = intent
        if (savedInstanceState != null || incoming == null) { finish(); return }
        // The permission to read the shared pictures ends with this screen, so copy first, then close.
        Thread {
            val added = runCatching { save(incoming) }.getOrDefault(0)
            runOnUiThread {
                val message = if (added > 0) R.string.shelf_added else R.string.shelf_add_failed
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
                finish()
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun save(incoming: Intent): Int {
        if (incoming.action == Intent.ACTION_PROCESS_TEXT) {
            val selected = incoming.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            return if (ShelfStore.addText(this, selected, from())) 1 else 0
        }
        val streams: List<Uri> = if (incoming.action == Intent.ACTION_SEND_MULTIPLE) {
            incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        } else {
            listOfNotNull(incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        }
        // Only content of other apps; a file path could point back into this app's own data.
        var added = streams.filter { it.scheme == "content" && it.authority != "$packageName.shelf" }
            .take(MAX_AT_ONCE).count { ShelfStore.addUri(this, it, incoming.type, from()) }
        val text = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        // A file often comes with a caption; on its own it is not worth an item of its own.
        if ((streams.isEmpty() || added == 0) && ShelfStore.addText(this, text, from())) added++
        return added
    }

    /** Label of the app that shared, as far as Android tells. */
    private fun from(): String = runCatching {
        val pkg = referrer?.takeIf { it.scheme == "android-app" }?.host ?: return ""
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault("")

    private companion object {
        const val MAX_AT_ONCE = 20
    }
}
