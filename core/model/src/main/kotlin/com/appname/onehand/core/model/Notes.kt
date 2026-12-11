package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Note(
    val id: String,
    val title: String = "",
    val text: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val pinned: Boolean = false,
) {
    /** The title, or the first line of the text when there is none. */
    val displayTitle: String
        get() = title.ifBlank { text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().take(60) }

    /** What follows the title in a list: the text without the line already used as the title. */
    val preview: String
        get() {
            val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
            val rest = if (title.isBlank()) lines.drop(1) else lines
            return rest.joinToString(" ").trim().take(140)
        }
}

object NoteList {
    const val MAX_NOTES = 500
    const val MAX_LENGTH = 100_000

    /** Pinned first, then the most recently edited. */
    fun sorted(notes: List<Note>): List<Note> = notes.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })

    fun search(notes: List<Note>, query: String): List<Note> {
        val words = NotificationSearch.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return notes
        return notes.filter { n ->
            val h = NotificationSearch.normalize(n.title + " " + n.text)
            words.all { it in h }
        }
    }

    fun upsert(notes: List<Note>, note: Note): List<Note> =
        (listOf(note.copy(text = note.text.take(MAX_LENGTH))) + notes.filter { it.id != note.id }).take(MAX_NOTES)
}

object NotesJson {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val ser = ListSerializer(Note.serializer())

    fun encode(notes: List<Note>): String = json.encodeToString(ser, notes)

    fun decode(raw: String): List<Note> = runCatching { json.decodeFromString(ser, raw) }.getOrDefault(emptyList())
}

data class FindOptions(val matchCase: Boolean = false, val wholeWord: Boolean = false, val regex: Boolean = false)

/** Find and replace over plain text. Letters of any script (Arabic included) count for "whole word". */
object TextSearch {
    private const val MAX_MATCHES = 5000

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'

    fun find(text: String, query: String, o: FindOptions = FindOptions()): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val out = ArrayList<IntRange>()
        if (o.regex) {
            val re = runCatching { Regex(query, if (o.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)) }.getOrNull() ?: return emptyList()
            for (m in re.findAll(text)) {
                if (m.value.isEmpty()) continue
                if (o.wholeWord && !boundaries(text, m.range)) continue
                out += m.range
                if (out.size >= MAX_MATCHES) break
            }
            return out
        }
        var from = 0
        while (from <= text.length - query.length) {
            val i = text.indexOf(query, from, ignoreCase = !o.matchCase)
            if (i < 0) break
            val r = i until i + query.length
            if (!o.wholeWord || boundaries(text, r)) out += r
            from = i + query.length
            if (out.size >= MAX_MATCHES) break
        }
        return out
    }

    private fun boundaries(text: String, r: IntRange): Boolean =
        (r.first == 0 || !isWordChar(text[r.first - 1])) && (r.last + 1 >= text.length || !isWordChar(text[r.last + 1]))

    fun replaceAll(text: String, query: String, replacement: String, o: FindOptions = FindOptions()): Pair<String, Int> {
        val matches = find(text, query, o)
        if (matches.isEmpty()) return text to 0
        val sb = StringBuilder()
        var last = 0
        for (r in matches) { sb.append(text, last, r.first).append(replacement); last = r.last + 1 }
        sb.append(text, last, text.length)
        return sb.toString() to matches.size
    }

    fun replaceRange(text: String, r: IntRange, replacement: String): String =
        text.substring(0, r.first.coerceIn(0, text.length)) + replacement + text.substring((r.last + 1).coerceIn(0, text.length))

    /** Index of the match to jump to from [caret]: the first one after it going forward, the last before it going back (wrapping). */
    fun nextIndex(matches: List<IntRange>, caret: Int, forward: Boolean): Int {
        if (matches.isEmpty()) return -1
        return if (forward) matches.indexOfFirst { it.first >= caret }.takeIf { it >= 0 } ?: 0
        else matches.indexOfLast { it.last < caret }.takeIf { it >= 0 } ?: matches.lastIndex
    }
}

data class TextStats(val words: Int, val characters: Int, val lines: Int) {
    companion object {
        fun of(text: String) = TextStats(
            words = text.split(Regex("\\s+")).count { it.isNotBlank() },
            characters = text.length,
            lines = if (text.isEmpty()) 0 else text.count { it == '\n' } + 1,
        )
    }
}

/** Undo / redo as a list of snapshots. The editor commits after the user pauses typing and before big edits. */
class TextHistory(initial: String, private val limit: Int = 100) {
    private val states = ArrayList<String>().apply { add(initial) }
    private var index = 0

    val canUndo get() = index > 0
    val canRedo get() = index < states.lastIndex

    fun commit(text: String) {
        if (text == states[index]) return
        while (states.lastIndex > index) states.removeAt(states.lastIndex)
        states += text
        if (states.size > limit) states.removeAt(0)
        index = states.lastIndex
    }

    fun undo(): String? = if (canUndo) states[--index] else null
    fun redo(): String? = if (canRedo) states[++index] else null
}
