package com.appname.onehand.core.actions

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.appname.onehand.core.model.OcrText
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** What the text window shows. */
sealed interface OcrState {
    data object Idle : OcrState
    data object Working : OcrState
    data class Done(val text: String) : OcrState
    data class Failed(val reason: String) : OcrState
}

/** Passes the latest result to the floating window, and lets that window type into the app underneath. */
object OcrBridge {
    val state = MutableStateFlow<OcrState>(OcrState.Idle)

    /** Types text into the focused field of the app underneath; set by the overlay. */
    var inserter: ((String) -> Boolean)? = null

    /** The picture just read, kept so it can be read again in another language. */
    @Volatile var image: Bitmap? = null

    /** Language used for the current result. */
    val language = MutableStateFlow(com.appname.onehand.core.model.OcrLanguage.BOTH)

    /** Reads [image] again in the given language; set by the overlay. */
    var rerun: ((com.appname.onehand.core.model.OcrLanguage) -> Unit)? = null

    fun keepImage(b: Bitmap?) {
        val old = image
        image = b
        if (old != null && old !== b && !old.isRecycled) old.recycle()
    }
}

/** Reads Arabic and English text from a picture on the device, with Tesseract. The language files ship inside the app. */
class OcrEngine(private val context: Context) {

    suspend fun recognize(source: Bitmap, language: com.appname.onehand.core.model.OcrLanguage = com.appname.onehand.core.model.OcrLanguage.BOTH): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            val dir = prepareData()
            val prepared = prepare(source)
            val api = TessBaseAPI()
            try {
                check(api.init(dir.absolutePath, language.tess)) { "The text reader could not start" }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                api.setImage(prepared)
                OcrText.clean(api.getUTF8Text())
            } finally {
                api.recycle()
                if (prepared !== source) prepared.recycle()
            }
        }
    }

    /** A word and where it is, in the pixels of the picture that was given. */
    data class Word(val text: String, val box: android.graphics.Rect)

    /** The words of the picture, grouped into their lines. */
    suspend fun words(source: Bitmap): Result<List<List<Word>>> = withContext(Dispatchers.Default) {
        runCatching {
            val dir = prepareData()
            val prepared = prepare(source)
            // The picture may have been enlarged for reading; boxes go back to its real size.
            val back = source.width.toFloat() / prepared.width
            val api = TessBaseAPI()
            try {
                check(api.init(dir.absolutePath, com.appname.onehand.core.model.OcrLanguage.BOTH.tess)) { "The text reader could not start" }
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
                api.setImage(prepared)
                api.getUTF8Text()
                val lines = ArrayList<ArrayList<Word>>()
                val iterator = api.getResultIterator() ?: return@runCatching lines
                val word = TessBaseAPI.PageIteratorLevel.RIL_WORD
                var lineTop = -1
                iterator.begin()
                do {
                    val text = iterator.getUTF8Text(word)
                    if (!text.isNullOrBlank()) {
                        val box = iterator.getBoundingRect(word)
                        val line = iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)
                        if (lines.isEmpty() || line.top != lineTop) lines.add(ArrayList())
                        lineTop = line.top
                        val real = android.graphics.Rect(
                            (box.left * back).toInt(), (box.top * back).toInt(), (box.right * back).toInt(), (box.bottom * back).toInt(),
                        )
                        lines.last().add(Word(text.trim(), real))
                    }
                } while (iterator.next(word))
                iterator.delete()
                lines
            } finally {
                api.recycle()
                if (prepared !== source) prepared.recycle()
            }
        }
    }

    /** Copies the language files out of the app once; Tesseract needs them as real files in a "tessdata" folder. */
    private fun prepareData(): File {
        val root = File(context.filesDir, "ocr")
        val tess = File(root, "tessdata").apply { mkdirs() }
        // The files are compressed inside the app, so their size can't be asked for; copy them once.
        val marker = File(root, "data-v1")
        if (!marker.exists() || listOf("ara", "eng").any { !File(tess, "$it.traineddata").exists() }) {
            for (lang in listOf("ara", "eng")) {
                val target = File(tess, "$lang.traineddata")
                context.assets.open("tessdata/$lang.traineddata").use { input -> target.outputStream().use { input.copyTo(it) } }
            }
            marker.writeText("1")
        }
        return root
    }

    /** Makes the picture easier to read: small ones are enlarged, light-on-dark ones are turned around. */
    private fun prepare(src: Bitmap): Bitmap {
        val soft = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val scale = when {
            maxOf(soft.width, soft.height) < 1400 -> 2f
            maxOf(soft.width, soft.height) > 3600 -> 3600f / maxOf(soft.width, soft.height)
            else -> 1f
        }
        val w = (soft.width * scale).toInt().coerceAtLeast(1)
        val h = (soft.height * scale).toInt().coerceAtLeast(1)
        val dark = meanLuminance(soft) < 0.42f
        if (scale == 1f && !dark) return soft
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val gray = ColorMatrix().apply { setSaturation(0f) }
        if (dark) gray.postConcat(ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)))
        paint.colorFilter = ColorMatrixColorFilter(gray)
        Canvas(out).drawBitmap(soft, null, android.graphics.Rect(0, 0, w, h), paint)
        if (soft !== src) soft.recycle()
        return out
    }

    private fun meanLuminance(b: Bitmap): Float {
        var sum = 0f
        var n = 0
        val stepX = maxOf(1, b.width / 40)
        val stepY = maxOf(1, b.height / 40)
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                val p = b.getPixel(x, y)
                sum += (0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)) / 255f
                n++
                x += stepX
            }
            y += stepY
        }
        return if (n == 0) 1f else sum / n
    }
}
