package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfRenameTest {
    private val file = ShelfItem(id = "f", file = "x1.pdf", mime = "application/pdf", name = "old.pdf")
    private val text = ShelfItem(id = "t", text = "first line\nsecond")

    @Test fun renameKeepsTheEnding() {
        val items = Shelf.rename(Shelf.rename(listOf(file, text), "f", "my/report"), "t", "Shopping")
        assertEquals("my_report.pdf", items[0].title)
        assertEquals("Shopping", items[1].title)
        assertEquals("first line", Shelf.rename(items, "t", "")[1].title)
    }

    @Test fun rangeRunsBothWays() {
        val shown = listOf(file, text, file.copy(id = "z"))
        assertEquals(setOf("f", "t", "z"), Shelf.range(shown, "z", "f"))
        assertEquals(setOf("t"), Shelf.range(shown, null, "t"))
    }
}
