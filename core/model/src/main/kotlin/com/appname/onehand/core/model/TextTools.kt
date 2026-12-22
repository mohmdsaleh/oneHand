package com.appname.onehand.core.model

/** What can be done to a whole piece of text in the text window. */
object TextTools {
    fun removeEmptyLines(text: String): String = text.lines().filter { it.isNotBlank() }.joinToString("\n")

    /** Trims every line and turns runs of spaces into one. */
    fun tidySpaces(text: String): String = text.lines().joinToString("\n") { line -> line.trim().replace(Regex("[ \\t]+"), " ") }

    fun joinLines(text: String): String = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

    fun sortLines(text: String): String = text.lines().sortedBy { it.trim().lowercase() }.joinToString("\n")

    fun uniqueLines(text: String): String = text.lines().distinct().joinToString("\n")

    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.isNotEmpty() }
}
