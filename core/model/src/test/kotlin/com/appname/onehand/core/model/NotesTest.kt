package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    @Test
    fun findAndReplace() {
        val t = "Cat cat concat. القط والقطط"
        assertEquals(3, TextSearch.find(t, "cat").size)
        assertEquals(2, TextSearch.find(t, "cat", FindOptions(matchCase = true)).size)
        assertEquals(2, TextSearch.find(t, "cat", FindOptions(wholeWord = true)).size)
        assertEquals(1, TextSearch.find(t, "القط", FindOptions(wholeWord = true)).size)
        assertEquals(2, TextSearch.find(t, "القط").size)
        assertEquals(listOf(0..2), TextSearch.find("Cat", "c.t", FindOptions(regex = true)))
        assertTrue(TextSearch.find(t, "(", FindOptions(regex = true)).isEmpty())
        val (out, n) = TextSearch.replaceAll(t, "cat", "dog", FindOptions(wholeWord = true))
        assertEquals(2, n)
        assertEquals("dog dog concat. القط والقطط", out)
        assertEquals("aXc", TextSearch.replaceRange("abc", 1..1, "X"))
    }

    @Test
    fun jumpingBetweenMatchesWraps() {
        val m = listOf(2..3, 10..11, 20..21)
        assertEquals(1, TextSearch.nextIndex(m, 5, true))
        assertEquals(0, TextSearch.nextIndex(m, 25, true))
        assertEquals(0, TextSearch.nextIndex(m, 5, false))
        assertEquals(2, TextSearch.nextIndex(m, 0, false))
        assertEquals(-1, TextSearch.nextIndex(emptyList(), 0, true))
    }

    @Test
    fun historyUndoRedo() {
        val h = TextHistory("")
        h.commit("a"); h.commit("ab"); h.commit("ab")
        assertEquals("a", h.undo())
        assertEquals("ab", h.redo())
        assertNull(h.redo())
        h.undo(); h.commit("ax")
        assertFalse(h.canRedo)
        assertEquals("a", h.undo())
    }

    @Test
    fun notesSortSearchAndRoundTrip() {
        val a = Note("1", text = "first line\nsecond", updatedAt = 1)
        val b = Note("2", title = "Shopping", text = "milk", updatedAt = 5)
        val c = Note("3", text = "pinned one", updatedAt = 0, pinned = true)
        assertEquals(listOf("3", "2", "1"), NoteList.sorted(listOf(a, b, c)).map { it.id })
        assertEquals("first line", a.displayTitle)
        assertEquals("second", a.preview)
        assertEquals(listOf("2"), NoteList.search(listOf(a, b, c), "MILK shop").map { it.id })
        assertEquals(listOf(a, b, c), NotesJson.decode(NotesJson.encode(listOf(a, b, c))))
        assertTrue(NotesJson.decode("garbage").isEmpty())
        assertEquals(3, TextStats.of("one two\nثلاث").words)
        assertEquals(2, TextStats.of("one two\nثلاث").lines)
        assertTrue(HandleDisplay.BOTH.shownOn(true) && HandleDisplay.BOTH.shownOn(false))
        assertTrue(HandleDisplay.PHONE.shownOn(true) && !HandleDisplay.PHONE.shownOn(false))
        assertTrue(!HandleDisplay.EXTERNAL.shownOn(true) && HandleDisplay.EXTERNAL.shownOn(false))
    }
}
