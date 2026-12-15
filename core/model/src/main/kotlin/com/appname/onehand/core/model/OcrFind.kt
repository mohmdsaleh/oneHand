package com.appname.onehand.core.model

enum class FoundKind { LINK, EMAIL, PHONE, CODE, NUMBER }

data class Found(val kind: FoundKind, val value: String)

/** Finds links, e-mail addresses, phone numbers, codes and other numbers in text read from the screen. */
object OcrFind {
    private val emailRe = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val numberRe = Regex("""(?<![\w.,])\d{1,3}(?:[,٬]\d{3})+(?:[.٫]\d+)?(?![\w])|(?<![\w.,])\d+(?:[.٫]\d+)?(?![\w])""")

    fun find(text: String): List<Found> {
        if (text.isBlank()) return emptyList()
        // Arabic-Indic digits become plain digits, so the same rules read both kinds.
        val t = buildString {
            for (c in text) append(if (c in '٠'..'٩') '0' + (c - '٠') else if (c in '۰'..'۹') '0' + (c - '۰') else c)
        }
        val out = ArrayList<Found>()
        val seen = HashSet<String>()
        fun add(k: FoundKind, v: String) { if (v.isNotBlank() && seen.add(v)) out += Found(k, v) }

        val x = NotificationExtract.extract(t)
        x.links.forEach { add(FoundKind.LINK, it) }
        // Mail addresses before the rest, and out of the text, so "a.b@site.com" is not a link or a number.
        var rest = t
        emailRe.findAll(t).forEach { add(FoundKind.EMAIL, it.value) }
        rest = emailRe.replace(rest, " ")
        x.links.forEach { rest = rest.replace(it, " ") }
        x.phones.forEach { add(FoundKind.PHONE, it); rest = rest.replace(it, " ") }
        x.codes.forEach { add(FoundKind.CODE, it); rest = rest.replace(it, " ") }
        // Whatever numbers remain: amounts, quantities, dates' parts. Single digits are noise.
        numberRe.findAll(rest).map { it.value }.filter { it.count(Char::isDigit) >= 2 }.forEach { add(FoundKind.NUMBER, it) }
        return out
    }
}
