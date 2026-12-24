package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.appname.onehand.core.model.Corner
import com.appname.onehand.core.model.MarkTool
import com.appname.onehand.core.model.Placement
import android.util.LruCache
import com.appname.onehand.core.model.Mark
import com.appname.onehand.core.model.MarkDoc
import com.appname.onehand.core.model.MarkStyle
import java.io.File
import java.util.UUID

/** What the editor keeps between uses: favourite pens, picture stamps and drawings that can be changed later. */
internal object MarkStore {
    private const val MAX_DRAWINGS = 30
    private const val MAX_STAMPS = 20
    private val cache = LruCache<String, Bitmap>(8)

    private fun prefs(context: Context) = context.getSharedPreferences("markup", Context.MODE_PRIVATE)

    /** Colours picked lately, newest first. */
    fun recentColors(context: Context): List<Int> =
        prefs(context).getString("recent_colors", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }

    fun addRecentColor(context: Context, color: Int): List<Int> {
        val solid = color or (0xFF shl 24)
        val next = (listOf(solid) + recentColors(context).filter { it != solid }).take(8)
        prefs(context).edit().putString("recent_colors", next.joinToString(",")).apply()
        return next
    }

    /** The colour and size each tool was last used with. */
    fun toolStyles(context: Context): MutableMap<MarkTool, MarkStyle> =
        MarkStyle.decode(prefs(context).getString("per_tool", null)).associateBy { it.tool }.toMutableMap()

    fun saveToolStyles(context: Context, styles: Map<MarkTool, MarkStyle>) {
        prefs(context).edit().putString("per_tool", MarkStyle.encode(styles.values.toList())).apply()
    }

    /** How often each tool and colour was drawn with, as "name" to times. */
    fun usage(context: Context, kind: String): Map<String, Int> =
        prefs(context).getString("usage_$kind", "").orEmpty().split(';').mapNotNull {
            val (name, times) = it.split('=').takeIf { parts -> parts.size == 2 } ?: return@mapNotNull null
            name to (times.toIntOrNull() ?: return@mapNotNull null)
        }.toMap()

