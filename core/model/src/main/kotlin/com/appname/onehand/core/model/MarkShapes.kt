package com.appname.onehand.core.model

import kotlin.math.hypot

/** An arrow that bends at as many points as needed. */
object Polyline {
    private fun apart(a: Pt, b: Pt) = hypot(b.x - a.x, b.y - a.y)

    /** The corners of a drawn stroke; wobbles smaller than [tolerance] are dropped. */
    fun fromStroke(points: List<Pt>, tolerance: Float): List<Pt> {
        if (points.size < 3) return points
        val corners = ShapeRecognizer.simplify(points, tolerance)
        // Corners bunched together become one, but the two ends stay.
        val out = arrayListOf(corners.first())
        for (p in corners.drop(1).dropLast(1)) if (apart(p, out.last()) > tolerance * 2) out.add(p)
        if (out.size > 1 && apart(out.last(), corners.last()) <= tolerance * 2) out.removeAt(out.lastIndex)
        out.add(corners.last())
        return out
    }

    fun middles(points: List<Pt>): List<Pt> = points.zipWithNext { a, b -> Pt((a.x + b.x) / 2f, (a.y + b.y) / 2f) }

    /** A point dragged onto one of its neighbours is removed. */
    fun merge(points: List<Pt>, index: Int, near: Float): List<Pt> {
        if (points.size <= 2 || index !in points.indices) return points
        val close = listOf(index - 1, index + 1).any { it in points.indices && apart(points[it], points[index]) < near }
        return if (close) points.filterIndexed { i, _ -> i != index } else points
    }
}

/** A table kept in one mark: its size in the mark's number, its words in its text. */
object TableCells {
    private const val GAP = '\u001F'
    const val MAX = 12

    fun rows(number: Int): Int = (number / 100).let { if (it <= 0) 3 else it.coerceAtMost(MAX) }
    fun columns(number: Int): Int = (number % 100).let { if (it <= 0) 3 else it.coerceAtMost(MAX) }
    fun number(rows: Int, columns: Int): Int = rows.coerceIn(1, MAX) * 100 + columns.coerceIn(1, MAX)

    fun cells(text: String, number: Int): List<String> {
        val count = rows(number) * columns(number)
        val all = text.split(GAP)
        return List(count) { all.getOrElse(it) { "" } }
    }

    fun set(text: String, number: Int, cell: Int, words: String): String =
        cells(text, number).toMutableList().also { if (cell in it.indices) it[cell] = words.replace(GAP, ' ') }.joinToString(GAP.toString())

    /** The words stay in their rows and columns when the table grows or shrinks. */
    fun resize(text: String, from: Int, to: Int): String {
        val old = cells(text, from)
        return (0 until rows(to)).flatMap { r ->
            (0 until columns(to)).map { c -> if (r < rows(from) && c < columns(from)) old[r * columns(from) + c] else "" }
        }.joinToString(GAP.toString())
    }
}
