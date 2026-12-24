package com.appname.onehand.core.model

/** The kind of a line, marked by how it starts. */
enum class LineStyle(val prefix: String) {
    HEADING("# "), SUBHEADING("## "), BULLET("- "), NUMBER("1. "), TASK("[ ] "),
}

/** Headings, lists and task boxes kept as plain characters at the start of lines. */
object MarkText {
    private val prefix = Regex("^(#{1,3} |\\[[ xX]] |[-•] |\\d{1,3}\\. )")

    fun prefixOf(line: String): String = prefix.find(line)?.value.orEmpty()

    private fun styleOf(line: String): LineStyle? {
        val p = prefixOf(line)
        return when {
            p.isEmpty() -> null
            p == "# " -> LineStyle.HEADING
            p.startsWith("#") -> LineStyle.SUBHEADING
            p.startsWith("[") -> LineStyle.TASK
            p[0].isDigit() -> LineStyle.NUMBER
            else -> LineStyle.BULLET
        }
    }

    private fun lineStart(text: String, at: Int): Int = if (at <= 0) 0 else text.lastIndexOf('\n', at - 1) + 1

    private fun lineEnd(text: String, at: Int): Int = text.indexOf('\n', at).let { if (it < 0) text.length else it }

    /** Gives the selected lines this style, or takes it away when they all have it already. */
    fun toggle(state: EditState, style: LineStyle): EditState {
        val text = state.text
        val from = lineStart(text, minOf(state.start, state.end))
        val last = maxOf(state.start, state.end).let { if (it > from && it <= text.length && text.getOrNull(it - 1) == '\n') it - 1 else it }
        val to = lineEnd(text, last)
        val lines = text.substring(from, to).split('\n')
        val remove = lines.all { styleOf(it) == style }
        var number = 0
        val out = lines.map { line ->
            val bare = line.removePrefix(prefixOf(line))
            when {
                remove -> bare
                style == LineStyle.NUMBER -> "${++number}. $bare"
                else -> style.prefix + bare
            }
        }.joinToString("\n")
        val result = text.replaceRange(from, to, out)
        return if (state.start == state.end) {
            val caret = (state.start + out.length - (to - from)).coerceIn(from, from + out.length)
            EditState(result, caret, caret)
        } else EditState(result, from, from + out.length)
    }

    /** Ticks or unticks the task box on the line holding [at]. */
    fun check(state: EditState, at: Int = state.start): EditState {
        val from = lineStart(state.text, at)
        val line = state.text.substring(from, lineEnd(state.text, from))
        val p = prefixOf(line)
        if (!p.startsWith("[")) return state
        val box = if (p[1] == ' ') "[x] " else "[ ] "
        return state.copy(text = state.text.replaceRange(from, from + 4, box))
    }

    /** True when [at] is between the two brackets of a task box, that is, the box itself was tapped. */
    fun onBox(text: String, at: Int): Boolean {
        val from = lineStart(text, at)
        return at - from in 1..2 && prefixOf(text.substring(from, lineEnd(text, from))).startsWith("[")
    }

    /**
     * Enter inside a list starts the next item; Enter on an empty item ends the list.
     * Returns null when [after] is not a plain new line typed into [before].
     */
    fun continueList(before: String, after: String, caret: Int): EditState? {
        if (after.length != before.length + 1 || caret < 1 || after.getOrNull(caret - 1) != '\n') return null
        val from = lineStart(after, caret - 1)
        val line = after.substring(from, caret - 1)
        val p = prefixOf(line)
        if (p.isEmpty() || p.startsWith("#")) return null
        if (line == p) return EditState(after.removeRange(from, caret), from, from)
        val next = when {
            p.startsWith("[") -> "[ ] "
            p[0].isDigit() -> "${p.takeWhile { it.isDigit() }.toInt() + 1}. "
            else -> p
        }
        val out = after.substring(0, caret) + next + after.substring(caret)
        return EditState(out, caret + next.length, caret + next.length)
    }

    /** One line as it reads without its marks. */
    fun plain(line: String): String = line.removePrefix(prefixOf(line))

    /** The whole text for printing: real bullets and boxes, no heading marks. */
    fun printable(text: String): String = text.lines().joinToString("\n") { line ->
        val p = prefixOf(line)
        val rest = line.removePrefix(p)
        when (styleOf(line)) {
            LineStyle.HEADING, LineStyle.SUBHEADING -> rest
            LineStyle.BULLET -> "• $rest"
            LineStyle.TASK -> (if (p[1] == ' ') "☐ " else "☑ ") + rest
            else -> line
        }
    }
}
