package com.appname.onehand.core.model

/** Tidies what the text recognition returns and splits it into the lines the window lets you pick. */
object OcrText {
    /** Languages the screen text is read in: Arabic and English. */
    const val LANGUAGES = "ara+eng"


    fun clean(raw: String?): String =
        raw.orEmpty().replace("\r\n", "\n").replace('\r', '\n')
            .lines().joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

    /** The non-empty lines, in reading order. */
    fun lines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** The part of a picture to read, as fractions of its width and height; null reads all of it. */
    fun region(width: Int, height: Int, l: Float, t: Float, r: Float, b: Float): IntArray? {
        val x0 = (minOf(l, r).coerceIn(0f, 1f) * width).toInt()
        val x1 = (maxOf(l, r).coerceIn(0f, 1f) * width).toInt()
        val y0 = (minOf(t, b).coerceIn(0f, 1f) * height).toInt()
        val y1 = (maxOf(t, b).coerceIn(0f, 1f) * height).toInt()
        if (x1 - x0 < 8 || y1 - y0 < 8) return null
        return intArrayOf(x0, y0, x1 - x0, y1 - y0)
    }
}
