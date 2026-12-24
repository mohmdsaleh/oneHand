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

class ShelfOrganiseTest {
    private val note = ShelfItem("t", text = "Buy milk\nand bread", created = 3000, source = "Chrome")
    private val pdf = ShelfItem("p", file = "p.pdf", mime = "application/pdf", name = "Report.pdf", created = 2000, group = "g")
    private val png = ShelfItem("i", file = "i.png", mime = "image/png", created = 1000, pinned = true)

    @Test
    fun kindsAndViews() {
        assertEquals(ShelfKind.PDF, pdf.kind)
        assertEquals("Buy milk", note.title)
        val all = listOf(note, pdf, png)
        assertEquals(listOf("i", "t", "p"), Shelf.view(all, ShelfFilter.ALL, null, "", ShelfSort.NEWEST).map { it.id })
        assertEquals(listOf("p"), Shelf.view(all, ShelfFilter.FILES, null, "", ShelfSort.NEWEST).map { it.id })
        assertEquals(listOf("p"), Shelf.view(all, ShelfFilter.ALL, "g", "report", ShelfSort.NAME).map { it.id })
        assertEquals(listOf("t"), Shelf.view(all, ShelfFilter.ALL, null, "chrome", ShelfSort.NEWEST).map { it.id })
    }

    @Test
    fun expiryKeepsPinned() {
        val day = 24L * 60 * 60 * 1000
        assertEquals(setOf("t", "p"), Shelf.expired(listOf(note, pdf, png), 3000 + 2 * day, 1))
        assertTrue(Shelf.expired(listOf(note), 3000 + 9 * day, 0).isEmpty())
    }

    @Test
    fun restoreAndNames() {
        assertEquals(listOf("t", "p", "i"), Shelf.restore(listOf(note, png), listOf(pdf)).map { it.id })
        val twin = pdf.copy(id = "p2", name = "Report.pdf")
        assertEquals(listOf("text-1.txt", "Report.pdf", "Report (2).pdf"), Shelf.entryNames(listOf(note, pdf, twin)))
        assertEquals(listOf("_.._x"), Shelf.entryNames(listOf(pdf.copy(name = "/../x"))))
        assertEquals("application/pdf", Shelf.shareMime(listOf(pdf)))
    }
}

class CopyWordsTest {
    @Test
    fun buttonsAndToasts() {
        assertTrue(CopyWords.isCopy(listOf(null, "Copy")))
        assertTrue(CopyWords.isCopy(listOf("Link copied to clipboard")))
        assertTrue(CopyWords.isCopy(listOf("تم النسخ إلى الحافظة")))
        assertTrue(!CopyWords.isCopy(listOf("Copyright 2024", "photocopy shop", "How I copied an essay from a friend and got caught by the teacher")))
    }
}
