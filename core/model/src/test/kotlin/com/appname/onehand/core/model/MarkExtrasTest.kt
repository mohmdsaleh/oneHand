package com.appname.onehand.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.random.Random

class MarkExtrasTest {
    @Test
    fun highlightFollowsWords() {
        val line = listOf(SelBox(0f, 0f, 40f, 20f), SelBox(50f, 0f, 90f, 20f), SelBox(100f, 0f, 140f, 20f))
        val below = listOf(SelBox(0f, 40f, 90f, 60f))
        val got = TextSnap.boxes(listOf(line, below), listOf(Pt(10f, 12f), Pt(70f, 9f)))
        assertEquals(listOf(SelBox(0f, 0f, 90f, 20f)), got)
        assertTrue(TextSnap.boxes(listOf(line), listOf(Pt(10f, 200f))).isEmpty())
    }

    @Test
    fun colorsAndFill() {
        val white = 0xFFFFFFFF.toInt()
        val blue = 0xFF0000CC.toInt()
        val pixels = IntArray(100) { if (it % 7 == 0) blue else white }
        assertEquals(white, ColorSample.usual(pixels))
        assertEquals(blue, ColorSample.ink(pixels, white))
        // A shading from left to right comes back exactly.
        val w = 9
        val h = 5
        val shade = IntArray(w * h) { (0xFF shl 24) or ((it % w) * 10 shl 16) }
        val holed = shade.copyOf().also { for (y in 1 until h - 1) for (x in 1 until w - 1) it[y * w + x] = blue }
        assertTrue(Inpaint.fill(holed, w, h).contentEquals(shade))
    }

    @Test
    fun arrowDrawnInTwoStrokes() {
        val a = Pt(0f, 0f)
        val b = Pt(200f, 0f)
        val head = listOf(Pt(170f, -25f), Pt(185f, -12f), Pt(200f, 0f), Pt(185f, 12f), Pt(170f, 25f))
        assertEquals(1, ShapeRecognizer.headAt(head, a, b))
        assertNull(ShapeRecognizer.headAt(listOf(Pt(100f, 50f), Pt(120f, 80f), Pt(140f, 50f)), a, b))
    }

    @Test
    fun slantedRectangle() {
        val corners = listOf(Pt(0f, 0f), Pt(300f, 0f), Pt(300f, 100f), Pt(0f, 100f), Pt(0f, 0f))
        val loop = corners.zipWithNext().flatMap { (p, q) -> (0 until 20).map { Pt(p.x + (q.x - p.x) * it / 20f, p.y + (q.y - p.y) * it / 20f) } } + corners.first()
        val turned = loop.map { MarkGeometry.rotate(it, Pt(150f, 50f), 30f) }
        val shape = ShapeRecognizer.recognize(turned, 20f)!!
        assertEquals(MarkTool.RECT, shape.tool)
        assertEquals(30f, shape.angle, 2.1f)
        assertEquals(300f, shape.to.x - shape.from.x, 12f)
    }

    private fun loop(vararg corners: Pt): List<Pt> {
        val all = corners.toList() + corners.first()
        return all.zipWithNext().flatMap { (p, q) -> (0 until 25).map { Pt(p.x + (q.x - p.x) * it / 25f, p.y + (q.y - p.y) * it / 25f) } } + corners.first()
    }

    @Test
    fun squaresStaySquares() {
        // A shaky square with rounded corners, which used to be taken for a circle.
        val square = loop(
            Pt(20f, 0f), Pt(100f, 4f), Pt(180f, 0f), Pt(200f, 20f), Pt(196f, 100f), Pt(200f, 180f),
            Pt(180f, 200f), Pt(100f, 196f), Pt(20f, 200f), Pt(0f, 180f), Pt(4f, 100f), Pt(0f, 20f),
        )
        assertEquals(MarkTool.RECT, ShapeRecognizer.recognize(square, 20f)!!.tool)
        val circle = (0..80).map { Pt(100f + 100f * kotlin.math.cos(it * Math.PI / 40).toFloat(), 100f + 100f * kotlin.math.sin(it * Math.PI / 40).toFloat()) }
        assertEquals(MarkTool.OVAL, ShapeRecognizer.recognize(circle, 20f)!!.tool)
        assertEquals(MarkTool.TRIANGLE, ShapeRecognizer.recognize(loop(Pt(100f, 0f), Pt(200f, 180f), Pt(0f, 180f)), 20f)!!.tool)
        // Upside down has no ready shape: it is left as drawn, not turned the other way up.
        assertNull(ShapeRecognizer.recognize(loop(Pt(0f, 0f), Pt(200f, 0f), Pt(100f, 180f)), 20f))
    }

    @Test
    fun mostUsedFirst() {
        assertEquals(listOf("c", "d", "a"), MostUsed.top(mapOf("c" to 5, "d" to 2), listOf("a", "b", "c"), 3))
    }

    @Test
    fun measuresInOwnUnit() {
        assertEquals(20f to "cm", Calibration.parse("20 cm"))
        assertEquals(2.5f to "سم", Calibration.parse("٢٫٥ سم"))
        assertNull(Calibration.parse("abc"))
        assertEquals("300 px", Calibration.label(300f, null))
        assertEquals("7.5 cm", Calibration.label(150f, 200f to (10f to "cm")))
    }

    @Test
    fun gifReadsBack() {
        val w = 120
        val h = 90
        val random = Random(1)
        // Noise fills the code table several times over, which is where a GIF writer usually breaks.
        val colors = intArrayOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF0000.toInt(), 0xFF00FF00.toInt())
        val first = IntArray(w * h) { colors[random.nextInt(4)] }
        val second = first.copyOf().also { for (y in 10 until 40) for (x in 20 until 60) it[y * w + x] = 0xFF0000FF.toInt() }
        val bytes = ByteArrayOutputStream()
        GifWriter(bytes, w, h, listOf(first, second)).apply { frame(first, 500); frame(second, 900); finish() }
        val reader = ImageIO.getImageReadersByFormatName("gif").next()
        reader.input = ImageIO.createImageInputStream(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(2, reader.getNumImages(true))
        val one = reader.read(0)
        for (y in 0 until h) for (x in 0 until w) assertEquals(first[y * w + x], one.getRGB(x, y))
        val two = reader.read(1)
        assertEquals(40, two.width)
        assertEquals(30, two.height)
        assertEquals(0xFF0000FF.toInt(), two.getRGB(5, 5))
    }
}
