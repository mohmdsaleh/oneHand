package com.appname.onehand.core.model

/** Evaluates simple arithmetic typed on the calculator panel: + - * / ( ) % and decimals. */
object Calc {
    /** @return the result, or null when [expr] is incomplete or invalid (including division by zero). */
    fun eval(expr: String): Double? {
        if (Regex("[0-9.]\\s+[0-9.]").containsMatchIn(expr)) return null
        val p = Parser(expr.replace('\u00D7', '*').replace('\u00F7', '/').replace('\u2212', '-').replace(',', '.').filter { !it.isWhitespace() })
        return runCatching {
            val v = p.expression()
            if (!p.atEnd()) null else v.takeIf { it.isFinite() }
        }.getOrNull()
    }

    /** "12", not "12.0"; at most 10 significant decimals. */
    fun format(v: Double): String {
        if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) return v.toLong().toString()
        return "%.10f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')
    }

    private class Parser(val s: String) {
        var i = 0
        fun atEnd() = i >= s.length
        private fun peek() = if (i < s.length) s[i] else '\u0000'

        fun expression(): Double {
            var v = term()
            while (peek() == '+' || peek() == '-') {
                val op = s[i++]
                val r = term()
                v = if (op == '+') v + r else v - r
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            while (peek() == '*' || peek() == '/') {
                val op = s[i++]
                val r = factor()
                if (op == '/' && r == 0.0) throw ArithmeticException()
                v = if (op == '*') v * r else v / r
            }
            return v
        }

        private fun factor(): Double {
            if (peek() == '-') { i++; return -factor() }
            if (peek() == '+') { i++; return factor() }
            var v = primary()
            while (peek() == '%') { i++; v /= 100.0 }
            return v
        }

        private fun primary(): Double {
            if (peek() == '(') {
                i++
                val v = expression()
                if (peek() != ')') throw IllegalArgumentException()
                i++
                return v
            }
            val start = i
            while (peek().isDigit() || peek() == '.') i++
            if (start == i) throw IllegalArgumentException()
            return s.substring(start, i).toDouble()
        }
    }
}

/** Most-recent-first list without duplicates, used for the clipboard history. */
object RecentList {
    fun add(list: List<String>, item: String, max: Int = 20): List<String> {
        val clean = item.trim()
        if (clean.isEmpty()) return list
        return (listOf(item) + list.filter { it != item }).take(max)
    }
}

object TimerFormat {
    /** "4:05" or "1:02:03". */
    fun remaining(ms: Long): String {
        val s = ((ms + 999) / 1000).coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
