package com.appname.onehand.core.overlay

import android.content.Context
import com.appname.onehand.core.model.DocSet
import com.appname.onehand.core.model.ShelfItem
import com.appname.onehand.core.model.TextDoc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.UUID

/** The documents of the text editor, kept in a file of the app. */
internal object DocStore {
    private val state = MutableStateFlow(DocSet())
    val docs: StateFlow<DocSet> = state
    private var loaded = false

    private fun file(context: Context) = File(context.filesDir, "docs.json")

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        state.value = DocSet.decode(runCatching { file(context).readText() }.getOrNull())
        loaded = true
    }

    @Synchronized
    private fun commit(context: Context, next: DocSet) {
        if (next == state.value) return
        state.value = next
        // Written next to the real file first, so a crash half way never loses the documents.
        runCatching {
            val temp = File(context.filesDir, "docs.json.tmp")
            temp.writeText(DocSet.encode(next))
            temp.renameTo(file(context))
        }
    }

    fun add(context: Context, text: String = "", title: String = "", shelfId: String = "") {
        load(context)
        commit(context, state.value.add(TextDoc(UUID.randomUUID().toString(), title, text, System.currentTimeMillis(), shelfId)))
    }

    /** The tab of this shelf text, made when there is none yet. */
    fun openShelfText(context: Context, item: ShelfItem) {
        load(context)
        val open = state.value.docs.firstOrNull { it.shelfId == item.id }
        if (open == null) add(context, item.text, shelfId = item.id)
        else {
            edit(context, open.id, item.text, keep = true)
            select(context, open.id)
        }
    }

    /** At least one tab to type in. */
    fun ensure(context: Context) {
        load(context)
        if (state.value.docs.isEmpty()) add(context)
    }

    fun edit(context: Context, id: String, text: String, keep: Boolean = false) {
        load(context)
        val old = state.value.docs.firstOrNull { it.id == id } ?: return
        if (old.text == text) return
        commit(context, state.value.update(id) { DocSet.edited(it, text, System.currentTimeMillis(), keep) })
        if (old.shelfId.isNotEmpty()) ShelfStore.updateText(context, old.shelfId, text)
    }

    fun select(context: Context, id: String) = commit(context, state.value.copy(active = id))

    fun rename(context: Context, id: String, title: String) = commit(context, state.value.update(id) { it.copy(title = title) })

    fun delete(context: Context, id: String) {
        commit(context, state.value.remove(id))
        ensure(context)
    }
}
