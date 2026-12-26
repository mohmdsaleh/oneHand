package com.appname.onehand.core.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.util.Base64
import android.view.ActionMode
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.appname.onehand.core.model.Browse
import com.appname.onehand.core.model.WindowRect
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.abs

/** Opens the app on the screen it was asked for from (DeX). */
internal fun onScreen(displayId: Int): android.os.Bundle? =
    android.app.ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle()

/** The same for a context that belongs to a screen; null (the system's choice) for one that does not. */
internal fun sameScreen(context: Context): android.os.Bundle? =
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) null
    else runCatching { context.display?.displayId }.getOrNull()?.let(::onScreen)

/** Colors of the plain-view windows of the screen search. */
internal class SheetColors(val back: Int, val raised: Int, val text: Int, val accent: Int, val onAccent: Int)

internal fun sheetLabel(context: Context, text: String, size: Float, color: Int): TextView = TextView(context).apply {
    this.text = text
    textSize = size
    setTextColor(color)
    gravity = Gravity.CENTER
}

internal fun sheetShape(color: Int, radius: Float): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = radius }

/** The last thirty searches, newest first. */
internal class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("screen_search", Context.MODE_PRIVATE)

    fun all(): List<String> = prefs.getString("history", "").orEmpty().split('\n').filter { it.isNotBlank() }
    fun add(entry: String) = save(Browse.remember(all(), entry))
    fun remove(entry: String) = save(all().filter { it != entry })
    fun clear() = save(emptyList())

    private fun save(list: List<String>) {
        prefs.edit().putString("history", list.joinToString("\n")).apply()
    }
}

/**
 * A very small browser in a floating window: search, back, history, open in the phone's browser, and one button to
 * fill the screen. It is dragged by its top bar and sized from the bottom corner.
 */
