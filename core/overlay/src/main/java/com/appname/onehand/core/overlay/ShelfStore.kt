package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.appname.onehand.core.model.Shelf
import com.appname.onehand.core.model.ShelfFolder
import com.appname.onehand.core.model.ShelfFolders
import com.appname.onehand.core.model.ShelfItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID

/** Keeps the shelf on disk, so it survives restarts. Files are copied, the original may disappear. */
object ShelfStore {
    private const val MAX_BYTES = 100L * 1024 * 1024
    private const val PREFS = "shelf"
    private const val KEY_DAYS = "auto_delete_days"

    private val state = MutableStateFlow<List<ShelfItem>>(emptyList())
    val items: StateFlow<List<ShelfItem>> = state

    private val folderState = MutableStateFlow<List<ShelfFolder>>(emptyList())
    val folders: StateFlow<List<ShelfFolder>> = folderState

    /** The last thing deleted; its files stay on disk until the next deletion, so it can be brought back. */
    private val trash = MutableStateFlow<List<ShelfItem>>(emptyList())
    val deleted: StateFlow<List<ShelfItem>> = trash

    /** Name of the app in front, recorded with what is collected. Set by the overlay. */
    @Volatile var currentSource: () -> String = { "" }

    private var loaded = false

    private fun dir(context: Context) = File(context.filesDir, "shelf").apply { mkdirs() }
    private fun index(context: Context) = File(dir(context), "index.json")
    private fun folderIndex(context: Context) = File(dir(context), "folders.json")
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun file(context: Context, name: String) = File(dir(context), File(name).name)

    fun uri(context: Context, item: ShelfItem): Uri =
        Uri.parse("content://" + context.packageName + ".shelf/" + Uri.encode(item.file))

    /** Days after which unpinned items are removed; 0 keeps them. */
    fun autoDays(context: Context): Int = prefs(context).getInt(KEY_DAYS, 0)

