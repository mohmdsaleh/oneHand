package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkToolsTest {
    @Test
    fun drawingsSurviveSaving() {
        val doc = MarkDoc(
            listOf(
                Mark(MarkTool.CALLOUT, listOf(Pt(1f, 2f), Pt(30f, 40f)), -1, 4f, text = "هنا", font = 2, locked = true),
                Mark(MarkTool.STAMP, listOf(Pt(5f, 5f)), -1, 8f, text = "✓"),
            ),
        )
        assertEquals(doc, MarkDoc.fromJson(doc.toJson()))
    }

    @Test
    fun stylesAreKeptOnceAndLimited() {
        var all = emptyList<MarkStyle>()
        repeat(12) { all = MarkStyle.add(all, MarkStyle(MarkTool.PEN, it, 4f)) }
        all = MarkStyle.add(all, all[3])
        assertEquals(MarkStyle.MAX, all.size)
        assertEquals(all, all.distinct())
        assertEquals(all, MarkStyle.decode(MarkStyle.encode(all)))
    }

    @Test
    fun layersAndAlignment() {
        assertEquals(listOf("b", "d", "a", "c"), MarkLayers.reorder(listOf("a", "b", "c", "d"), setOf(0, 2), front = true))
        val boxes = listOf(SelBox(10f, 0f, 20f, 10f), SelBox(40f, 30f, 80f, 50f))
        assertEquals(listOf(Pt(0f, 0f), Pt(-30f, 0f)), MarkLayers.align(boxes, MarkAlign.LEFT))
        assertEquals(listOf(Pt(0f, 40f), Pt(0f, 0f)), MarkLayers.align(boxes, MarkAlign.BOTTOM))
    }

    @Test
    fun joinedPicturesShareOneSide() {
        val beside = PictureJoin.layout(100, 200, 50, 50, beside = true)
        assertEquals(300, beside.width)
        assertEquals(200, beside.height)
        val below = PictureJoin.layout(100, 200, 50, 50, beside = false)
        assertEquals(300, below.height)
        val huge = PictureJoin.layout(4000, 4000, 4000, 4000, beside = true)
        assertTrue(huge.width.toLong() * huge.height <= 16_100_000L)
    }

    @Test
    fun findsPrivateWords() {
        assertEquals(setOf(1), Sensitive.words(listOf("mail:", "someone@example.com", "now")))
        assertEquals(setOf(1, 2, 3), Sensitive.words(listOf("call", "+966", "55", "1234567")))
        assertEquals(setOf(0), Sensitive.words(listOf("٠٥٥١٢٣٤٥٦٧")))
        assertEquals(emptySet<Int>(), Sensitive.words(listOf("on", "2024-03-15", "room", "214")))
    }
}
