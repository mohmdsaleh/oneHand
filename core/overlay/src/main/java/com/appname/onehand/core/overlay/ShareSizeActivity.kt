package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.appname.onehand.core.model.ShareSizes
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Before sharing pictures: pick how large they go out, seeing what each choice weighs. */
class ShareSizeActivity : Activity() {
    private enum class Kind(val extension: String, val mime: String) { JPEG("jpg", "image/jpeg"), WEBP("webp", "image/webp"), PNG("png", "image/png") }

    private var pictures: List<Bitmap> = emptyList()
    private var kind = Kind.JPEG
    private var quality = 80
    /** Grows with every change, so that a slower, older calculation is dropped. */
    @Volatile private var round = 0
    private lateinit var rows: LinearLayout
    private lateinit var qualities: RadioGroup

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val names = intent?.getStringArrayListExtra(EXTRA_NAMES).orEmpty()
        setTitle(R.string.share_size_title)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        column.addView(TextView(this).apply { setText(R.string.share_size_title); textSize = 19f })
        column.addView(
            choices(listOf("JPEG" to Kind.JPEG, "WebP" to Kind.WEBP, "PNG" to Kind.PNG), kind) {
                kind = it
                // PNG keeps every pixel, so there is no quality to choose.
                qualities.visibility = if (it == Kind.PNG) android.view.View.GONE else android.view.View.VISIBLE
                refresh()
            },
        )
        qualities = choices(
            listOf(getString(R.string.share_quality_high) to 90, getString(R.string.share_quality_good) to 80, getString(R.string.share_quality_small) to 60),
            quality,
        ) { quality = it; refresh() }
        column.addView(qualities)
        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rows.addView(TextView(this).apply { setText(R.string.share_size_working); setPadding(0, dp(12), 0, dp(12)) })
        column.addView(rows)
        setContentView(ScrollView(this).apply { addView(column, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) })
        OverlayBridge.hidePins?.invoke(true)

        val dir = SnipImages.dir(this)
        Thread {
            val loaded = names.mapNotNull { BitmapFactory.decodeFile(File(dir, File(it).name).path) }
            runOnUiThread {
                if (loaded.isEmpty()) {
                    Toast.makeText(applicationContext, R.string.snip_failed, Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    pictures = loaded
                    refresh()
                }
            }
        }.start()
    }

    override fun onDestroy() {
        round++
        OverlayBridge.hidePins?.invoke(false)
        super.onDestroy()
    }

    private fun <T> choices(options: List<Pair<String, T>>, chosen: T, onPick: (T) -> Unit) = RadioGroup(this).apply {
        orientation = RadioGroup.HORIZONTAL
        options.forEach { (label, value) ->
            val button = RadioButton(context).apply { id = android.view.View.generateViewId(); text = label; setPadding(0, 0, dp(14), 0) }
            addView(button)
            if (value == chosen) check(button.id)
            button.setOnClickListener { onPick(value) }
        }
    }

    private fun refresh() {
        if (pictures.isEmpty()) return
        val mine = ++round
        val kind = kind
        val quality = quality
        val longest = pictures.maxOf { maxOf(it.width, it.height) }
        rows.removeAllViews()
        // One row per size, in order; each learns its weight as soon as it has been worked out.
        val edges = ShareSizes.longEdges(longest)
        val labels = edges.mapIndexed { i, edge ->
            val first = pictures[0]
            val scale = edge.toFloat() / longest
            val text = StringBuilder()
            if (i == 0) text.append(getString(R.string.share_size_original)).append(" · ")
            text.append((first.width * scale).toInt()).append(" × ").append((first.height * scale).toInt())
            if (pictures.size > 1) text.append(" · ").append(getString(R.string.shelf_drag_n, pictures.size))
            val view = TextView(this).apply {
                this.text = "$text  …"
                textSize = 16f
                setPadding(dp(4), dp(13), dp(4), dp(13))
                val ripple = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
                setBackgroundResource(ripple.resourceId)
                setOnClickListener { send(edge, longest, kind, quality) }
            }
            rows.addView(view)
            view to text.toString()
        }
        Thread {
            edges.forEachIndexed { i, edge ->
                if (mine != round) return@Thread
                val bytes = runCatching { pictures.sumOf { encode(it, edge, longest, kind, quality).size.toLong() } }.getOrNull() ?: return@forEachIndexed
                runOnUiThread {
                    if (mine == round) labels[i].first.text = labels[i].second + "  ·  " + Formatter.formatShortFileSize(this, bytes)
                }
            }
        }.start()
    }

    private fun encode(source: Bitmap, edge: Int, longest: Int, kind: Kind, quality: Int): ByteArray {
        val scale = edge.toFloat() / longest
        var picture = if (scale >= 1f) source else Bitmap.createScaledBitmap(
            source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true,
        )
        // JPEG has no see-through parts; without this they would turn black.
        if (kind == Kind.JPEG && picture.hasAlpha()) {
            val flat = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(picture, 0f, 0f, null) }
            picture = flat
        }
        @Suppress("DEPRECATION")
        val format = when (kind) {
            Kind.JPEG -> Bitmap.CompressFormat.JPEG
            Kind.PNG -> Bitmap.CompressFormat.PNG
            Kind.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        }
        return ByteArrayOutputStream().also { picture.compress(format, quality, it) }.toByteArray()
    }

    private fun send(edge: Int, longest: Int, kind: Kind, quality: Int) {
        round++
        rows.isEnabled = false
        val app = applicationContext
        Thread {
            val uris = runCatching {
                pictures.map {
                    val name = "share-" + UUID.randomUUID().toString().take(8) + "." + kind.extension
                    File(SnipImages.dir(app), name).writeBytes(encode(it, edge, longest, kind, quality))
                    Uri.parse("content://$packageName.shelf/snip/$name")
                }
            }.getOrNull()
            runOnUiThread {
                if (uris.isNullOrEmpty()) {
                    Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show()
                } else {
                    val share = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).setType(kind.mime)
                    if (uris.size > 1) share.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    else share.putExtra(Intent.EXTRA_STREAM, uris[0])
                    val clip = ClipData("OneHand", arrayOf(kind.mime), ClipData.Item(uris[0]))
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                    share.clipData = clip
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val chooser = Intent.createChooser(share, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    runCatching { startActivity(chooser) }.onFailure { Toast.makeText(app, R.string.shelf_share_failed, Toast.LENGTH_SHORT).show() }
                }
                finish()
            }
        }.start()
    }

    companion object {
        const val EXTRA_NAMES = "names"
    }
}