    fun setAutoDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_DAYS, days).apply()
        expire(context)
    }

    @Synchronized
    fun load(context: Context) {
        if (!loaded) {
            val raw = runCatching { index(context).readText() }.getOrNull()
            state.value = Shelf.decode(raw)
            folderState.value = ShelfFolders.decode(runCatching { folderIndex(context).readText() }.getOrNull())
            loaded = true
            // Files left over from a deletion that could not be undone any more.
            // Only when the index was read well: a damaged one must not take every file with it.
            if (state.value.isNotEmpty() || raw?.trim() == "[]") {
                val kept = state.value.mapTo(HashSet()) { it.file }
                dir(context).listFiles()?.filter { it.name != "index.json" && it.name != "folders.json" && it.name !in kept }
                    ?.forEach { it.delete() }
            }
        }
        expire(context)
    }

    @Synchronized
    private fun expire(context: Context) {
        if (!loaded) return
        val old = Shelf.expired(state.value, System.currentTimeMillis(), autoDays(context))
        if (old.isEmpty()) return
        state.value.filter { it.id in old && !it.isText }.forEach { file(context, it.file).delete() }
        commit(context, state.value.filterNot { it.id in old })
    }

    @Synchronized
    private fun commit(context: Context, list: List<ShelfItem>) {
        state.value = list
        runCatching { index(context).writeText(Shelf.encode(list)) }
    }

    @Synchronized
    private fun put(context: Context, item: ShelfItem) {
        load(context)
        val next = Shelf.add(state.value, item)
        // What fell off the full shelf is gone for good.
        val kept = next.mapTo(HashSet()) { it.id }
        state.value.filter { it.id !in kept && !it.isText }.forEach { file(context, it.file).delete() }
        commit(context, next)
    }

    fun addText(context: Context, text: String, source: String = currentSource(), group: String = ""): Boolean {
        if (text.isBlank()) return false
        put(context, ShelfItem(UUID.randomUUID().toString(), text = text, created = System.currentTimeMillis(), source = source, group = group))
        return true
    }

    fun addBitmap(context: Context, bitmap: Bitmap, source: String = currentSource(), group: String = ""): Boolean {
        load(context)
        val id = UUID.randomUUID().toString()
        val name = "$id.png"
        val ok = runCatching { file(context, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)
        if (!ok) { file(context, name).delete(); return false }
        put(context, ShelfItem(id, file = name, mime = "image/png", created = System.currentTimeMillis(), source = source, group = group))
        return true
    }

    private fun displayName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()

    /** Copies a picture, document, sound or video another app handed over. */
    fun addUri(context: Context, uri: Uri, mimeHint: String?, source: String = currentSource(), group: String = ""): Boolean {
        load(context)
        val given = context.contentResolver.getType(uri) ?: mimeHint
        val shown = displayName(context, uri).take(120)
        val fromName = MimeTypeMap.getSingleton().getMimeTypeFromExtension(shown.substringAfterLast('.', "").lowercase())
        val mime = given?.takeIf { '*' !in it } ?: fromName ?: "application/octet-stream"
        val id = UUID.randomUUID().toString()
        val ext = shown.substringAfterLast('.', "").lowercase().takeIf { it.length in 1..8 && it.all(Char::isLetterOrDigit) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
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
        put(context, ShelfItem(id, file = name, mime = mime, created = System.currentTimeMillis(), name = shown, source = source, group = group))
        return true
    }

    @Synchronized
    fun updateText(context: Context, id: String, text: String) {
        if (text.isBlank()) return
        load(context)
        if (state.value.none { it.id == id && it.isText && it.text != text }) return
        commit(context, state.value.map { if (it.id == id && it.isText) it.copy(text = text) else it })
    }

    /** Deletes, keeping this one deletion around for [undo]. */
    @Synchronized
    fun remove(context: Context, ids: Set<String>) {
        load(context)
        val gone = state.value.filter { it.id in ids }
        if (gone.isEmpty()) return
        purge(context)
        commit(context, state.value.filterNot { it.id in ids })
        trash.value = gone
    }

    @Synchronized
    fun undo(context: Context) {
        val back = trash.value
        if (back.isEmpty()) return
        trash.value = emptyList()
        commit(context, Shelf.restore(state.value, back))
    }

    /** Makes the last deletion final. */
    @Synchronized
    fun purge(context: Context) {
        val kept = state.value.mapTo(HashSet()) { it.file }
        trash.value.filter { !it.isText && it.file !in kept }.forEach { file(context, it.file).delete() }
        trash.value = emptyList()
    }

    @Synchronized
    fun rename(context: Context, id: String, name: String) = commit(context, Shelf.rename(state.value, id, name))

    fun togglePin(context: Context, id: String) = commit(context, Shelf.togglePin(state.value, id))

    fun clearAll(context: Context) = remove(context, state.value.mapTo(HashSet()) { it.id })

    /** Empties the shelf but keeps what was pinned. */
    fun clearUnpinned(context: Context) = remove(context, state.value.filterNot { it.pinned }.mapTo(HashSet()) { it.id })

    @Synchronized
    fun move(context: Context, ids: Set<String>, group: String) {
        load(context)
        commit(context, Shelf.move(state.value, ids, group))
    }

    @Synchronized
    fun saveFolder(context: Context, folder: ShelfFolder) {
        load(context)
        val list = folderState.value
        val next = if (list.any { it.id == folder.id }) list.map { if (it.id == folder.id) folder else it }
        else (list + folder).take(ShelfFolders.MAX)
        folderState.value = next
        runCatching { folderIndex(context).writeText(ShelfFolders.encode(next)) }
    }

    /** Removes the folder; what was in it stays on the shelf. */
    @Synchronized
    fun deleteFolder(context: Context, id: String) {
        load(context)
        folderState.value = folderState.value.filterNot { it.id == id }
        runCatching { folderIndex(context).writeText(ShelfFolders.encode(folderState.value)) }
        commit(context, state.value.map { if (it.group == id) it.copy(group = "") else it })
    }
}
