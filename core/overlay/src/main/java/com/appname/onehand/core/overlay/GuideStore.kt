package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.appname.onehand.core.model.Guide
import com.appname.onehand.core.model.GuideStep
import java.io.File

/** The pictures and words of the step guide being made; they stay until the guide is cleared. */
internal object GuideStore {
    private fun dir(context: Context) = File(context.filesDir, "guide").apply { mkdirs() }

    private fun index(context: Context) = File(dir(context), "index.json")

    @Synchronized
    fun load(context: Context): Guide = Guide.decode(runCatching { index(context).readText() }.getOrNull())

    @Synchronized
    fun save(context: Context, guide: Guide) {
        runCatching {
            val next = File(dir(context), "index.tmp")
            next.writeText(guide.encode())
            check(next.renameTo(index(context)))
        }
    }

    fun file(context: Context, name: String) = File(dir(context), File(name).name)

    /** @return the number of the new step, or 0 when it could not be added. */
    @Synchronized
    fun add(context: Context, picture: Bitmap, caption: String = ""): Int {
        val guide = load(context)
        if (guide.full) return 0
        var stamp = System.currentTimeMillis()
        while (file(context, "$stamp.png").exists()) stamp++
        val name = "$stamp.png"
        if (!setImage(context, name, picture)) return 0
        val next = guide.add(GuideStep(name, caption))
        save(context, next)
        return next.steps.size
    }

    @Synchronized
    fun setImage(context: Context, name: String, picture: Bitmap): Boolean =
        runCatching { file(context, name).outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrDefault(false)

    /** The picture of a step, made smaller until its longer side is near [side]. */
    fun image(context: Context, name: String, side: Int = Int.MAX_VALUE): Bitmap? {
        val path = file(context, name).path
        val options = BitmapFactory.Options()
        if (side != Int.MAX_VALUE) {
            options.inJustDecodeBounds = true
            BitmapFactory.decodeFile(path, options)
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= side) options.inSampleSize *= 2
            options.inJustDecodeBounds = false
        }
        return BitmapFactory.decodeFile(path, options)
    }

    @Synchronized
    fun remove(context: Context, name: String) {
        save(context, load(context).remove(name))
        file(context, name).delete()
    }

    @Synchronized
    fun clear(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
    }
}
