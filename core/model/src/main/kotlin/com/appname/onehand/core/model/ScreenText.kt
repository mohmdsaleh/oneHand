package com.appname.onehand.core.model

import java.net.URLDecoder
import java.net.URLEncoder

/** A word read from the screen and where it is, in screen pixels. */
data class ScreenWord(val text: String, val l: Float, val t: Float, val r: Float, val b: Float) {
    val cx: Float get() = (l + r) / 2f
    val cy: Float get() = (t + b) / 2f
    fun contains(x: Float, y: Float, slop: Float = 0f): Boolean = x >= l - slop && x <= r + slop && y >= t - slop && y <= b + slop
}

object ScreenText {
    fun isRtl(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        return letters.isNotEmpty() && letters.count { it in '\u0590'..'\u08FF' || it in '\uFB50'..'\uFEFF' } * 2 > letters.length
    }

    /** The start and end (exclusive) of each word of [text]. */
    fun wordSpans(text: String): List<IntRange> = Regex("""\S+""").findAll(text).map { it.range }.toList()

    /** Words grouped into lines, top to bottom; inside a line in reading order. */
    fun lines(words: List<ScreenWord>): List<List<ScreenWord>> {
        val lines = ArrayList<ArrayList<ScreenWord>>()
        for (w in words.sortedBy { it.cy }) {
            val line = lines.lastOrNull()?.takeIf { l -> val f = l.first(); w.cy >= f.t && w.cy <= f.b }
            if (line != null) line.add(w) else lines.add(arrayListOf(w))
        }
        return lines.map { line ->
            val rtl = isRtl(line.joinToString(" ") { it.text })
            if (rtl) line.sortedByDescending { it.cx } else line.sortedBy { it.cx }
        }
    }

    /** What the picture showed that the apps did not describe themselves. */
    fun merge(exact: List<ScreenWord>, seen: List<ScreenWord>): List<ScreenWord> =
        exact + seen.filter { s -> exact.none { it.contains(s.cx, s.cy) || s.contains(it.cx, it.cy) } }

    /** Every word from one to the other in reading order, both included. */
    fun range(words: List<ScreenWord>, from: ScreenWord, to: ScreenWord): List<ScreenWord> {
        val flat = lines(words).flatten()
        val a = flat.indexOf(from)
        val b = flat.indexOf(to)
        if (a < 0 || b < 0) return listOf(to)
        return flat.subList(minOf(a, b), maxOf(a, b) + 1)
    }

    /** The words whose middle is inside the box, such as the one around a circle drawn by hand. */
    fun inside(words: List<ScreenWord>, l: Float, t: Float, r: Float, b: Float): List<ScreenWord> =
        words.filter { it.cx in l..r && it.cy in t..b }

    /** The chosen words as text, keeping their lines apart. */
    fun join(chosen: List<ScreenWord>): String = lines(chosen).joinToString("\n") { line -> line.joinToString(" ") { it.text } }

    /** The words that make up [value], a number or link that was found in the text of [words]. */
    fun holding(words: List<ScreenWord>, value: String): List<ScreenWord> {
        val wanted = plain(value)
        if (wanted.isEmpty()) return emptyList()
        for (line in lines(words)) {
            // A phone number is often several words; in a right-to-left line they come the other way round.
            for (order in listOf(line, line.sortedBy { it.cx })) {
                for (from in order.indices) {
                    var joined = ""
                    for (to in from until order.size) {
                        joined += plain(order[to].text)
                        if (wanted in joined) {
                            var first = from
                            while (first < to && wanted in order.subList(first + 1, to + 1).joinToString("") { plain(it.text) }) first++
                            return order.subList(first, to + 1)
                        }
                    }
                }
            }
        }
        return emptyList()
    }

    private fun plain(s: String) = buildString {
        for (c in s) when {
            c in '\u0660'..'\u0669' -> append('0' + (c - '\u0660'))
            c in '\u06F0'..'\u06F9' -> append('0' + (c - '\u06F0'))
            !c.isWhitespace() -> append(c.lowercaseChar())
        }
    }
}

/** What the small browser is asked to show, and what is remembered of it. */
object Browse {
    private const val SEARCH = "https://www.google.com/search?q="
    private val address = Regex("""(?i)^(?:[a-z0-9-]+\.)+[a-z]{2,}(?::\d+)?(?:[/?#]\S*)?$""")

    /** A web address stays one; anything else is searched for. */
    fun url(input: String): String {
        val text = input.trim()
        return when {
            text.startsWith("http://", true) -> "https://" + text.substring(7)
            text.startsWith("https://", true) -> text
            ' ' !in text && '@' !in text && address.matches(text) -> "https://$text"
            else -> SEARCH + URLEncoder.encode(text.replace('\n', ' ').take(1000), "UTF-8")
        }
    }

    /** The words of a Google search address, or null when it is some other page. */
    fun query(url: String): String? {
        if (!Regex("""^https?://(www\.)?google\.[a-z.]+/search\?""").containsMatchIn(url)) return null
        val q = url.substringAfter('?').split('&').firstOrNull { it.startsWith("q=") }?.removePrefix("q=") ?: return null
        return runCatching { URLDecoder.decode(q, "UTF-8") }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    const val HISTORY = 30

    const val PAGE_MIN = 50
    const val PAGE_MAX = 150
    const val PAGE_DEFAULT = 80
    const val TEXT_DEFAULT = 90

    /** One step of the page or text size, kept in range. */
    fun step(percent: Int, up: Boolean): Int = (percent + if (up) 10 else -10).coerceIn(PAGE_MIN, PAGE_MAX)

    /** The width, in page pixels, a page is laid out for so that it shows at [percent] of its size in a window [css] wide. */
    fun layoutWidth(css: Int, percent: Int): Int = (css * 100 / percent.coerceIn(PAGE_MIN, PAGE_MAX)).coerceAtLeast(1)

    /** Newest first, each once. */
    fun remember(history: List<String>, entry: String): List<String> {
        val clean = entry.replace('\n', ' ').trim()
        return if (clean.isEmpty()) history else (listOf(clean) + history.filter { it != clean }).take(HISTORY)
    }
}
