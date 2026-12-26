package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenTextTest {
    private fun w(text: String, x: Float, y: Float) = ScreenWord(text, x, y, x + 40f, y + 20f)

    @Test fun readsArabicRightToLeftAndEnglishLeftToRight() {
        val words = listOf(w("world", 60f, 2f), w("hello", 0f, 0f), w("عليكم", 0f, 50f), w("السلام", 60f, 50f))
        assertEquals("hello world\nالسلام عليكم", ScreenText.join(words))
        assertEquals(listOf("world", "السلام"), ScreenText.range(words, words[0], words[3]).map { it.text })
    }

    @Test fun picksTheWordsOfAPhoneNumber() {
        val words = listOf(w("Call", 0f, 0f), w("+966", 50f, 0f), w("501234567", 100f, 0f), w("now", 150f, 0f))
        assertEquals(listOf("+966", "501234567"), ScreenText.holding(words, "+966 501234567").map { it.text })
    }

    @Test fun exactWordsWinOverTheOnesSeenInThePicture() {
        val merged = ScreenText.merge(listOf(w("مرحبا", 0f, 0f)), listOf(w("مرحيا", 2f, 1f), w("صورة", 0f, 100f)))
        assertEquals(listOf("مرحبا", "صورة"), merged.map { it.text })
        assertEquals(listOf(0..1, 3..5), ScreenText.wordSpans("ab cde"))
    }

    @Test fun smallerPagesAreLaidOutWider() {
        assertEquals(500, Browse.layoutWidth(400, 80))
        assertEquals(50, Browse.step(50, up = false))
        assertEquals(90, Browse.step(80, up = true))
    }

    @Test fun addressesAndSearches() {
        assertEquals("https://example.com/a", Browse.url("example.com/a"))
        assertEquals("https://x.org", Browse.url("http://x.org"))
        val search = Browse.url("طقس الرياض")
        assertEquals("طقس الرياض", Browse.query(search))
        assertNull(Browse.query("https://example.com/search?q=1"))
        val history = (1..40).fold(emptyList<String>()) { h, i -> Browse.remember(h, "q$i") }
        assertEquals(30, history.size)
        assertEquals("q20", Browse.remember(history, "q20").first())
        assertEquals(30, Browse.remember(history, "q20").size)
    }
}
