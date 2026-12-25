package com.appname.onehand.core.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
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
    private val d get() = ui.resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    val isOpen: Boolean get() = root != null

    /** Searches for [input], or goes to it when it is an address. */
    fun open(input: String) {
        if (input.isBlank() || !ensure()) return
        history.add(input)
        load(input)
    }

    fun showHistory() {
        if (ensure()) openHistory()
    }

    private fun load(input: String) {
        closeHistory()
        hideKeyboard()
        address?.setText(input.replace('\n', ' '))
        web?.loadUrl(Browse.url(input))
    }

    private fun button(glyph: String, label: Int, onClick: () -> Unit): TextView = sheetLabel(ui, glyph, 19f, colors().text).apply {
        contentDescription = ui.getString(label)
        minWidth = dp(42)
        minHeight = dp(42)
        setOnClickListener { onClick() }
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun ensure(): Boolean {
        if (root != null) return true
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
        view.webViewClient = object : WebViewClient() {
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null || url.startsWith("http://") || url.startsWith("https://")) return false
                // Calls, mail and maps belong to their own apps.
                if (url.startsWith("tel:") || url.startsWith("mailto:") || url.startsWith("geo:") || url.startsWith("market:")) start(url)
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url == null) return
                val query = Browse.query(url)
                // A search typed into the page itself counts too.
                if (query != null) history.add(query)
                if (address?.hasFocus() != true) address?.setText(query ?: url)
            }
        }

        val bar = LinearLayout(ui).apply { gravity = Gravity.CENTER_VERTICAL; setBackgroundColor(c.raised) }
        val handle = sheetLabel(ui, "⠿  " + ui.getString(R.string.browser_title), 14f, c.text).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, 0, 0) }
        bar.addView(handle, LinearLayout.LayoutParams(0, dp(42), 1f))
        bar.addView(button("🕘", R.string.browser_history) { if (historyView == null) openHistory() else closeHistory() })
        bar.addView(button("↗", R.string.browser_external) { openOutside() })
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
                    rect = WindowRect((startRect.x + e.rawX - downX).toInt(), (startRect.y + e.rawY - downY).toInt(), p.width, rect.h).clamp(w, h, dp(220), dp(240))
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
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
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
                    rect = WindowRect(startRect.x, startRect.y, (startRect.w + e.rawX - downX).toInt(), (startRect.h + e.rawY - downY).toInt()).clamp(w, h, dp(220), dp(240))
                    place()
                }
                MotionEvent.ACTION_UP -> save()
            }
            true
        }

        val (sw, sh) = screen()
        val width = minOf(sw - dp(16), dp(420))
        rect = (positions.get(displayKey(), ID)?.takeIf { it.w > 0 } ?: WindowRect((sw - width) / 2, (sh * 0.3f).toInt(), width, (sh * 0.6f).toInt()))
            .clamp(sw, sh, dp(220), dp(240))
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
    }

    fun setImeTop(top: Int?) {
        if (top == imeTop) return
        imeTop = top
        place()
    }

    fun reclamp() {
        val (sw, sh) = screen()
        if (isOpen) {
            rect = rect.clamp(sw, sh, dp(220), dp(240))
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
        ui.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(ui, R.string.browser_no_app, Toast.LENGTH_SHORT).show() }.isSuccess

    private fun hideKeyboard() {
        val field = address ?: return
        field.clearFocus()
        ui.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(field.windowToken, 0)
    }

    private fun openHistory() {
        closeHistory()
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

    fun setHidden(hidden: Boolean) {
        root?.visibility = if (hidden) View.GONE else View.VISIBLE
    }

    fun close() {
        val view = root ?: return
        hideKeyboard()
        root = null
        lp = null
        address = null
        historyView = null
        runCatching { wm.removeViewImmediate(view) }
        web?.let { runCatching { (it.parent as? ViewGroup)?.removeView(it); it.destroy() } }
        web = null
    }

    private companion object {
        const val ID = "mini_browser"
        const val PAGES = "pages"
    }
}
