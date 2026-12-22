package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfTest {
    private fun text(id: String, t: String = id, pinned: Boolean = false) = ShelfItem(id, text = t, pinned = pinned)

    @Test
    fun sameTextMovesUpAndKeepsPin() {
        val list = Shelf.add(listOf(text("a", "x"), text("b", "hello", pinned = true)), text("c", "hello"))
        assertEquals(listOf("c", "a"), list.map { it.id })
        assertTrue(list.first().pinned)
    }

    @Test
    fun oldestUnpinnedFallsOff() {
        var list = listOf(text("keep", pinned = true))
        repeat(Shelf.MAX_ITEMS) { list = Shelf.add(list, text("n$it")) }
        assertEquals(Shelf.MAX_ITEMS, list.size)
        assertTrue(list.any { it.id == "keep" })
        assertTrue(list.none { it.id == "n0" })
    }

    @Test
    fun roundTripAndBadInput() {
        val list = listOf(ShelfItem("1", file = "1.png", mime = "image/png", created = 5), text("2", "a|b\nc"))
        assertEquals(list, Shelf.decode(Shelf.encode(list)))
        assertTrue(Shelf.decode("not json").isEmpty())
    }

    @Test
    fun shareTypeAndText() {
        val png = ShelfItem("1", file = "1.png", mime = "image/png")
        val jpg = ShelfItem("2", file = "2.jpg", mime = "image/jpeg")
        assertEquals("image/png", Shelf.shareMime(listOf(png)))
        assertEquals("image/*", Shelf.shareMime(listOf(png, jpg)))
        assertEquals("*/*", Shelf.shareMime(listOf(png, text("3"))))
        assertEquals("a\n\nb", Shelf.joinedText(listOf(text("a"), png, text("b"))))
        assertEquals(listOf(png), Shelf.chosen(listOf(png, jpg), setOf("1")))
        assertEquals(2, Shelf.chosen(listOf(png, jpg), emptySet()).size)
    }
}