internal class MiniBrowser(
    private val ui: Context,
    private val wm: WindowManager,
    private val colors: () -> SheetColors,
    private val screen: () -> Pair<Int, Int>,
    private val params: (Int, Int, Int) -> WindowManager.LayoutParams,
    private val positions: WindowPositions,
    private val displayKey: () -> String,
    private val displayId: Int,
) {
    private var root: FrameLayout? = null
    private var web: WebView? = null
    private var address: EditText? = null
    private var historyView: View? = null
    private var lp: WindowManager.LayoutParams? = null
    private var full = false
    private var rect = WindowRect(0, 0, 0, 0)
    private var imeTop: Int? = null
    private val history = SearchHistory(ui)
    private val look = ui.getSharedPreferences("screen_search", Context.MODE_PRIVATE)
    private var pageSize = look.getInt("page", Browse.PAGE_DEFAULT)
    private var textSize = look.getInt("text", Browse.TEXT_DEFAULT)
    private var sizes: View? = null
    /** A picture is on its way to Google; the page that sends it is then left out of "back". */
    private var uploading = false
    private val d get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    val isOpen: Boolean get() = root != null
    private var bubble: View? = null
    private var bubbleLp: WindowManager.LayoutParams? = null

    /** The quick-search button: opens Google ready for typing, and after that folds and unfolds the window. */
    fun toggle() {
        when {
            bubble != null -> restore()
            isOpen -> minimize()
            ensure() -> {
                web?.loadUrl(HOME)
                val field = address ?: return
                field.postDelayed({
                    if (address === field && field.requestFocus()) ui.getSystemService(InputMethodManager::class.java)?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
                }, 300)
            }
        }
    }

    /** Folds the window into a floating dot; the page stays as it is. */
    @SuppressLint("ClickableViewAccessibility")
    private fun minimize() {
        val frame = root ?: return
        if (bubble != null) return
        hideKeyboard()
        val c = colors()
        val dot = sheetLabel(ui, "🔍", 22f, c.onAccent).apply {
            background = sheetShape(c.accent, dp(27).toFloat())
            contentDescription = ui.getString(R.string.browser_restore)
            elevation = dp(6).toFloat()
        }
        val size = dp(54)
        val (sw, sh) = screen()
        val at = positions.getPoint(displayKey(), BUBBLE) ?: (sw - size - dp(8) to sh / 3)
        val p = params(
            size, size,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = at.first.coerceIn(0, maxOf(0, sw - size))
            y = at.second.coerceIn(0, maxOf(0, sh - size))
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val slop = dp(8)
        val closeIt = Runnable { close() }
        dot.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = p.x; startY = p.y; moved = false
                    // Holding it still closes the browser.
                    v.postDelayed(closeIt, 700)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) {
                        moved = true
                        v.removeCallbacks(closeIt)
                    }
                    if (moved) {
                        val (w, h) = screen()
                        p.x = (startX + e.rawX - downX).toInt().coerceIn(0, maxOf(0, w - size))
                        p.y = (startY + e.rawY - downY).toInt().coerceIn(0, maxOf(0, h - size))
                        runCatching { wm.updateViewLayout(v, p) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(closeIt)
                    if (moved) positions.putPoint(displayKey(), BUBBLE, p.x, p.y) else restore()
                }
                MotionEvent.ACTION_CANCEL -> v.removeCallbacks(closeIt)
            }
            true
        }
        if (!runCatching { wm.addView(dot, p) }.isSuccess) return
        bubble = dot
        bubbleLp = p
        frame.visibility = View.GONE
        focusable(false)
        web?.onPause()
    }

    private fun restore() {
        removeBubble()
        web?.onResume()
        root?.visibility = View.VISIBLE
        focusable(true)
        place()
    }

    private fun removeBubble() {
        val dot = bubble ?: return
        bubble = null
        bubbleLp = null
        runCatching { wm.removeViewImmediate(dot) }
    }

    private fun focusable(on: Boolean) {
        val p = lp ?: return
        val view = root ?: return
        p.flags = if (on) p.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv() else p.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        runCatching { wm.updateViewLayout(view, p) }
    }

    /** Searches for [input], or goes to it when it is an address. */
    fun open(input: String) {
        if (input.isBlank() || !ensure()) return
        history.add(input)
        load(input)
    }

    fun showHistory() {
        if (ensure()) openHistory()
    }

    /** Searches Google for what looks like [picture]. */
    fun openImage(picture: Bitmap) {
        if (!ensure()) return
        closeHistory()
        hideKeyboard()
        address?.setText("")
        address?.hint = ui.getString(R.string.browser_picture)
        val k = minOf(1f, 1000f / maxOf(picture.width, picture.height))
        val small = if (k < 1f) Bitmap.createScaledBitmap(picture, (picture.width * k).toInt().coerceAtLeast(1), (picture.height * k).toInt().coerceAtLeast(1), true) else picture
        val bytes = ByteArrayOutputStream().also { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val to = "https://lens.google.com/v3/upload?ep=ccm&s=4&st=" + System.currentTimeMillis() + "&hl=" + Locale.getDefault().language
        // Google has no address that takes a picture, so a form sends it the way its own upload button does.
        val page = """<!doctype html><meta name="viewport" content="width=device-width"><body style="font-family:sans-serif;text-align:center;padding:32px">…
<form id="f" method="POST" enctype="multipart/form-data" action="$to"><input type="file" name="encoded_image" id="i" style="display:none"></form>
<script>
var raw = atob("$data"), bytes = new Uint8Array(raw.length);
for (var n = 0; n < raw.length; n++) bytes[n] = raw.charCodeAt(n);
var box = new DataTransfer();
box.items.add(new File([bytes], "picture.jpg", {type: "image/jpeg"}));
document.getElementById("i").files = box.files;
document.getElementById("f").submit();
</script>"""
        uploading = true
        web?.loadDataWithBaseURL("https://lens.google.com/", page, "text/html", "utf-8", null)
    }

    private fun load(input: String) {
        uploading = false
        address?.hint = ui.getString(R.string.browser_hint)
        closeHistory()
        hideKeyboard()
        address?.setText(input.replace('\n', ' '))
        web?.loadUrl(Browse.url(input))
    }

    private fun button(glyph: String, label: Int, onClick: () -> Unit): TextView = sheetLabel(ui, glyph, 19f, colors().text).apply {
        contentDescription = ui.getString(label)
        minWidth = dp(36)
        minHeight = dp(42)
        setOnClickListener { onClick() }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun ensure(): Boolean {
        if (root != null) {
            if (bubble != null) restore()
            return true
        }
        val c = colors()
        // The system's web view can be missing while it updates.
        val view = runCatching { WebView(ui) }.getOrNull()
        if (view == null) {
            Toast.makeText(ui, R.string.browser_missing, Toast.LENGTH_LONG).show()
            return false
        }
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.settings.useWideViewPort = true
        view.settings.builtInZoomControls = true
        view.settings.displayZoomControls = false
        view.settings.textZoom = textSize
        view.webViewClient = object : WebViewClient() {
            // Google's own page moves between results without loading anew; those searches are kept too.
            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                Browse.query(url.orEmpty())?.let { history.add(it) }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                view?.let(::resize)
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null || url.startsWith("http://") || url.startsWith("https://")) return false
                // Calls, mail and maps belong to their own apps.
                if (url.startsWith("tel:") || url.startsWith("mailto:") || url.startsWith("geo:") || url.startsWith("market:")) start(url)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url == null) return
                view?.let(::resize)
                if (uploading) {
                    // Still the page that sends the picture.
                    if (url.startsWith("data:") || url == "https://lens.google.com/" || url == "about:blank") return
                    uploading = false
                    view?.clearHistory()
                    return
                }
                val query = Browse.query(url)
                // A search typed into the page itself counts too.
                if (query != null) history.add(query)
                if (address?.hasFocus() != true) address?.setText(query ?: url)
            }
        }

        val bar = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(c.raised) }
        val handle = sheetLabel(ui, "⠿  " + ui.getString(R.string.browser_title), 14f, c.text).apply { gravity = Gravity.CENTER_VERTICAL; maxLines = 1; setPadding(dp(8), 0, 0, 0) }
        bar.addView(handle, LinearLayout.LayoutParams(0, dp(42), 1f))
        bar.addView(button("Aa", R.string.browser_sizes) { toggleSizes() })
        bar.addView(button("🕘", R.string.browser_history) { if (historyView == null) openHistory() else closeHistory() })
        bar.addView(button("↗", R.string.browser_external) { openOutside() })
        bar.addView(button("—", R.string.browser_minimize) { minimize() })
        bar.addView(button("⛶", R.string.browser_full) { toggleFull() })
        bar.addView(button("✕", R.string.snip_close) { close() })
        var downX = 0f
        var downY = 0f
        var startRect = rect
        handle.setOnTouchListener { _, e ->
            val p = lp ?: return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startRect = rect }
                MotionEvent.ACTION_MOVE -> if (!full) {
                    val (w, h) = screen()
                    rect = WindowRect((startRect.x + e.rawX - downX).toInt(), (startRect.y + e.rawY - downY).toInt(), p.width, rect.h).clamp(w, h, dp(MIN_W), dp(MIN_H))
                    place()
                }
                MotionEvent.ACTION_UP -> save()
            }
            true
        }

        val field = EditText(ui).apply {
            setSingleLine()
            textSize = 15f
            setTextColor(c.text)
            setHintTextColor((c.text and 0x00FFFFFF) or 0x80000000.toInt())
            hint = ui.getString(R.string.browser_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            background = sheetShape(c.raised, dp(20).toFloat())
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setSelectAllOnFocus(true)
            // The floating selection menu can't be shown from this kind of window.
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
                override fun onDestroyActionMode(mode: ActionMode?) {}
            }
            setOnEditorActionListener { v, _, _ ->
                open(v.text.toString())
                true
            }
        }
        val row = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), dp(4), dp(8), dp(4)) }
        row.addView(button("←", R.string.browser_back) { back() })
        row.addView(field, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val column = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
        column.addView(bar)
        column.addView(row)
        val pages = FrameLayout(ui).apply { id = View.generateViewId(); tag = PAGES }
        pages.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        column.addView(pages, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        val frame = object : FrameLayout(ui) {
            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_SCROLL && event.metaState and KeyEvent.META_CTRL_ON != 0) {
                    zoomPage(event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0)
                    return true
                }
                return super.dispatchGenericMotionEvent(event)
            }

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN && key(event)) return true
                if (event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                    if (event.action == KeyEvent.ACTION_UP) back(closeAtStart = true)
                    return true
                }
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) back(closeAtStart = true)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        frame.background = sheetShape(c.back, dp(16).toFloat())
        frame.clipToOutline = true
        frame.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val corner = sheetLabel(ui, "◢", 18f, c.accent)
        frame.addView(corner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.BOTTOM or Gravity.RIGHT))
        corner.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startRect = rect }
                MotionEvent.ACTION_MOVE -> if (!full) {
                    val (w, h) = screen()
                    rect = WindowRect(startRect.x, startRect.y, (startRect.w + e.rawX - downX).toInt(), (startRect.h + e.rawY - downY).toInt()).clamp(w, h, dp(MIN_W), dp(MIN_H))
                    place()
                }
                MotionEvent.ACTION_UP -> { save(); web?.let(::resize) }
            }
            true
        }

        val (sw, sh) = screen()
        val width = minOf(sw - dp(16), dp(420))
        rect = (positions.get(displayKey(), ID)?.takeIf { it.w > 0 } ?: WindowRect((sw - width) / 2, (sh * 0.3f).toInt(), width, (sh * 0.6f).toInt()))
            .clamp(sw, sh, dp(MIN_W), dp(MIN_H))
        full = false
        // It takes focus so the keyboard can be typed with; touches outside still reach the app.
        val p = params(
            rect.w, rect.h,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = rect.x; y = rect.y }
        if (!runCatching { wm.addView(frame, p) }.isSuccess) {
            view.destroy()
            return false
        }
        root = frame
        web = view
        address = field
        lp = p
        place()
        return true
    }

    /** Puts the window where it belongs: filling the screen or where it was left, and always above the keyboard. */
    private fun place() {
        val view = root ?: return
        val p = lp ?: return
        val (sw, sh) = screen()
        if (full) {
            p.x = 0; p.y = 0; p.width = sw; p.height = sh
        } else {
            p.x = rect.x; p.y = rect.y; p.width = rect.w; p.height = rect.h
        }
        val top = imeTop
        if (top != null && p.y + p.height > top) {
            val wanted = p.height
            p.height = maxOf(dp(160), top - p.y)
            if (p.y + p.height > top) {
                p.y = maxOf(0, top - minOf(wanted, top))
                p.height = top - p.y
            }
        }
        val status = ui.resources.getIdentifier("status_bar_height", "dimen", "android")
        view.setPadding(0, if (full && status > 0) ui.resources.getDimensionPixelSize(status) else 0, 0, 0)
        runCatching { wm.updateViewLayout(view, p) }
    }

    private fun toggleFull() {
        full = !full
        place()
        // The page follows the new width.
        web?.let { it.postDelayed({ if (web === it) resize(it) }, 250) }
    }

    fun setImeTop(top: Int?) {
        if (top == imeTop) return
        imeTop = top
        place()
    }

    fun reclamp() {
        val (sw, sh) = screen()
        val dot = bubble
        val p = bubbleLp
        if (dot != null && p != null) {
            p.x = p.x.coerceIn(0, maxOf(0, sw - p.width))
            p.y = p.y.coerceIn(0, maxOf(0, sh - p.height))
            runCatching { wm.updateViewLayout(dot, p) }
        }
        if (isOpen) {
            rect = rect.clamp(sw, sh, dp(MIN_W), dp(MIN_H))
            place()
        }
    }

    private fun save() {
        if (!full) positions.put(displayKey(), ID, rect)
    }

    private fun back(closeAtStart: Boolean = false) {
        when {
            historyView != null -> closeHistory()
            web?.canGoBack() == true -> web?.goBack()
            closeAtStart -> close()
        }
    }

    private fun openOutside() {
        val url = web?.url ?: return
        // Our window would cover the other browser.
        if (start(url)) close()
    }

    private fun start(url: String): Boolean = runCatching {
        ui.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), onScreen(displayId))
    }.onFailure { Toast.makeText(ui, R.string.browser_no_app, Toast.LENGTH_SHORT).show() }.isSuccess

    private fun hideKeyboard() {
        val field = address ?: return
        field.clearFocus()
        ui.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0)
    }

    private fun zoomPage(up: Boolean) {
        pageSize = Browse.step(pageSize, up)
        look.edit().putInt("page", pageSize).apply()
        web?.let(::resize)
    }

    /** The shortcuts of a desktop browser. */
    private fun key(event: KeyEvent): Boolean {
        val code = event.keyCode
        when {
            event.isAltPressed && code == KeyEvent.KEYCODE_DPAD_LEFT -> back()
            code == KeyEvent.KEYCODE_F11 -> toggleFull()
            !event.isCtrlPressed -> return false
            code == KeyEvent.KEYCODE_L -> address?.let { it.requestFocus(); it.selectAll() }
            code == KeyEvent.KEYCODE_W -> close()
            code == KeyEvent.KEYCODE_R -> web?.reload()
            code == KeyEvent.KEYCODE_H -> if (historyView == null) openHistory() else closeHistory()
            code == KeyEvent.KEYCODE_PLUS || code == KeyEvent.KEYCODE_EQUALS -> zoomPage(true)
            code == KeyEvent.KEYCODE_MINUS -> zoomPage(false)
            else -> return false
        }
        return true
    }

    /** Lays the page out wider or narrower, which shrinks or grows everything on it. */
    private fun resize(view: WebView) {
        val css = (view.width / d).toInt()
        if (css <= 0) return
        val width = Browse.layoutWidth(css, pageSize)
        val scale = pageSize / 100.0
        view.evaluateJavascript(
            "(function(){var m=document.querySelector('meta[name=viewport]');" +
                "if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m)}" +
                "m.setAttribute('content','width=$width, initial-scale=$scale')})()",
            null,
        )
    }

    private fun toggleSizes() {
        val showing = sizes
        if (showing != null) {
            sizes = null
            (showing.parent as? ViewGroup)?.removeView(showing)
            return
        }
        closeHistory()
        val pages = root?.findViewWithTag<FrameLayout>(PAGES) ?: return
        val c = colors()
        val panel = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            background = sheetShape(c.raised, dp(16).toFloat())
            setPadding(dp(8), dp(6), dp(8), dp(6))
            elevation = dp(6).toFloat()
            isClickable = true
        }
        fun line(name: Int, value: () -> Int, change: (Int) -> Unit) {
            val number = sheetLabel(ui, "${value()}%", 14f, c.text).apply { minWidth = dp(52) }
            fun set(to: Int) {
                change(to)
                number.text = "$to%"
                look.edit().putInt("page", pageSize).putInt("text", textSize).apply()
            }
            val row = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(sheetLabel(ui, ui.getString(name), 14f, c.text).apply { gravity = Gravity.START; setPadding(dp(8), 0, dp(8), 0) }, LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT))
            row.addView(button("−", R.string.browser_smaller) { set(Browse.step(value(), up = false)) })
            row.addView(number)
            row.addView(button("+", R.string.browser_bigger) { set(Browse.step(value(), up = true)) })
            panel.addView(row)
        }
        line(R.string.browser_page_size, { pageSize }) { pageSize = it; web?.let(::resize) }
        line(R.string.browser_text_size, { textSize }) { textSize = it; web?.settings?.textZoom = it }
        pages.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        sizes = panel
    }

    private fun openHistory() {
        closeHistory()
        if (sizes != null) toggleSizes()
        hideKeyboard()
        val c = colors()
        val pages = root?.findViewWithTag<FrameLayout>(PAGES) ?: return
        val list = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
        val entries = history.all()
        if (entries.isEmpty()) list.addView(sheetLabel(ui, ui.getString(R.string.browser_history_empty), 15f, c.text).apply { setPadding(dp(16), dp(32), dp(16), dp(32)) })
        entries.forEach { entry ->
            val row = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(
                sheetLabel(ui, entry, 15f, c.text).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    maxLines = 2
                    setPadding(dp(16), dp(10), dp(8), dp(10))
                    setOnClickListener { open(entry) }
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            row.addView(button("✕", R.string.browser_remove) { history.remove(entry); openHistory() })
            list.addView(row)
        }
        if (entries.isNotEmpty()) list.addView(
            sheetLabel(ui, ui.getString(R.string.browser_clear), 15f, c.accent).apply {
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setOnClickListener { history.clear(); openHistory() }
            },
        )
        val scroll = ScrollView(ui).apply { setBackgroundColor(c.back); addView(list); isClickable = true }
        pages.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        historyView = scroll
    }

    private fun closeHistory() {
        val view = historyView ?: return
        historyView = null
        (view.parent as? ViewGroup)?.removeView(view)
    }

    fun close() {
        removeBubble()
        val view = root ?: return
        hideKeyboard()
        root = null
        lp = null
        address = null
        historyView = null
        sizes = null
        uploading = false
        runCatching { wm.removeViewImmediate(view) }
        web?.let { runCatching { (it.parent as? ViewGroup)?.removeView(it); it.destroy() } }
        web = null
    }

    private companion object {
        const val ID = "mini_browser"
        const val PAGES = "pages"
        const val BUBBLE = "mini_browser_dot"
        const val HOME = "https://www.google.com/"
        const val MIN_W = 260
        const val MIN_H = 200
    }
}
