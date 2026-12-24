package com.appname.onehand.core.model

/** Recognises that something was just copied, from the words of the button pressed or of the message shown. */
object CopyWords {
    private val buttons = setOf(
        "copy", "copy text", "copy link", "copy message", "copy image", "copy url", "copy address", "copy code",
        "نسخ", "نسخ النص", "نسخ الرابط", "نسخ الرسالة", "نسخ الصورة", "نسخ العنوان",
    )
    private val notices = listOf("copied", "تم النسخ", "تم نسخ")

    fun isCopy(words: List<CharSequence?>): Boolean = words.any { raw ->
        val w = raw?.toString()?.trim()?.lowercase() ?: return@any false
        // A long text that merely mentions copying is content, not a button or a toast.
        w.length in 2..48 && (w in buttons || notices.any { it in w })
    }
}
