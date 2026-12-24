package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TextMovesTest {
    private val text = "one two. Three four!\nfive"

    private fun picked(s: EditState) = s.text.substring(minOf(s.start, s.end), maxOf(s.start, s.end))

    @Test
    fun moving() {
        val at = EditState(text, 0, 0)
        assertEquals(3, TextMoves.move(at, CaretUnit.WORD, 1, false).end)
        assertEquals(21, TextMoves.move(at, CaretUnit.LINE, 1, false).end)
        assertEquals("one two", picked(TextMoves.move(at, CaretUnit.WORD, 2, true)))
        assertEquals(0, TextMoves.move(EditState(text, 0, 3), CaretUnit.CHAR, -1, false).end)
        val emoji = EditState("a😀b", 1, 1)
        assertEquals(3, TextMoves.move(emoji, CaretUnit.CHAR, 1, false).end)
    }

    @Test
    fun selecting() {
        assertEquals("Three", picked(TextMoves.select(EditState(text, 11, 11), SelectUnit.WORD)))
        assertEquals("Three four!", picked(TextMoves.select(EditState(text, 11, 11), SelectUnit.SENTENCE)))
        assertEquals("one two.", picked(TextMoves.select(EditState(text, 8, 8), SelectUnit.SENTENCE)))
        assertEquals("one two. Three four!", picked(TextMoves.select(EditState(text, 2, 2), SelectUnit.PARAGRAPH)))
    }

    @Test
    fun wrongLanguage() {
        assertEquals("السلام", LayoutFix.convert("hgsghl"))
        assertEquals("hello", LayoutFix.convert("اثممخ"))
        assertEquals("b", LayoutFix.convert("لا"))
        assertEquals("x السلام", LayoutFix.fix(EditState("x hgsghl", 2, 8))!!.text)
    }

    @Test
    fun rowAndVariables() {
        val keys = CustomRow.parse("Tab ctrl ^s @ Copy")
        assertEquals(listOf("Tab", "Ctrl", "^S", "@", "Copy"), keys.map { it.label })
        assertEquals(Mod.CTRL, keys[1].mod)
        assertEquals("@", keys[3].text)
        assertEquals("b a c", CustomRow.shift("a b c", 0, 1))
        assertEquals("d 1 t 2 {x}", SnippetVars.expand("d {date} t {clip} {x}", "1", "9", "2"))
    }

    @Test
    fun swipeDeletesWholeWords() {
        val state = EditState("مرحبا يا صديقي العزيز", 21, 21)
        assertEquals(EditState(state.text, 21, 9), TextMoves.backWords(state, 21, 2))
        assertEquals("مرحبا يا ", TextMoves.cutWords(state, 21, 2).text)
        assertEquals("", TextMoves.cutWords(state, 21, 40).text)
        assertEquals(state.text, TextMoves.cutWords(state, 21, 0).text)
    }
}
