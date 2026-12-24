package com.appname.onehand.core.overlay

import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.appname.onehand.core.actions.ClipboardHistory
import com.appname.onehand.core.model.SnippetVars
import java.text.DateFormat
import java.util.Date
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.SnippetMatch
import com.appname.onehand.core.model.SnippetMatcher
import com.appname.onehand.core.model.SnippetMode

/**
 * Watches text being typed in any app. When the text before the caret ends with a snippet trigger,
 * the trigger (and only the trigger) is replaced by the snippet's text, either at once or after the user
 * picks one of several options. The rest of the field is never touched.
 */
class SnippetEngine(
    private val ownPackage: String,
    private val settings: () -> AppSettings,
    private val focused: () -> AccessibilityNodeInfo?,
    private val showOptions: (title: String, options: List<String>, onPick: (String) -> Unit) -> Unit,
    private val closeOptions: () -> Unit,
    private val title: () -> String,
) {
    private var ignoreUntil = 0L
    private var shownFor: String? = null

    fun onTextChanged(event: AccessibilityEvent) {
        val s = settings()
        if (!s.snippetsEnabled || s.snippets.isEmpty()) return
        if (System.currentTimeMillis() < ignoreUntil) return
        if (event.packageName?.toString() == ownPackage) return
        if (event.isPassword) return
        val node = focused() ?: return
        if (node.isPassword || !node.isEditable || node.isShowingHintText) return dismiss()
        val text = node.text ?: return dismiss()
        val m = SnippetMatcher.find(text, caretOf(node, text.length), s.snippets) ?: return dismiss()
        val options = m.snippet.options()
        if (options.isEmpty()) return
        if (m.snippet.mode == SnippetMode.DIRECT) {
            replace(node, text, m, options.first())
        } else {
            val key = "${m.snippet.id}@${m.start}:${text.length}"
            if (key == shownFor) return
            shownFor = key
            showOptions(title(), options) { pick -> apply(m.snippet.trigger, pick) }
        }
    }

    private fun dismiss() {
        if (shownFor != null) {
            shownFor = null
            closeOptions()
        }
    }

    /** The user tapped an option: swap the trigger, which must still sit right before the caret, for it. */
    private fun apply(trigger: String, pick: String) {
        shownFor = null
        val node = focused() ?: return
        if (!node.isEditable) return
        val text = node.text ?: return
        val snippet = settings().snippets.firstOrNull { it.trigger.equals(trigger, ignoreCase = true) } ?: return
        val m = SnippetMatcher.find(text, caretOf(node, text.length), listOf(snippet)) ?: return
        replace(node, text, m, pick)
    }

    private fun replace(node: AccessibilityNodeInfo, text: CharSequence, m: SnippetMatch, replacement: String) {
        val now = Date()
        val filled = SnippetVars.expand(
            replacement,
            date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(now),
            time = DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
            clip = ClipboardHistory.items.value.firstOrNull().orEmpty(),
        )
        val (updated, caret) = SnippetMatcher.apply(text, m, filled)
        ignoreUntil = System.currentTimeMillis() + 500
        shownFor = null
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, updated) }
        if (!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return
        val sel = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caret)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caret)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
    }

    private fun caretOf(node: AccessibilityNodeInfo, length: Int): Int {
        val end = node.textSelectionEnd
        val start = node.textSelectionStart
        // Only a plain caret counts; with a selection the user is not typing a trigger.
        return if (end in 0..length && start == end) end else if (end < 0 || start < 0) length else -1
    }
}
