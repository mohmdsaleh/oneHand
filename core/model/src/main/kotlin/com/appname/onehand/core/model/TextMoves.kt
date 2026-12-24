package com.appname.onehand.core.model

/** How far one step of the cursor pad goes. */
enum class CaretUnit { CHAR, WORD, LINE }

/** What one tap of smart selection takes. */
enum class SelectUnit { WORD, SENTENCE, PARAGRAPH, ALL }

/**
 * Moving the caret and selecting in the text of another app. In the [EditState] used here [EditState.start] is
 * where the selection was begun and [EditState.end] is the end that moves, so it may lie before the start.
 */
object TextMoves {
    private fun isWord(c: Char) = c.isLetterOrDigit() || c == '_' || c == '\'' || Character.getType(c) == Character.NON_SPACING_MARK.toInt() ||
        Character.isSurrogate(c)

    private fun step(text: String, at: Int, unit: CaretUnit, forward: Boolean): Int {
        var i = at
        when (unit) {
            CaretUnit.CHAR -> {
                i = if (forward) i + 1 else i - 1
                // Never stop between the two halves of an emoji.
                if (i in 1 until text.length && Character.isLowSurrogate(text[i]) && Character.isHighSurrogate(text[i - 1])) i += if (forward) 1 else -1
            }
            CaretUnit.WORD -> if (forward) {
                while (i < text.length && !isWord(text[i])) i++
                while (i < text.length && isWord(text[i])) i++
            } else {
                while (i > 0 && !isWord(text[i - 1])) i--
                while (i > 0 && isWord(text[i - 1])) i--
            }
            CaretUnit.LINE -> {
                val start = if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1
                val column = at - start
                if (forward) {
                    val end = text.indexOf('\n', at)
                    if (end < 0) return text.length
                    val next = text.indexOf('\n', end + 1).let { if (it < 0) text.length else it }
                    i = minOf(end + 1 + column, next)
                } else {
                    if (start == 0) return 0
                    val before = if (start < 2) 0 else text.lastIndexOf('\n', start - 2) + 1
                    i = minOf(before + column, start - 1)
                }
            }
        }
        return i.coerceIn(0, text.length)
    }

    /** [times] steps; negative goes back. With [extend] the start stays put and the text in between gets selected. */
    fun move(state: EditState, unit: CaretUnit, times: Int, extend: Boolean): EditState {
        if (times == 0) return state
        val text = state.text
        var focus = state.end.coerceIn(0, text.length)
        var steps = kotlin.math.abs(times)
        val forward = times > 0
        if (!extend && state.start != state.end) {
            // A selection first collapses to the side the arrow points at.
            focus = if (forward) maxOf(state.start, state.end) else minOf(state.start, state.end)
            if (unit == CaretUnit.CHAR) steps--
        }
        repeat(steps) { focus = step(text, focus, unit, forward) }
        return EditState(text, if (extend) state.start.coerceIn(0, text.length) else focus, focus)
    }

    /** Selects the [words] words that end at [caret]; none leaves just the caret there. */
    fun backWords(state: EditState, caret: Int, words: Int): EditState {
        val at = caret.coerceIn(0, state.text.length)
        var focus = at
        repeat(words.coerceAtLeast(0)) { focus = step(state.text, focus, CaretUnit.WORD, false) }
        return EditState(state.text, at, focus)
    }

    /** The text without those words. */
    fun cutWords(state: EditState, caret: Int, words: Int): EditState {
        val picked = backWords(state, caret, words)
        return EditState(state.text.removeRange(picked.end, picked.start), picked.end, picked.end)
    }

