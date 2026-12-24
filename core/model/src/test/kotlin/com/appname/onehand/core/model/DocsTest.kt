package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocsTest {
    private fun state(t: String, at: Int = t.length) = EditState(t, at, at)

    @Test
    fun tabsAndVersions() {
        var set = DocSet().add(TextDoc("a")).add(TextDoc("b"))
        assertEquals("b", set.active)
        set = set.remove("b")
        assertEquals("a", set.active)
        val first = DocSet.edited(TextDoc("a", text = "one"), "two", 1_000_000)
        assertEquals(listOf("one"), first.versions.map { it.text })
        val soon = DocSet.edited(first, "three", 1_010_000)
        assertEquals(1, soon.versions.size)
        assertEquals(listOf("one", "three"), DocSet.edited(soon, "x", 1_011_000, keep = true).versions.map { it.text })
        assertEquals(set, DocSet.decode(DocSet.encode(set)))
    }

    @Test
    fun undoRedoWordByWord() {
        val history = EditHistory()
        var now = state("")
        "hi you".forEachIndexed { i, c ->
            val next = state(now.text + c)
            history.record(now, next, 1000L + i)
            now = next
        }
        val back = history.undo(now)!!
        assertEquals("hi ", back.text)
        assertEquals("hi you", history.redo(back)!!.text)
    }

    @Test
    fun lineStyles() {
        val listed = MarkText.toggle(EditState("a\nb", 0, 3), LineStyle.NUMBER)
        assertEquals("1. a\n2. b", listed.text)
        assertEquals("a\nb", MarkText.toggle(listed, LineStyle.NUMBER).text)
        assertEquals("# a", MarkText.toggle(state("- a"), LineStyle.HEADING).text)
        val task = state("[ ] milk")
        assertEquals("[x] milk", MarkText.check(task).text)
        assertTrue(MarkText.onBox(task.text, 1))
        assertEquals("☑ milk\n• x\nT", MarkText.printable("[x] milk\n- x\n# T"))
    }

    @Test
    fun enterContinuesLists() {
        assertEquals("1. a\n2. ", MarkText.continueList("1. a", "1. a\n", 5)!!.text)
        assertEquals("- a\n", MarkText.continueList("- a\n- ", "- a\n- \n", 7)!!.text)
        assertNull(MarkText.continueList("abc", "abc\n", 4))
    }

    @Test
    fun cleaning() {
        assertEquals("مرحبا", TextTools.removeDiacritics("مَرْحَبًا"))
        assertEquals("٢٠٢٦", TextTools.arabicDigits("2026"))
        assertEquals("15", TextTools.latinDigits("١٥"))
        assertEquals("a, b. 3.5", TextTools.fixPunctuation("a ,b . 3.5"))
        assertEquals("📎 r.pdf", DocSet.fromShelf(listOf(ShelfItem("1", file = "x.pdf", mime = "application/pdf", name = "r.pdf"))))
    }
}
