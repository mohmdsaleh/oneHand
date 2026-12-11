package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What happens when a snippet trigger is typed. */
@Serializable
enum class SnippetMode {
    /** Replace the trigger with the first text straight away. */
    DIRECT,

    /** Show a small window with every text; tapping one replaces the trigger. */
    CHOOSE,
}

/** A typed trigger ("/ty", "ي1") and the texts it expands to. */
@Serializable
data class Snippet(
    val id: String = "",
    val trigger: String = "",
    val mode: SnippetMode = SnippetMode.CHOOSE,
    val texts: List<String> = emptyList(),
) {
    val usable: Boolean get() = trigger.isNotBlank() && texts.any { it.isNotEmpty() }
    fun options(): List<String> = texts.filter { it.isNotEmpty() }.take(MAX_TEXTS)

    companion object {
        const val MAX_TRIGGER = 24
        const val MAX_TEXTS = 12
        const val MAX_TEXT_LEN = 2000
        const val MAX_SNIPPETS = 100
    }
}

/** Where a trigger was found: [start] until [end] (exclusive) inside the text. */
data class SnippetMatch(val snippet: Snippet, val start: Int, val end: Int)

object SnippetMatcher {
    /**
     * Looks at the text before the caret. A trigger counts only when it ends right at the caret and
     * starts at the beginning of the text or after whitespace, so "abc1" never fires the trigger "c1".
     * The longest trigger wins.
     */
    fun find(text: CharSequence, caret: Int, snippets: List<Snippet>): SnippetMatch? {
        if (snippets.isEmpty() || caret <= 0 || caret > text.length) return null
        var best: SnippetMatch? = null
        for (s in snippets) {
            val t = s.trigger
            if (!s.usable || t.isEmpty() || t.length > caret) continue
            val start = caret - t.length
            if (!text.regionMatches(start, t, 0, t.length, ignoreCase = true)) continue
            if (start > 0 && !text[start - 1].isWhitespace()) continue
            if (best == null || t.length > best.snippet.trigger.length) best = SnippetMatch(s, start, caret)
        }
        return best
    }

    /** Text with the trigger replaced; returns the new text and where the caret goes. */
    fun apply(text: CharSequence, m: SnippetMatch, replacement: String): Pair<String, Int> {
        val out = StringBuilder(text.length + replacement.length)
        out.append(text, 0, m.start).append(replacement).append(text, m.end, text.length)
        return out.toString() to m.start + replacement.length
    }

    fun sanitize(list: List<Snippet>): List<Snippet> {
        val seen = HashSet<String>()
        return list.mapNotNull { s ->
            val trig = s.trigger.trim().take(Snippet.MAX_TRIGGER)
            if (trig.isEmpty() || !seen.add(trig.lowercase())) return@mapNotNull null
            s.copy(
                id = s.id.ifBlank { trig },
                trigger = trig,
                texts = s.texts.take(Snippet.MAX_TEXTS).map { it.take(Snippet.MAX_TEXT_LEN) },
            )
        }.take(Snippet.MAX_SNIPPETS)
    }
}

/** One button in a button panel. */
@Serializable
data class PanelButton(val label: String = "", val action: ActionRef = ActionRef.None)

/** A floating window of buttons, stored as JSON in [ActionRef.extra]. */
@Serializable
data class PanelSpec(
    val title: String = "",
    val buttons: List<PanelButton> = emptyList(),
    val columns: Int = 2,
) {
    fun toJson(): String = panelJson.encodeToString(serializer(), this)
    fun runnable(): List<PanelButton> = buttons.filter { !it.action.isNone }.take(MAX_BUTTONS)

    companion object {
        const val MAX_BUTTONS = 24
        fun fromJson(raw: String?): PanelSpec? {
            if (raw.isNullOrBlank()) return null
            return runCatching { panelJson.decodeFromString(serializer(), raw) }.getOrNull()
                ?.let { it.copy(columns = it.columns.coerceIn(1, 4)) }
        }
    }
}

private val panelJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
