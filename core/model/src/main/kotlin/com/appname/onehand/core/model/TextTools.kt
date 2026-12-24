package com.appname.onehand.core.model

/** What can be done to a whole piece of text in the text window. */
object TextTools {
    fun removeEmptyLines(text: String): String = text.lines().filter { it.isNotBlank() }.joinToString("\n")

    /** Trims every line and turns runs of spaces into one. */
    fun tidySpaces(text: String): String = text.lines().joinToString("\n") { line -> line.trim().replace(Regex("[ \\t]+"), " ") }

    fun joinLines(text: String): String = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    fun sortLines(text: String): String = text.lines().sortedBy { it.trim().lowercase() }.joinToString("\n")

    fun uniqueLines(text: String): String = text.lines().distinct().joinToString("\n")

    /** Takes off Arabic vowel marks and the stretching line. */
    fun removeDiacritics(text: String): String = text.filterNot { it in '\u064B'..'\u065F' || it == '\u0670' || it == '\u0640' || it in '\u06D6'..'\u06ED' }

    /** 0123 written as ٠١٢٣. */
    fun arabicDigits(text: String): String = text.map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString("")

    /** Arabic and Persian digits written as 0123. */
    fun latinDigits(text: String): String = text.map {
        when (it) {
            in '\u0660'..'\u0669' -> '0' + (it - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (it - '\u06F0')
            else -> it
        }
    }.joinToString("")

    /** No space before a comma or full stop, one after it. */
    fun fixPunctuation(text: String): String = text
        .replace(Regex("[ \\t]+([,.;:!?،؛؟])"), "$1")
        .replace(Regex("([,;!?،؛؟])(?=[\\p{L}])"), "$1 ")
        .replace(Regex("(?<=\\p{L}\\p{L})\\.(?=\\p{Lu}|[\\u0621-\\u064A]{2})"), ". ")

    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.isNotEmpty() }
}
