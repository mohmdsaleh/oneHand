package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val markJson = Json { ignoreUnknownKeys = true; encodeDefaults = false }

/** A drawing saved so that it can be changed later: the marks that go on its plain picture. */
@Serializable
data class MarkDoc(val marks: List<Mark> = emptyList()) {
    fun toJson(): String = markJson.encodeToString(serializer(), this)

    companion object {
        fun fromJson(raw: String): MarkDoc? = runCatching { markJson.decodeFromString(serializer(), raw) }.getOrNull()
    }
}

/** A pen kept for one-tap use. */
@Serializable
data class MarkStyle(
    val tool: MarkTool,
    val color: Int,
    val weight: Float,
    val filled: Boolean = false,
    val dashed: Boolean = false,
    val opacity: Float = 1f,
) {
    companion object {
        const val MAX = 8

        fun encode(all: List<MarkStyle>): String = markJson.encodeToString(ListSerializer(serializer()), all)

        fun decode(raw: String?): List<MarkStyle> =
            raw?.let { runCatching { markJson.decodeFromString(ListSerializer(serializer()), it) }.getOrNull() }.orEmpty()

        /** Newest first, each pen once. */
        fun add(all: List<MarkStyle>, style: MarkStyle): List<MarkStyle> = (listOf(style) + (all - style)).take(MAX)
    }
}

/** The ones used most, in front; equal counts keep the order of [usual]. */
object MostUsed {
    fun <T> top(counts: Map<T, Int>, usual: List<T>, size: Int): List<T> =
        (usual + counts.keys).distinct().sortedByDescending { counts[it] ?: 0 }.take(size)
}

enum class MarkAlign { LEFT, CENTER, RIGHT, TOP, MIDDLE, BOTTOM }

/** Order and arrangement of several marks. */
object MarkLayers {
    /** The chosen ones moved above (or below) the rest, keeping their order among themselves. */
    fun <T> reorder(all: List<T>, chosen: Set<Int>, front: Boolean): List<T> {
        val picked = all.filterIndexed { i, _ -> i in chosen }
        val rest = all.filterIndexed { i, _ -> i !in chosen }
        return if (front) rest + picked else picked + rest
    }

    /** How far each of [boxes] (left, top, right, bottom) must move to line up within their common bounds. */
    fun align(boxes: List<SelBox>, how: MarkAlign): List<Pt> {
        if (boxes.isEmpty()) return emptyList()
        val l = boxes.minOf { it.l }
        val t = boxes.minOf { it.t }
        val r = boxes.maxOf { it.r }
        val b = boxes.maxOf { it.b }
        return boxes.map { box ->
            when (how) {
                MarkAlign.LEFT -> Pt(l - box.l, 0f)
                MarkAlign.RIGHT -> Pt(r - box.r, 0f)
                MarkAlign.CENTER -> Pt((l + r) / 2f - (box.l + box.r) / 2f, 0f)
                MarkAlign.TOP -> Pt(0f, t - box.t)
                MarkAlign.BOTTOM -> Pt(0f, b - box.b)
                MarkAlign.MIDDLE -> Pt(0f, (t + b) / 2f - (box.t + box.b) / 2f)
            }
        }
    }
}

/** Where two pictures go when they are joined, and how large the result is. */
data class Joined(val width: Int, val height: Int, val first: SelBox, val second: SelBox)

object PictureJoin {
    private const val MAX_SIDE = 8000f
    private const val MAX_PIXELS = 16_000_000f

    /** The second picture is scaled to the first one's height (side by side) or width (one above the other). */
    fun layout(aw: Int, ah: Int, bw: Int, bh: Int, beside: Boolean, gap: Int = 0): Joined {
        val k = if (beside) ah.toFloat() / bh else aw.toFloat() / bw
        val w2 = bw * k
        val h2 = bh * k
        val width = if (beside) aw + gap + w2 else aw.toFloat()
        val height = if (beside) ah.toFloat() else ah + gap + h2
        val shrink = minOf(1f, MAX_SIDE / maxOf(width, height), kotlin.math.sqrt(MAX_PIXELS / (width * height)))
        val first = SelBox(0f, 0f, aw * shrink, ah * shrink)
        val x = if (beside) (aw + gap) * shrink else 0f
        val y = if (beside) 0f else (ah + gap) * shrink
        return Joined(
            (width * shrink).toInt().coerceAtLeast(1), (height * shrink).toInt().coerceAtLeast(1),
            first, SelBox(x, y, x + w2 * shrink, y + h2 * shrink),
        )
    }
}

/** Finds what should not be shared by accident in the words read from a picture: e-mail addresses and long numbers. */
object Sensitive {
    private val email = Regex("""[\p{L}\p{N}._%+\-]+\s?@\s?[\p{L}\p{N}.\-]+\.\p{L}{2,}""")
    /** Seven or more digits, possibly grouped with spaces, dashes, dots or brackets: phones, cards, accounts. */
    private val number = Regex("""\+?\(?\d(?:[ \-.()]{0,2}\d){6,}""")
    private val iban = Regex("""\b[A-Z]{2}\d{2}(?: ?[A-Z0-9]{4}){3,}(?: ?[A-Z0-9]{1,4})?""")
    private val date = Regex("""^\(?\d{1,4}[\-./ ]\d{1,2}[\-./ ]\d{1,4}\)?$""")

    /** Arabic-Indic and Persian digits read the same as 0–9. */
    private fun plain(c: Char): Char = when (c) {
        in '٠'..'٩' -> '0' + (c - '٠')
        in '۰'..'۹' -> '0' + (c - '۰')
        else -> c
    }

    /** Which of the words of one line belong to something private. */
    fun words(line: List<String>): Set<Int> {
        val starts = IntArray(line.size)
        val text = StringBuilder()
        line.forEachIndexed { i, w ->
            if (i > 0) text.append(' ')
            starts[i] = text.length
            w.forEach { text.append(plain(it)) }
        }
        val found = HashSet<Int>()
        for (pattern in listOf(email, iban, number)) {
            for (match in pattern.findAll(text)) {
                if (pattern === number && date.matches(match.value.trim())) continue
                line.indices.filter { starts[it] <= match.range.last && starts[it] + line[it].length > match.range.first }.forEach(found::add)
            }
        }
        return found
    }
}
