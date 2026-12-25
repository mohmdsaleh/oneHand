package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.appname.onehand.core.model.Found
import com.appname.onehand.core.model.FoundKind
import com.appname.onehand.core.model.OcrFind
import com.appname.onehand.core.model.ScreenText
import com.appname.onehand.core.model.ScreenWord
import kotlin.math.hypot

/**
 * The frozen screen with its text ready to be picked: touch a word, drag across words, or circle an area. Numbers,
 * links and mail addresses are marked and offered with what can be done with them.
 */
internal class CircleSearch(
    private val ui: Context,
    private val wm: WindowManager,
    private val colors: () -> SheetColors,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val screen: () -> Pair<Int, Int>,
    private val browser: MiniBrowser,
) {
    private var root: FrameLayout? = null
    private var picture: PickView? = null
    private var sheet: LinearLayout? = null
    private var words: List<ScreenWord> = emptyList()
    private var lines: List<List<ScreenWord>> = emptyList()
    private var found: List<Pair<Found, List<ScreenWord>>> = emptyList()
    private var chosen: List<ScreenWord> = emptyList()
    private var reading = false
    private var showing: Bitmap? = null
    private val d get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    val isOpen: Boolean get() = root != null

    fun show(shot: Bitmap, exact: List<ScreenWord>) {
        close()
        chosen = emptyList()
        reading = true
        showing = shot
        val frame = object : FrameLayout(ui) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) close()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        val view = PickView(shot)
        frame.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val panel = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetShape(colors().back, dp(20).toFloat())
            setPadding(dp(10), dp(8), dp(10), dp(10))
            isClickable = true
        }
        frame.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(dp(8), dp(36), dp(8), dp(24)) })
        val p = params(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT }
        if (!runCatching { wm.addView(frame, p) }.isSuccess) {
            Toast.makeText(ui, R.string.snip_failed, Toast.LENGTH_SHORT).show()
            return
        }
        root = frame
        picture = view
        sheet = panel
        setWords(exact)
    }

    /** Adds what was read from the picture itself, which arrives a moment later. */
    fun addSeen(shot: Bitmap, seen: List<ScreenWord>) {
        // Read from an earlier picture: the screen has been frozen again since.
        if (!isOpen || shot !== showing) return
        reading = false
        setWords(ScreenText.merge(words, seen))
    }

    private fun setWords(list: List<ScreenWord>) {
        words = list
        lines = ScreenText.lines(list)
        val text = lines.joinToString("\n") { line -> line.joinToString(" ") { it.text } }
        found = OcrFind.find(text).filter { it.kind != FoundKind.NUMBER }.take(12).map { it to ScreenText.holding(list, it.value) }
        picture?.invalidate()
        fill()
    }

    private fun choose(list: List<ScreenWord>) {
        chosen = list
        picture?.invalidate()
        fill()
    }

    private fun chip(text: String, strong: Boolean, onClick: () -> Unit): TextView {
        val c = colors()
        return sheetLabel(ui, text, 14f, if (strong) c.onAccent else c.text).apply {
            background = sheetShape(if (strong) c.accent else c.raised, dp(18).toFloat())
            setPadding(dp(14), dp(8), dp(14), dp(8))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
            maxWidth = dp(240)
            setOnClickListener { onClick() }
        }
    }

    private fun row(views: List<View>): View {
        val line = LinearLayout(ui)
        views.forEach { line.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(6) }) }
        return HorizontalScrollView(ui).apply { isHorizontalScrollBarEnabled = false; addView(line); setPadding(0, dp(4), 0, 0) }
    }

    /** What the sheet offers follows what is chosen. */
    private fun fill() {
        val panel = sheet ?: return
        val c = colors()
        panel.removeAllViews()
        val text = ScreenText.join(chosen)
        val title = when {
            text.isNotEmpty() -> text
            words.isEmpty() && reading -> ui.getString(R.string.circle_reading)
            words.isEmpty() -> ui.getString(R.string.circle_none)
            reading -> ui.getString(R.string.circle_hint) + "  ·  " + ui.getString(R.string.circle_reading)
            else -> ui.getString(R.string.circle_hint)
        }
        panel.addView(
            sheetLabel(ui, title, if (text.isEmpty()) 13f else 16f, c.text).apply {
                gravity = Gravity.START
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(6), dp(4), dp(6), dp(4))
            },
        )
        val smart = ArrayList<View>()
        if (text.isEmpty()) {
            found.forEach { (item, at) -> smart.add(chip(icon(item.kind) + " " + item.value, false) { if (at.isNotEmpty()) choose(at) else choose(listOf(ScreenWord(item.value, 0f, 0f, 0f, 0f))) }) }
        } else {
            OcrFind.find(text).filter { it.kind != FoundKind.NUMBER }.take(4).forEach { item -> smart.addAll(acts(item)) }
        }
        if (smart.isNotEmpty()) panel.addView(row(smart))
        val main = ArrayList<View>()
        if (text.isNotEmpty()) {
            main.add(chip("🔍 " + ui.getString(R.string.circle_search), true) { close(); browser.open(text) })
            main.add(chip(ui.getString(R.string.shelf_copy), false) { copy(text) })
            main.add(chip(ui.getString(R.string.snip_share), false) {
                start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            })
            main.add(chip(ui.getString(R.string.circle_translate), false) {
                val to = if (ScreenText.isRtl(text)) "en" else "ar"
                close()
                browser.open("https://translate.google.com/?sl=auto&tl=$to&op=translate&text=" + Uri.encode(text.take(1500)))
            })
            main.add(chip(ui.getString(R.string.circle_clear), false) { choose(emptyList()) })
        }
        if (words.isNotEmpty()) main.add(chip(ui.getString(R.string.circle_all), false) { choose(words) })
        main.add(chip("🕘 " + ui.getString(R.string.browser_history), false) { close(); browser.showHistory() })
        main.add(chip("✕", false) { close() })
        panel.addView(row(main))
        // Out of the way of what is chosen.
        val low = chosen.isNotEmpty() && chosen.maxOf { it.b } > screen().second * 0.6f
        (panel.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.gravity = if (low) Gravity.TOP else Gravity.BOTTOM
            panel.layoutParams = it
        }
    }

    private fun icon(kind: FoundKind) = when (kind) {
        FoundKind.LINK -> "🔗"
        FoundKind.EMAIL -> "✉"
        FoundKind.PHONE -> "📞"
        else -> "#"
    }

    private fun acts(item: Found): List<View> = when (item.kind) {
        FoundKind.LINK -> listOf(chip("🔗 " + ui.getString(R.string.circle_open) + " " + item.value, true) { close(); browser.open(item.value) })
        FoundKind.PHONE -> listOf(
            chip("📞 " + ui.getString(R.string.circle_call) + " " + item.value, true) { start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(item.value)))) },
            chip("WhatsApp", false) { close(); start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + item.value.filter { it.isDigit() }.removePrefix("00")))) },
            chip("SMS", false) { start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(item.value)))) },
        )
        FoundKind.EMAIL -> listOf(chip("✉ " + ui.getString(R.string.circle_mail) + " " + item.value, true) { start(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + item.value))) })
        else -> listOf(chip("# " + ui.getString(R.string.circle_copy_value, item.value), false) { copy(item.value) })
    }

    private fun copy(text: String) {
        ui.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("text", text))
        Toast.makeText(ui, R.string.circle_copied, Toast.LENGTH_SHORT).show()
    }

    private fun start(intent: Intent) {
        // The screen search would cover the app that opens.
        close()
        runCatching { ui.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(ui, R.string.browser_no_app, Toast.LENGTH_SHORT).show() }
    }

    fun close() {
        val view = root ?: return
        root = null
        picture = null
        sheet = null
        words = emptyList()
        lines = emptyList()
        found = emptyList()
        showing = null
        runCatching { wm.removeViewImmediate(view) }
    }

    /** The screen as it was, with the words that can be picked. */
    private inner class PickView(private val shot: Bitmap) : View(ui) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val at = IntArray(2)
        private var anchor: ScreenWord? = null
        private val loop = ArrayList<Pair<Float, Float>>()

        override fun onDraw(canvas: Canvas) {
            getLocationOnScreen(at)
            val (w, h) = screen()
            canvas.save()
            canvas.translate(-at[0].toFloat(), -at[1].toFloat())
            canvas.drawBitmap(shot, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), paint)
            paint.style = Paint.Style.FILL
            canvas.drawColor(0x40000000)
            val accent = colors().accent and 0x00FFFFFF
            val pad = 2 * d
            val picked = chosen.toHashSet()
            val special = found.flatMap { it.second }.toHashSet()
            words.forEach { word ->
                val box = RectF(word.l - pad, word.t - pad, word.r + pad, word.b + pad)
                paint.color = when {
                    word in picked -> accent or 0x88000000.toInt()
                    word in special -> 0x55FFB300
                    else -> 0x26FFFFFF
                }
                canvas.drawRoundRect(box, 4 * d, 4 * d, paint)
            }
            if (loop.size > 1) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5 * d
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = accent or 0xFF000000.toInt()
                for (i in 1 until loop.size) canvas.drawLine(loop[i - 1].first, loop[i - 1].second, loop[i].first, loop[i].second, paint)
            }
            canvas.restore()
        }

        private fun wordAt(x: Float, y: Float): ScreenWord? = words.filter { it.contains(x, y, 8 * d) }.minByOrNull { hypot(it.cx - x, it.cy - y) }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            val x = e.rawX
            val y = e.rawY
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    loop.clear()
                    anchor = wordAt(x, y)
                    // On a word the finger picks text; anywhere else it draws a circle.
                    val first = anchor
                    if (first != null) choose(listOf(first)) else loop.add(x to y)
                }
                MotionEvent.ACTION_MOVE -> {
                    val first = anchor
                    if (first != null) {
                        val to = wordAt(x, y)
                        if (to != null) {
                            val range = ScreenText.range(words, first, to)
                            if (range != chosen) choose(range)
                        }
                    } else {
                        loop.add(x to y)
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (anchor == null && loop.size > 2) {
                        val l = loop.minOf { it.first }
                        val r = loop.maxOf { it.first }
                        val t = loop.minOf { it.second }
                        val b = loop.maxOf { it.second }
                        if (r - l > 12 * d || b - t > 12 * d) choose(ScreenText.inside(words, l, t, r, b))
                    } else if (anchor == null) choose(emptyList())
                    anchor = null
                    loop.clear()
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    anchor = null
                    loop.clear()
                    invalidate()
                }
            }
            return true
        }
    }
}
