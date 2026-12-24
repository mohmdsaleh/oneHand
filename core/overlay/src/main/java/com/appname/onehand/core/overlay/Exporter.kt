package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import com.appname.onehand.core.model.GifWriter
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import com.appname.onehand.core.model.MarkText
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.appname.onehand.core.model.Shelf
import com.appname.onehand.core.model.ShelfItem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Turns shelf items and documents into one file (ZIP, PDF or TXT) that can be shared or saved. */
internal object Exporter {
    private const val PAGE_W = 595 // A4 in points
    private const val PAGE_H = 842
    private const val MARGIN = 40

    /** A new file in the folder the provider may hand out; older exports of a day ago are removed. */
    private fun target(context: Context, name: String): File {
        val dir = SnipImages.dir(context)
        val dayAgo = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        dir.listFiles()?.filter { it.name.startsWith("export-") && it.lastModified() < dayAgo }?.forEach { it.delete() }
        val clean = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(60).ifBlank { "OneHand" }
        return File(dir, "export-$clean")
    }

    fun uri(context: Context, file: File): Uri =
        Uri.parse("content://" + context.packageName + ".shelf/snip/" + Uri.encode(file.name))

    fun txt(context: Context, title: String, text: String): File? = runCatching {
        target(context, "$title.txt").apply { writeText(text) }
    }.getOrNull()

    fun zip(context: Context, items: List<ShelfItem>, title: String): File? = runCatching {
        val out = target(context, "$title.zip")
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            items.zip(Shelf.entryNames(items)).forEach { (item, name) ->
                if (!item.isText && !ShelfStore.file(context, item.file).isFile) return@forEach
                zip.putNextEntry(ZipEntry(name))
                if (item.isText) zip.write(item.text.toByteArray())
                else ShelfStore.file(context, item.file).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        out
    }.getOrNull()

    /** Texts flow over as many pages as they need, pictures get a page each, other files are listed by name. */
    fun pdf(context: Context, items: List<ShelfItem>, title: String, styled: CharSequence? = null): File? = runCatching {
        val pdf = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        var y = MARGIN
        val width = PAGE_W - 2 * MARGIN
        val bottom = PAGE_H - MARGIN
        fun finish() { page?.let { pdf.finishPage(it) }; page = null }
        fun canvas(): Canvas {
            val open = page ?: pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++number).create()).also { page = it; y = MARGIN }
            return open.canvas
        }
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 12f; color = 0xFF000000.toInt() }

        fun write(text: CharSequence) {
            if (text.isEmpty()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(3f, 1f).build()
            var line = 0
            while (line < layout.lineCount) {
                val c = canvas()
                val top = layout.getLineTop(line)
                var end = line
                while (end < layout.lineCount && y + layout.getLineBottom(end) - top <= bottom) end++
                if (end == line) {
                    // Nothing fits under what is already there: go on on a fresh page.
                    if (y > MARGIN) { finish(); continue }
                    end = line + 1
                }
                val height = layout.getLineBottom(end - 1) - top
                c.save()
                c.translate(MARGIN.toFloat(), (y - top).toFloat())
                c.clipRect(0, top, width, top + height)
                layout.draw(c)
                c.restore()
                y += height
                line = end
                if (line < layout.lineCount) finish()
            }
            y += 14
        }

        if (styled != null) write(styled)
        for (item in items) {
            when {
                item.isText -> write(item.text)
                item.isImage -> {
                    val path = ShelfStore.file(context, item.file).path
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    val options = BitmapFactory.Options()
                    options.inSampleSize = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= 1600) options.inSampleSize *= 2
                    val bitmap = BitmapFactory.decodeFile(path, options) ?: continue
                    finish()
                    val c = canvas()
                    val scale = minOf(width.toFloat() / bitmap.width, (bottom - MARGIN).toFloat() / bitmap.height, 1f)
                    val w = bitmap.width * scale
                    val h = bitmap.height * scale
                    val left = (PAGE_W - w) / 2f
                    c.drawBitmap(bitmap, null, RectF(left, MARGIN.toFloat(), left + w, MARGIN + h), null)
                    bitmap.recycle()
                    y = (MARGIN + h).toInt() + 14
                }
                else -> write("📎 " + item.title)
            }
        }
        if (number == 0) canvas()
        finish()
        val out = target(context, "$title.pdf")
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        out
    }.getOrNull()

    /** A document as PDF: headings large and bold, real bullets and boxes. */
    fun docPdf(context: Context, title: String, text: String): File? {
        val styled = SpannableStringBuilder()
        text.lines().forEachIndexed { i, line ->
            if (i > 0) styled.append('\n')
            val from = styled.length
            styled.append(MarkText.printable(line))
            val mark = MarkText.prefixOf(line)
            if (mark.startsWith("#")) {
                styled.setSpan(RelativeSizeSpan(if (mark == "# ") 1.6f else 1.3f), from, styled.length, 0)
                styled.setSpan(StyleSpan(Typeface.BOLD), from, styled.length, 0)
            }
        }
        return pdf(context, emptyList(), title, styled)
    }

    /** One picture per page, each page shaped like its picture. */
    fun picturesPdf(context: Context, pictures: List<Bitmap>, title: String): File? = runCatching {
        val pdf = PdfDocument()
        pictures.forEachIndexed { i, picture ->
            val h = (PAGE_W.toLong() * picture.height / picture.width).toInt().coerceIn(1, 14_000)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, h, i + 1).create())
            page.canvas.drawBitmap(picture, null, RectF(0f, 0f, PAGE_W.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
        }
        val out = target(context, "$title.pdf")
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        out
    }.getOrNull()

    /** The pictures as an animation that repeats, the last one staying longer. */
    fun gif(context: Context, frames: List<Bitmap>, title: String): File? = runCatching {
        val w = frames.first().width
        val h = frames.first().height
        fun pixels(b: Bitmap) = IntArray(w * h).also { b.getPixels(it, 0, w, 0, 0, w, h) }
        val out = target(context, "$title.gif")
        out.outputStream().buffered().use { stream ->
            // The colours come from the plain picture and the finished drawing.
            val writer = GifWriter(stream, w, h, listOf(pixels(frames.first()), pixels(frames.last())))
            frames.forEachIndexed { i, frame -> writer.frame(pixels(frame), if (i == frames.lastIndex) 2500 else 800) }
            writer.finish()
        }
        out
    }.getOrNull()

    fun share(context: Context, file: File, mime: String) {
        val uri = uri(context, file)
        val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(chooser) }
    }
}