    fun countUse(context: Context, kind: String, name: String) {
        val all = usage(context, kind).toMutableMap()
        all[name] = (all[name] ?: 0) + 1
        prefs(context).edit().putString("usage_$kind", all.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    /** Words typed often, offered as buttons while typing; [usual] until the list is changed. */
    fun phrases(context: Context, usual: List<String>): List<String> =
        prefs(context).getString("phrases", null)?.split('\n')?.filter { it.isNotBlank() } ?: usual

    fun savePhrases(context: Context, phrases: List<String>) {
        prefs(context).edit().putString("phrases", phrases.joinToString("\n")).apply()
    }

    fun styles(context: Context): List<MarkStyle> = MarkStyle.decode(prefs(context).getString("styles", null))

    fun saveStyles(context: Context, all: List<MarkStyle>) {
        prefs(context).edit().putString("styles", MarkStyle.encode(all)).apply()
    }

    private fun stampDir(context: Context) = File(context.filesDir, "stamps").apply { mkdirs() }

    /** Newest first. */
    fun stamps(context: Context): List<String> =
        stampDir(context).listFiles().orEmpty().sortedByDescending { it.lastModified() }.map { it.name }

    fun stamp(context: Context, name: String): Bitmap? = cache.get(name)
        ?: BitmapFactory.decodeFile(File(stampDir(context), File(name).name).path)?.also { cache.put(name, it) }

    fun addStamp(context: Context, picture: Bitmap): String? = runCatching {
        val long = maxOf(picture.width, picture.height)
        val small = if (long <= 1200) picture else Bitmap.createScaledBitmap(
            picture, (picture.width * 1200 / long).coerceAtLeast(1), (picture.height * 1200 / long).coerceAtLeast(1), true,
        )
        val name = UUID.randomUUID().toString().take(10) + ".png"
        File(stampDir(context), name).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        stamps(context).drop(MAX_STAMPS).forEach { removeStamp(context, it) }
        name
    }.getOrNull()

    fun removeStamp(context: Context, name: String) {
        cache.remove(name)
        File(stampDir(context), File(name).name).delete()
    }

    /** The watermark and signature added to pictures that leave the editor. */
    data class Brand(
        val auto: Boolean = false, val text: String = "", val textCorner: Corner = Corner.BOTTOM_LEFT,
        val signature: String = "", val signatureCorner: Corner = Corner.BOTTOM_RIGHT,
    )

    fun brand(context: Context): Brand = prefs(context).let { p ->
        fun corner(key: String, or: Corner) = Corner.entries.getOrElse(p.getInt(key, or.ordinal)) { or }
        Brand(
            p.getBoolean("brand_auto", false), p.getString("brand_text", "").orEmpty(), corner("brand_corner", Corner.BOTTOM_LEFT),
            p.getString("brand_sign", "").orEmpty(), corner("brand_sign_corner", Corner.BOTTOM_RIGHT),
        )
    }

    fun saveBrand(context: Context, brand: Brand) {
        prefs(context).edit().putBoolean("brand_auto", brand.auto).putString("brand_text", brand.text)
            .putInt("brand_corner", brand.textCorner.ordinal).putString("brand_sign", brand.signature)
            .putInt("brand_sign_corner", brand.signatureCorner.ordinal).apply()
    }

    /** [picture] with the watermark and signature on it, when they are switched on. */
    fun branded(context: Context, picture: Bitmap): Bitmap {
        val brand = brand(context)
        if (!brand.auto || (brand.text.isBlank() && brand.signature.isEmpty())) return picture
        val out = picture.copy(Bitmap.Config.ARGB_8888, true) ?: return picture
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()
        val unit = minOf(w, h) / 100f
        if (brand.signature.isNotEmpty()) stamp(context, brand.signature)?.let { sign ->
            val wide = minOf(w * 0.24f, unit * 30)
            val tall = wide * sign.height / sign.width
            val at = Placement.corner(w, h, wide, tall, brand.signatureCorner, unit * 2)
            canvas.drawBitmap(sign, null, RectF(at.x, at.y, at.x + wide, at.y + tall), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        if (brand.text.isNotBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.textSize = maxOf(12f, unit * 3.6f)
            paint.color = 0xB3FFFFFF.toInt()
            paint.setShadowLayer(paint.textSize * 0.15f, 1f, 1f, 0xB3000000.toInt())
            val at = Placement.corner(w, h, paint.measureText(brand.text), paint.textSize * 1.3f, brand.textCorner, unit * 2)
            canvas.drawText(brand.text, at.x, at.y + paint.textSize, paint)
        }
        return out
    }

    private fun overlayDir(context: Context) = File(context.filesDir, "overlays").apply { mkdirs() }

    /** Keeps a picture that is laid over another, so that saved drawings can show it again. */
    fun addOverlay(context: Context, picture: Bitmap): String? = runCatching {
        // Old ones that no saved drawing uses are cleared away.
        val dayAgo = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        val used = drawings(context).flatMap { id ->
            runCatching { MarkDoc.fromJson(File(drawingDir(context), "$id.json").readText())?.marks }.getOrNull().orEmpty()
        }.map { it.text }.toSet()
        overlayDir(context).listFiles()?.filter { it.lastModified() < dayAgo && "pic:${it.name}" !in used }?.forEach { it.delete() }
        val k = minOf(1f, 1600f / maxOf(picture.width, picture.height))
        val small = if (k < 1f) Bitmap.createScaledBitmap(picture, (picture.width * k).toInt().coerceAtLeast(1), (picture.height * k).toInt().coerceAtLeast(1), true) else picture
        val name = "${System.currentTimeMillis()}.png"
        File(overlayDir(context), name).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        name
    }.getOrNull()

    fun overlay(context: Context, name: String): Bitmap? = BitmapFactory.decodeFile(File(overlayDir(context), File(name).name).path)

    private fun drawingDir(context: Context) = File(context.filesDir, "drawings").apply { mkdirs() }

    /** Ids of saved drawings, newest first. */
    fun drawings(context: Context): List<String> =
        drawingDir(context).listFiles { f -> f.extension == "json" }.orEmpty()
            .sortedByDescending { it.lastModified() }.map { it.nameWithoutExtension }

    /** Saves over [id] when given, so that one drawing stays one entry. */
    fun saveDrawing(context: Context, id: String?, base: Bitmap, marks: List<Mark>): String? = runCatching {
        val dir = drawingDir(context)
        val name = id ?: UUID.randomUUID().toString().take(10)
        File(dir, "$name.png").outputStream().use { base.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File(dir, "$name.json").writeText(MarkDoc(marks).toJson())
        drawings(context).drop(MAX_DRAWINGS).forEach { removeDrawing(context, it) }
        name
    }.getOrNull()

    fun drawing(context: Context, id: String): Pair<Bitmap, List<Mark>>? = runCatching {
        val dir = drawingDir(context)
        val doc = MarkDoc.fromJson(File(dir, "$id.json").readText()) ?: return null
        val base = BitmapFactory.decodeFile(File(dir, "$id.png").path) ?: return null
        base to doc.marks
    }.getOrNull()

    fun preview(context: Context, id: String): Bitmap? =
        BitmapFactory.decodeFile(File(drawingDir(context), "$id.png").path, BitmapFactory.Options().apply { inSampleSize = 6 })

    fun removeDrawing(context: Context, id: String) {
        File(drawingDir(context), "$id.png").delete()
        File(drawingDir(context), "$id.json").delete()
    }
}
