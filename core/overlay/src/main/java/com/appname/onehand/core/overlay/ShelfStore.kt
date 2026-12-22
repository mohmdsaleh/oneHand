package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.appname.onehand.core.model.Shelf
import com.appname.onehand.core.model.ShelfItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID

/** Keeps the shelf on disk, so it survives restarts. Pictures are copied, the original may disappear. */
object ShelfStore {
    private const val MAX_BYTES = 25L * 1024 * 1024

    private val state = MutableStateFlow<List<ShelfItem>>(emptyList())
    val items: StateFlow<List<ShelfItem>> = state
    private var loaded = false

    private fun dir(context: Context) = File(context.filesDir, "shelf").apply { mkdirs() }
    private fun index(context: Context) = File(dir(context), "index.json")

    fun file(context: Context, name: String) = File(dir(context), File(name).name)

    fun uri(context: Context, item: ShelfItem): Uri =
        Uri.parse("content://" + context.packageName + ".shelf/" + Uri.encode(item.file))

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        state.value = Shelf.decode(runCatching { index(context).readText() }.getOrNull())
        loaded = true
    }

    @Synchronized
    private fun commit(context: Context, list: List<ShelfItem>) {
        val kept = list.mapTo(HashSet()) { it.file }
        state.value.filter { it.isImage && it.file !in kept }.forEach { file(context, it.file).delete() }
        state.value = list
        runCatching { index(context).writeText(Shelf.encode(list)) }
    }

    @Synchronized
    fun addText(context: Context, text: String): Boolean {
        if (text.isBlank()) return false
        load(context)
        commit(context, Shelf.add(state.value, ShelfItem(UUID.randomUUID().toString(), text = text, created = System.currentTimeMillis())))
        return true
    }

    fun addBitmap(context: Context, bitmap: Bitmap): Boolean {
        val id = UUID.randomUUID().toString()
        val name = "$id.png"
        val ok = runCatching { file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        if (!ok) { file(context, name).delete(); return false }
        addFile(context, id, name, "image/png")
        return true
    }

    /** Copies a picture another app handed over. */
    fun addImage(context: Context, uri: Uri, mimeHint: String?): Boolean {
        val mime = context.contentResolver.getType(uri) ?: mimeHint ?: "image/*"
        if (!mime.startsWith("image/")) return false
        val id = UUID.randomUUID().toString()
        val ext = when (mime) { "image/jpeg" -> "jpg"; "image/webp" -> "webp"; "image/gif" -> "gif"; else -> "png" }
        val name = "$id.$ext"
        val target = file(context, name)
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                target.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_BYTES)
                        out.write(buffer, 0, n)
                    }
                    total > 0
                }
            }
        }.getOrDefault(false)
        if (!ok) { target.delete(); return false }
        addFile(context, id, name, mime)
        return true
    }

    @Synchronized
    private fun addFile(context: Context, id: String, name: String, mime: String) {
        load(context)
        commit(context, Shelf.add(state.value, ShelfItem(id, file = name, mime = mime, created = System.currentTimeMillis())))
    }

    @Synchronized
    fun updateText(context: Context, id: String, text: String) {
        if (text.isBlank()) return
        load(context)
        commit(context, state.value.map { if (it.id == id && !it.isImage) it.copy(text = text) else it })
    }

    @Synchronized
    fun remove(context: Context, ids: Set<String>) = commit(context, state.value.filterNot { it.id in ids })

    @Synchronized
    fun togglePin(context: Context, id: String) = commit(context, Shelf.togglePin(state.value, id))

    @Synchronized
    fun clearAll(context: Context) = commit(context, emptyList())

    /** Empties the shelf but keeps what was pinned. */
    @Synchronized
    fun clearUnpinned(context: Context) = commit(context, state.value.filter { it.pinned })
}