    /** The word, sentence or paragraph at the caret; with a selection already there, everything it touches. */
    fun select(state: EditState, unit: SelectUnit): EditState {
        val text = state.text
        val a = minOf(state.start, state.end).coerceIn(0, text.length)
        val b = maxOf(state.start, state.end).coerceIn(0, text.length)
        if (unit == SelectUnit.ALL) return EditState(text, 0, text.length)
        var from = a
        var to = b
        when (unit) {
            SelectUnit.WORD -> {
                while (from > 0 && isWord(text[from - 1])) from--
                while (to < text.length && isWord(text[to])) to++
            }
            SelectUnit.SENTENCE -> {
                val stops = ".!?؟…\n"
                // With the caret right after a full stop, the sentence that just ended is the one meant.
                if (from > 0 && from == to && text[from - 1] in stops && text[from - 1] != '\n') from--
                while (from > 0 && text[from - 1] !in stops) from--
                while (from < text.length && text[from] == ' ') from++
                to = maxOf(to, from)
                if (!(to > from && text[to - 1] in stops)) {
                    while (to < text.length && text[to] !in stops) to++
                    while (to < text.length && text[to] in stops && text[to] != '\n') to++
                }
            }
            else -> {
                from = if (from == 0) 0 else text.lastIndexOf('\n', from - 1) + 1
                to = text.indexOf('\n', to).let { if (it < 0) text.length else it }
            }
        }
        return EditState(text, from, to)
    }
}

/** Fixes text typed with the wrong keyboard language (Arabic 101 and US layouts, key for key). */
object LayoutFix {
    private val pairs: List<Pair<String, String>> = listOf(
        "q" to "ض", "w" to "ص", "e" to "ث", "r" to "ق", "t" to "ف", "y" to "غ", "u" to "ع", "i" to "ه", "o" to "خ", "p" to "ح",
        "[" to "ج", "]" to "د", "a" to "ش", "s" to "س", "d" to "ي", "f" to "ب", "g" to "ل", "h" to "ا", "j" to "ت", "k" to "ن",
        "l" to "م", ";" to "ك", "'" to "ط", "z" to "ئ", "x" to "ء", "c" to "ؤ", "v" to "ر", "b" to "لا", "n" to "ى", "m" to "ة",
        "," to "و", "." to "ز", "/" to "ظ", "`" to "ذ",
        "T" to "لإ", "Y" to "إ", "G" to "لأ", "H" to "أ", "J" to "ـ", "K" to "،", "B" to "لآ", "N" to "آ", "?" to "؟",
    )
    private val toArabic = pairs.associate { it.first[0] to it.second }
    private val toLatin = pairs.associate { it.second to it.first }

    private fun arabicCount(t: String) = t.count { it in '\u0621'..'\u064A' }
    private fun latinCount(t: String) = t.count { it in 'a'..'z' || it in 'A'..'Z' }

    /** The other language of what [text] mostly is. */
    fun convert(text: String): String = if (latinCount(text) >= arabicCount(text)) {
        text.map { toArabic[it] ?: toArabic[it.lowercaseChar()] ?: it.toString() }.joinToString("")
    } else {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val two = if (i + 2 <= text.length) toLatin[text.substring(i, i + 2)] else null
            if (two != null) { out.append(two); i += 2 }
            else { out.append(toLatin[text[i].toString()] ?: text[i].toString()); i++ }
        }
        out.toString()
    }

    /** Converts the selection, or the line the caret is on when nothing is selected. */
    fun fix(state: EditState): EditState? {
        var a = minOf(state.start, state.end)
        var b = maxOf(state.start, state.end)
        if (a == b) {
            val line = TextMoves.select(state, SelectUnit.PARAGRAPH)
            a = line.start
            b = line.end
        }
        if (a >= b) return null
        val out = convert(state.text.substring(a, b))
        return EditState(state.text.replaceRange(a, b, out), a + out.length, a + out.length)
    }
}

/** Words in braces inside a snippet that are filled in at the moment it is used. */
object SnippetVars {
    val names = listOf("{date}", "{time}", "{datetime}", "{clip}")

    fun expand(text: String, date: String, time: String, clip: String): String {
        if ('{' !in text) return text
        return Regex("\\{(date|time|datetime|clip)}").replace(text) { m ->
            when (m.groupValues[1]) {
                "date" -> date
                "time" -> time
                "datetime" -> "$date $time"
                else -> clip
            }
        }
    }
}
