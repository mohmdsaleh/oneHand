package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** An older state of a document. */
@Serializable
data class DocVersion(val time: Long, val text: String)

/** A document of the text editor. [shelfId] ties it to a text of the shelf, which follows its changes. */
@Serializable
data class TextDoc(
    val id: String,
    val title: String = "",
    val text: String = "",
    val updated: Long = 0L,
    val shelfId: String = "",
    val versions: List<DocVersion> = emptyList(),
) {
    /** The given title, or the first words of the text. */
    val label: String
        get() = title.ifBlank { MarkText.plain(text.trim().lineSequence().firstOrNull().orEmpty()).take(18) }
}

/** All documents, in the order of their tabs, and the one in front. */
@Serializable
data class DocSet(val docs: List<TextDoc> = emptyList(), val active: String = "") {
    val current: TextDoc? get() = docs.firstOrNull { it.id == active } ?: docs.lastOrNull()

    fun update(id: String, block: (TextDoc) -> TextDoc): DocSet = copy(docs = docs.map { if (it.id == id) block(it) else it })

    /** A new tab in front. Over [MAX] the oldest document is let go. */
    fun add(doc: TextDoc): DocSet {
        var next = docs + doc
        while (next.size > MAX) {
            val oldest = next.dropLast(1).minByOrNull { it.updated } ?: break
            next = next - oldest
        }
        return DocSet(next, doc.id)
    }

    fun remove(id: String): DocSet {
        val at = docs.indexOfFirst { it.id == id }
        if (at < 0) return this
        val next = docs.filterNot { it.id == id }
        return DocSet(next, if (active == id) next.getOrNull((at - 1).coerceAtLeast(0))?.id.orEmpty() else active)
    }

    companion object {
        const val MAX = 30
        const val MAX_VERSIONS = 20
        private const val VERSION_GAP_MS = 2L * 60 * 1000
        private val json = Json { ignoreUnknownKeys = true }

        fun encode(set: DocSet): String = json.encodeToString(serializer(), set)
        fun decode(raw: String?): DocSet =
            if (raw.isNullOrBlank()) DocSet() else runCatching { json.decodeFromString(serializer(), raw) }.getOrDefault(DocSet())

        /**
         * The document with new text. The state before this round of editing is kept as a version when the last one
         * is more than two minutes old, or at once when [keep] says a big change is about to happen.
         */
        fun edited(doc: TextDoc, text: String, now: Long, keep: Boolean = false): TextDoc {
            if (text == doc.text) return doc
            val last = doc.versions.lastOrNull()
            val due = keep || last == null || now - last.time >= VERSION_GAP_MS
            val versions = if (due && doc.text.isNotBlank() && last?.text != doc.text) {
                (doc.versions + DocVersion(now, doc.text)).takeLast(MAX_VERSIONS)
            } else doc.versions
            return doc.copy(text = text, updated = now, versions = versions)
        }

        /** One document out of several items of the shelf; files that are not text are named. */
        fun fromShelf(items: List<ShelfItem>): String =
            items.joinToString("\n\n") { if (it.isText) it.text else "📎 " + it.title }
    }
}

/** Where the text and the selection were. */
data class EditState(val text: String, val start: Int, val end: Int)

/** Undo and redo. Letters typed in quick succession count as one step. */
class EditHistory(private val limit: Int = 100) {
    private val undone = ArrayDeque<EditState>()
    private val redone = ArrayDeque<EditState>()
    private var lastTyped = 0L

    val canUndo: Boolean get() = undone.isNotEmpty()
    val canRedo: Boolean get() = redone.isNotEmpty()

    /** [before] is about to become [after]. */
    fun record(before: EditState, after: EditState, now: Long) {
        if (before.text == after.text) return
        val typing = after.text.length - before.text.length in -1..1
        // A space or a new line ends a word, so undo goes word by word.
        val breaks = after.start in 1..after.text.length && after.text[after.start - 1].isWhitespace()
        if (!(typing && !breaks && lastTyped != 0L && now - lastTyped < 1500 && undone.isNotEmpty())) {
            undone.addLast(before)
            while (undone.size > limit) undone.removeFirst()
        }
        lastTyped = if (typing && !breaks) now else 0L
        redone.clear()
    }

    fun undo(current: EditState): EditState? {
        val back = undone.removeLastOrNull() ?: return null
        redone.addLast(current)
        lastTyped = 0L
        return back
    }

    fun redo(current: EditState): EditState? {
        val next = redone.removeLastOrNull() ?: return null
        undone.addLast(current)
        lastTyped = 0L
        return next
    }
}
