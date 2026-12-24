package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.os.ParcelFileDescriptor
import android.graphics.pdf.PdfRenderer
import com.appname.onehand.core.model.GifWriter
import com.appname.onehand.core.model.Guide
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

    /** A numbered guide: a title, then each step with its words above its picture. */
    fun guidePdf(context: Context, guide: Guide, fileTitle: String): File? = runCatching {
        val pdf = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        var y = MARGIN.toFloat()
        val width = PAGE_W - 2 * MARGIN
        val bottom = (PAGE_H - MARGIN).toFloat()
        fun finish() { page?.let { pdf.finishPage(it) }; page = null }
        fun canvas(): Canvas {
            val open = page ?: pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++number).create()).also { page = it; y = MARGIN.toFloat() }
            return open.canvas
        }
        fun layout(text: String, size: Float, wide: Int, bold: Boolean): StaticLayout {
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                color = 0xFF000000.toInt()
                if (bold) typeface = Typeface.DEFAULT_BOLD
            }
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, wide).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        }
        fun draw(c: Canvas, text: StaticLayout, x: Float, top: Float) {
            c.save()
            c.translate(x, top)
            text.draw(c)
            c.restore()
        }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        if (guide.title.isNotBlank()) {
            val title = layout(guide.title, 20f, width, true)
            draw(canvas(), title, MARGIN.toFloat(), y)
            y += title.height + 18
        }
        guide.steps.forEachIndexed { i, step ->
            val picture = GuideStore.image(context, step.file, 1600) ?: return@forEachIndexed
            val words = layout(step.caption, 13f, width - 34, false)
            val head = maxOf(24f, if (step.caption.isBlank()) 0f else words.height + 4f)
            // Two steps fit on a page when the pictures are wide; a tall one takes what it needs.
            val k = minOf(width.toFloat() / picture.width, minOf(540f, bottom - MARGIN - head - 8) / picture.height)
            val w = picture.width * k
            val h = picture.height * k
            if (page != null && y + head + 8 + h > bottom) finish()
            val c = canvas()
            val rtl = step.caption.isNotBlank() && words.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
            val dotX = if (rtl) PAGE_W - MARGIN - 12f else MARGIN + 12f
            dot.color = 0xFF1E88E5.toInt()
            c.drawCircle(dotX, y + 12, 12f, dot)
            dot.color = 0xFFFFFFFF.toInt()
            dot.textSize = 13f
            dot.textAlign = Paint.Align.CENTER
            dot.typeface = Typeface.DEFAULT_BOLD
            c.drawText("${i + 1}", dotX, y + 16.5f, dot)
            if (step.caption.isNotBlank()) draw(c, words, if (rtl) MARGIN.toFloat() else MARGIN + 34f, y + 3)
            y += head + 8
            val left = (PAGE_W - w) / 2f
            c.drawBitmap(picture, null, RectF(left, y, left + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
            dot.style = Paint.Style.STROKE
            dot.color = 0xFFCCCCCC.toInt()
            c.drawRect(left, y, left + w, y + h, dot)
            dot.style = Paint.Style.FILL
            picture.recycle()
            y += h + 18
        }
        if (number == 0) canvas()
        finish()
        val out = target(context, "$fileTitle.pdf")
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        out
    }.getOrNull()

    /** One step of a guide as a picture [width] wide: its number and words, then the screenshot. */
    private fun stepPicture(context: Context, guide: Guide, index: Int, width: Int): Bitmap? {
        val step = guide.steps[index]
        val picture = GuideStore.image(context, step.file, width * 2) ?: return null
        val pad = width / 30
        val dot = width / 24f
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = width / 26f; color = 0xFF000000.toInt() }
        val words = StaticLayout.Builder.obtain(step.caption, 0, step.caption.length, paint, (width - pad * 3 - dot * 2).toInt().coerceAtLeast(10)).build()
        val head = maxOf(dot * 2, if (step.caption.isBlank()) 0f else words.height.toFloat()).toInt() + pad * 2
        val tall = (width.toLong() * picture.height / picture.width).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(width, head + tall, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFFFFFFFF.toInt())
        val rtl = step.caption.isNotBlank() && words.getParagraphDirection(0) == Layout.DIR_RIGHT_TO_LEFT
        val x = if (rtl) width - pad - dot else pad + dot
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.color = 0xFF1E88E5.toInt()
        canvas.drawCircle(x, pad + dot, dot, fill)
        fill.color = 0xFFFFFFFF.toInt()
        fill.textSize = dot * 1.1f
        fill.textAlign = Paint.Align.CENTER
        fill.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText("${index + 1}", x, pad + dot * 1.4f, fill)
        if (step.caption.isNotBlank()) {
            canvas.save()
            canvas.translate(if (rtl) pad.toFloat() else pad * 2 + dot * 2, pad.toFloat())
            words.draw(canvas)
            canvas.restore()
        }
        canvas.drawBitmap(picture, null, RectF(0f, head.toFloat(), width.toFloat(), (head + tall).toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        picture.recycle()
        return out
    }

    /** All the steps one under the other; narrower when there are many, so the picture stays a usable size. */
    fun guideImage(context: Context, guide: Guide, fileTitle: String): File? = runCatching {
        fun heights(width: Int) = guide.steps.sumOf { step ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(GuideStore.file(context, step.file).path, bounds)
            if (bounds.outWidth <= 0) 0L else width.toLong() * bounds.outHeight / bounds.outWidth + width / 6
        }
        val width = (1080L * 16_000 / maxOf(16_000L, heights(1080))).toInt().coerceAtLeast(240)
        val parts = guide.steps.indices.mapNotNull { stepPicture(context, guide, it, width) }
        val titleSize = width / 18
        val titleHeight = if (guide.title.isBlank()) 0 else titleSize * 2
        val gap = width / 40
        val out = Bitmap.createBitmap(width, titleHeight + parts.sumOf { it.height + gap }, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFFEEEEEE.toInt())
        if (titleHeight > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = 0xFFFFFFFF.toInt()
            canvas.drawRect(0f, 0f, width.toFloat(), titleHeight.toFloat(), p)
            p.color = 0xFF000000.toInt()
            p.textSize = titleSize.toFloat()
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText(guide.title, width / 2f, titleSize * 1.35f, p)
        }
        var y = titleHeight
        parts.forEach {
            canvas.drawBitmap(it, 0f, y.toFloat(), null)
            y += it.height + gap
            it.recycle()
        }
        val file = target(context, "$fileTitle.png")
        file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
        file
    }.getOrNull()

    /** The steps one after another as a repeating animation. */
    fun guideGif(context: Context, guide: Guide, fileTitle: String): File? = runCatching {
        val width = 480
        val height = guide.steps.indices.maxOf { i -> stepPicture(context, guide, i, width)?.let { b -> b.height.also { b.recycle() } } ?: 1 }
            .coerceAtMost(1300)
        fun frame(i: Int): IntArray {
            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(0xFFFFFFFF.toInt())
            stepPicture(context, guide, i, width)?.let {
                val k = minOf(1f, height.toFloat() / it.height)
                val w = width * k
                canvas.drawBitmap(it, null, RectF((width - w) / 2f, 0f, (width + w) / 2f, it.height * k), Paint(Paint.FILTER_BITMAP_FLAG))
                it.recycle()
            }
            return IntArray(width * height).also { out.getPixels(it, 0, width, 0, 0, width, height); out.recycle() }
        }
        val file = target(context, "$fileTitle.gif")
        file.outputStream().buffered().use { stream ->
            val last = guide.steps.lastIndex
            val samples = listOf(0, last / 2, last).distinct().map { frame(it) }
            val writer = GifWriter(stream, width, height, samples)
            guide.steps.indices.forEach { writer.frame(frame(it), 2200) }
            writer.finish()
        }
        file
    }.getOrNull()

    /**
     * What the guide will look like when exported, made by the same code as the export itself: the pages of the
     * PDF, the long picture cut into screens, or the frames of the animation.
     */
    fun guidePreview(context: Context, guide: Guide, format: GuideFormat): List<Bitmap> = runCatching {
        when (format) {
            GuideFormat.PDF -> {
                val file = guidePdf(context, guide, "preview") ?: return@runCatching emptyList()
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { source ->
                    PdfRenderer(source).use { pdf ->
                        (0 until pdf.pageCount).map { i ->
                            pdf.openPage(i).use { page ->
                                val out = Bitmap.createBitmap(600, (600L * page.height / page.width).toInt(), Bitmap.Config.ARGB_8888)
                                out.eraseColor(0xFFFFFFFF.toInt())
                                page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                out
                            }
                        }
                    }
                }.also { file.delete() }
            }
            GuideFormat.IMAGE -> {
                val file = guideImage(context, guide, "preview") ?: return@runCatching emptyList()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                val options = BitmapFactory.Options().apply { inSampleSize = if (bounds.outWidth >= 1000) 2 else 1 }
                val whole = BitmapFactory.decodeFile(file.path, options) ?: return@runCatching emptyList()
                file.delete()
                // Too tall to show in one piece.
                (0 until whole.height step 1200).map { y -> Bitmap.createBitmap(whole, 0, y, whole.width, minOf(1200, whole.height - y)) }
            }
            GuideFormat.GIF -> guide.steps.indices.mapNotNull { stepPicture(context, guide, it, 480) }
        }
    }.getOrDefault(emptyList())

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
