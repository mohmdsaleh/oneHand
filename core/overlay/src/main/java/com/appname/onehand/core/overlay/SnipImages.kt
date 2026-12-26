package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import com.appname.onehand.core.model.SnipGeometry
import java.io.File
import java.util.UUID

/** What can be done with a cut-out picture: clipboard, share, gallery, joining several into one. */
internal object SnipImages {
    private const val DAY = 24L * 60 * 60 * 1000

    fun dir(context: Context) = File(context.cacheDir, "snips").apply { mkdirs() }

    /** A file in the cache that other apps may read through [ShelfProvider]. Old ones are removed on the way. */
    private fun publish(context: Context, bitmap: Bitmap): Uri? = runCatching {
        val dir = dir(context)
        val old = System.currentTimeMillis() - DAY
        dir.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        val name = "snip-" + UUID.randomUUID().toString().take(8) + ".png"
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Uri.parse("content://" + context.packageName + ".shelf/snip/" + name)
    }.getOrNull()

    /** The pictures as something that can be dragged into another app. */
    fun dragClip(context: Context, bitmaps: List<Bitmap>): ClipData? {
        val uris = bitmaps.mapNotNull { publish(context, it) }
        if (uris.isEmpty()) return null
        // Not labelled "OneHand": the shelf turns those away, and a pinned picture may be dropped on it.
        val clip = ClipData("picture", arrayOf("image/png"), ClipData.Item(uris[0]))
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        return clip
    }

    private fun toast(context: Context, res: Int) = Toast.makeText(context, res, Toast.LENGTH_SHORT).show()

    fun copy(context: Context, bitmap: Bitmap) {
        val uri = publish(context, bitmap)
        val ok = uri != null && runCatching {
            context.getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(ClipData("OneHand", arrayOf("image/png"), ClipData.Item(uri)))
        }.isSuccess
        toast(context, if (ok) R.string.shelf_copied else R.string.snip_failed)
    }

    /** Hands the picture to the Google app, which searches it with Lens. */
    fun lens(context: Context, bitmap: Bitmap): Boolean {
        val uri = publish(context, bitmap) ?: return false
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .setPackage("com.google.android.googlequicksearchbox")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("picture", uri)
        return runCatching { context.startActivity(send, sameScreen(context)) }.isSuccess
    }

    /** Opens the size chooser, which then shares. */
    fun share(context: Context, bitmaps: List<Bitmap>) {
        val app = context.applicationContext
        Thread {
            val names = ArrayList(bitmaps.mapNotNull { publish(app, it)?.lastPathSegment })
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                val open = Intent(app, ShareSizeActivity::class.java)
                    .putStringArrayListExtra(ShareSizeActivity.EXTRA_NAMES, names)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (names.isEmpty() || runCatching { app.startActivity(open, sameScreen(context)) }.isFailure) toast(app, R.string.snip_failed)
            }
        }.start()
    }

    /** Writes into Pictures/OneHand, which needs no permission from Android 10 on. */
    fun save(context: Context, bitmap: Bitmap) {
        val app = context.applicationContext
        Thread {
            val ok = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "OneHand-" + System.currentTimeMillis() + ".png")
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/OneHand")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = app.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                val written = resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (!written) { resolver.delete(uri, null, null); error("write") }
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }.isSuccess
            android.os.Handler(android.os.Looper.getMainLooper()).post { toast(app, if (ok) R.string.snip_saved else R.string.snip_failed) }
        }.start()
    }

    /** All the pictures one under the other; null when there is nothing to join or no memory for it. */
    fun combine(bitmaps: List<Bitmap>): Bitmap? = runCatching {
        if (bitmaps.isEmpty()) return null
        val layout = SnipGeometry.column(bitmaps.map { it.width to it.height }, gap = 12, maxHeight = 8000)
        val out = Bitmap.createBitmap(maxOf(1, layout.width), maxOf(1, layout.height), Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(0xFFFFFFFF.toInt())
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        bitmaps.forEachIndexed { i, b ->
            val w = b.width * layout.scale
            val left = (out.width - w) / 2f
            val top = layout.tops[i].toFloat()
            canvas.drawBitmap(b, null, android.graphics.RectF(left, top, left + w, top + b.height * layout.scale), paint)
        }
        out
    }.getOrNull()
}
