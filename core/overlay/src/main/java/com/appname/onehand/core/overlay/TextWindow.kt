package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatTextdirectionRToL
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SubdirectoryArrowLeft
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.model.DocSet
import com.appname.onehand.core.model.EditHistory
import com.appname.onehand.core.model.EditState
import com.appname.onehand.core.model.LineStyle
import com.appname.onehand.core.model.MarkText
import com.appname.onehand.core.model.TextDoc
import com.appname.onehand.core.model.TextTools
import kotlinx.coroutines.delay

private enum class EditorPanel { NONE, FORMAT, CLEAN, FIND, MORE, VERSIONS, DICTATE }

/** How the text reads; kept while the tabs are switched. */
private class EditorLook {
    var size by mutableStateOf(15)
    var bold by mutableStateOf(false)
    var rtl by mutableStateOf<Boolean?>(null)
    var align by mutableStateOf(0)
    var panel by mutableStateOf(EditorPanel.NONE)
}

/** The text editor: documents in tabs, with formatting, undo, older versions, clean-up, voice and export. */
@Composable
internal fun TextEditor(insert: (String) -> Boolean, typing: (Boolean) -> Unit) {
    val context = LocalContext.current
    remember { DocStore.ensure(context) }
    val set by DocStore.docs.collectAsState()
    val look = remember { EditorLook() }
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.close() } }
    val histories = remember { HashMap<String, EditHistory>() }
    val doc = set.current ?: return
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val tabs = rememberScrollState()
        Row(Modifier.horizontalScroll(tabs), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            set.docs.forEach { d -> Tab(d, d.id == doc.id) { DocStore.select(context, d.id) } }
            IconAct(Icons.Rounded.Add, R.string.editor_new, size = 30) { DocStore.add(context) }
        }
        key(doc.id) { DocBody(doc, look, histories.getOrPut(doc.id) { EditHistory() }, speaker, insert, typing) }
    }
}

@Composable
private fun Tab(doc: TextDoc, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
        color = if (on) c.primaryContainer else c.surfaceContainerHighest,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            doc.label.ifBlank { stringResource(R.string.editor_untitled) },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = if (on) c.onPrimaryContainer else c.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.DocBody(
    doc: TextDoc, look: EditorLook, history: EditHistory, speaker: Speaker,
    insert: (String) -> Boolean, typing: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    var value by remember { mutableStateOf(TextFieldValue(doc.text, TextRange(doc.text.length))) }
    // Bumped whenever the history changes, so the undo and redo buttons follow.
    var steps by remember { mutableStateOf(0) }
    var find by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var armed by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    // The last text this tab wrote; anything else in the store was changed from outside.
    var synced by remember { mutableStateOf(doc.text) }

    fun save(text: String, keep: Boolean = false) {
        synced = text
        DocStore.edit(context, doc.id, text, keep)
    }

    fun stateOf(v: TextFieldValue) = EditState(v.text, v.selection.min, v.selection.max)
    fun show(s: EditState) { value = TextFieldValue(s.text, TextRange(s.start.coerceIn(0, s.text.length), s.end.coerceIn(0, s.text.length))) }
    fun change(next: TextFieldValue) {
        if (next.text != value.text) { history.record(stateOf(value), stateOf(next), System.currentTimeMillis()); steps++ }
        value = next
    }
    fun apply(s: EditState) = change(TextFieldValue(s.text, TextRange(s.start, s.end)))
    fun selected() = value.text.substring(value.selection.min, value.selection.max)
    fun whole() = selected().ifEmpty { value.text }

    /** A big change: the text as it is now is kept as a version first. */
    fun replaceWith(next: TextFieldValue) {
        save(value.text)
        change(next)
        save(next.text, keep = true)
    }

    /** Replaces the selection, or the whole text when nothing is selected. */
    fun rewrite(block: (String) -> String) {
        val from = value.selection.min
        val to = value.selection.max
        if (from == to) {
            val out = block(value.text)
            replaceWith(TextFieldValue(out, TextRange(out.length)))
        } else {
            val out = block(value.text.substring(from, to))
            replaceWith(TextFieldValue(value.text.replaceRange(from, to, out), TextRange(from, from + out.length)))
        }
    }

    fun type(words: String) {
        val from = value.selection.min
        change(TextFieldValue(value.text.replaceRange(from, value.selection.max, words), TextRange(from + words.length)))
    }

    fun put(words: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("OneHand", words))
        Toast.makeText(context, R.string.shelf_copied, Toast.LENGTH_SHORT).show()
    }

    fun panel(p: EditorPanel) { look.panel = if (look.panel == p) EditorPanel.NONE else p; armed = false }

    LaunchedEffect(value.text) {
        delay(600)
        save(value.text)
    }
    LaunchedEffect(doc.text) {
        if (doc.text != synced && doc.text != value.text) {
            synced = doc.text
            change(TextFieldValue(doc.text, TextRange(doc.text.length)))
        }
    }
    // Switching tabs or closing right after typing must not lose the last words.
    val latest by rememberUpdatedState(value.text)
    DisposableEffect(Unit) { onDispose { save(latest) } }

    Row(Modifier.horizontalScroll(rememberScrollState())) {
        IconAct(Icons.Rounded.Undo, R.string.snip_undo, enabled = steps >= 0 && history.canUndo, size = 34) { history.undo(stateOf(value))?.let { show(it); steps++ } }
        IconAct(Icons.Rounded.Redo, R.string.editor_redo, enabled = steps >= 0 && history.canRedo, size = 34) { history.redo(stateOf(value))?.let { show(it); steps++ } }
        IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 34) { put(whole()) }
        IconAct(Icons.Rounded.ContentCut, R.string.text_cut, enabled = !value.selection.collapsed, size = 34) { put(selected()); type("") }
        IconAct(Icons.Rounded.ContentPaste, R.string.shelf_paste, size = 34) {
            val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
            val words = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            if (words != null) type(words)
        }
        IconAct(Icons.Rounded.SelectAll, R.string.ocr_select_all, size = 34) { value = value.copy(selection = TextRange(0, value.text.length)) }
        IconAct(Icons.Rounded.SubdirectoryArrowLeft, R.string.text_insert, size = 34) {
            if (!insert(whole())) Toast.makeText(context, R.string.ocr_no_field, Toast.LENGTH_SHORT).show()
        }
        IconAct(Icons.Rounded.Share, R.string.snip_share, size = 34) { shareWords(context, whole()) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        IconAct(Icons.Rounded.FormatListBulleted, R.string.editor_format, selected = look.panel == EditorPanel.FORMAT, size = 34) { panel(EditorPanel.FORMAT) }
        IconAct(Icons.Rounded.CleaningServices, R.string.editor_clean, selected = look.panel == EditorPanel.CLEAN, size = 34) { panel(EditorPanel.CLEAN) }
        IconAct(Icons.Rounded.FindReplace, R.string.text_find, selected = look.panel == EditorPanel.FIND, size = 34) { panel(EditorPanel.FIND) }
        IconAct(Icons.Rounded.Mic, R.string.editor_dictate, selected = look.panel == EditorPanel.DICTATE, size = 34) { panel(EditorPanel.DICTATE) }
        IconAct(if (speaking) Icons.Rounded.Stop else Icons.Rounded.VolumeUp, if (speaking) R.string.editor_stop_reading else R.string.editor_read, size = 34) {
            if (speaking) speaker.stop() else speaker.speak(MarkText.printable(whole()))
            speaking = !speaking
        }
        IconAct(Icons.Rounded.TextDecrease, R.string.snip_smaller, size = 34) { look.size = (look.size - 2).coerceAtLeast(11) }
        IconAct(Icons.Rounded.TextIncrease, R.string.snip_bigger, size = 34) { look.size = (look.size + 2).coerceAtMost(33) }
        IconAct(Icons.Rounded.FormatBold, R.string.text_bold, selected = look.bold, size = 34) { look.bold = !look.bold }
        IconAct(
            if (look.align == 1) Icons.Rounded.FormatAlignCenter else if (look.align == 2) Icons.Rounded.FormatAlignRight else Icons.Rounded.FormatAlignLeft,
            R.string.text_align, size = 34,
        ) { look.align = (look.align + 1) % 3 }
        IconAct(Icons.Rounded.FormatTextdirectionRToL, R.string.text_direction, selected = look.rtl == true, size = 34) {
            look.rtl = when (look.rtl) { null -> true; true -> false; else -> null }
        }
        IconAct(Icons.Rounded.MoreHoriz, R.string.shelf_more, selected = look.panel == EditorPanel.MORE || look.panel == EditorPanel.VERSIONS, size = 34) { panel(EditorPanel.MORE) }
    }

    when (look.panel) {
        EditorPanel.NONE -> Unit
        EditorPanel.FORMAT -> Chips {
            listOf(
                R.string.editor_heading to LineStyle.HEADING,
                R.string.editor_subheading to LineStyle.SUBHEADING,
                R.string.editor_bullets to LineStyle.BULLET,
                R.string.editor_numbers to LineStyle.NUMBER,
                R.string.editor_tasks to LineStyle.TASK,
            ).forEach { (label, style) -> Act(stringResource(label)) { apply(MarkText.toggle(stateOf(value), style)) } }
            Act(stringResource(R.string.editor_check)) { apply(MarkText.check(stateOf(value))) }
        }
        EditorPanel.CLEAN -> Chips {
            listOf<Pair<Int, (String) -> String>>(
                R.string.text_tidy to TextTools::tidySpaces,
                R.string.editor_no_marks to TextTools::removeDiacritics,
                R.string.editor_digits_ar to TextTools::arabicDigits,
                R.string.editor_digits_latin to TextTools::latinDigits,
                R.string.editor_punctuation to TextTools::fixPunctuation,
                R.string.text_no_empty to TextTools::removeEmptyLines,
                R.string.text_join to TextTools::joinLines,
                R.string.text_sort to TextTools::sortLines,
                R.string.text_unique to TextTools::uniqueLines,
                R.string.text_upper to { s: String -> s.uppercase() },
                R.string.text_lower to { s: String -> s.lowercase() },
            ).forEach { (label, block) -> Act(stringResource(label)) { rewrite(block) } }
        }
        EditorPanel.FIND -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallField(find, R.string.text_find, Modifier.weight(1f), typing) { find = it }
            SmallField(replacement, R.string.text_replace, Modifier.weight(1f), typing) { replacement = it }
            val count = if (find.isEmpty()) 0 else value.text.split(find, ignoreCase = true).size - 1
            AssistChip(
                enabled = count > 0,
                onClick = { val out = value.text.replace(find, replacement, ignoreCase = true); replaceWith(TextFieldValue(out, TextRange(out.length))) },
                label = { Text("$count") },
            )
        }
        EditorPanel.DICTATE -> Chips {
            listOf("" to R.string.editor_lang_phone, "ar" to R.string.editor_lang_ar, "en" to R.string.editor_lang_en).forEach { (code, label) ->
                Act(stringResource(label)) {
                    EditorBridge.dictate(context, code) { heard ->
                        val before = value.text.getOrNull(value.selection.min - 1)
                        type(if (before == null || before.isWhitespace()) heard else " $heard")
                        save(value.text)
                    }
                }
            }
        }
        EditorPanel.MORE -> {
            var name by remember { mutableStateOf(doc.title) }
            SmallField(name, R.string.editor_name, Modifier.fillMaxWidth(), typing) { name = it.take(40); DocStore.rename(context, doc.id, name) }
            // Apps that offer to translate or check selected text, and give the result back.
            val helpers = remember { textHelpers(context) }
            Chips {
                helpers.forEach { (label, app) ->
                    Act(label) {
                        val from = value.selection.min
                        val to = value.selection.max
                        val sent = whole()
                        EditorBridge.process(context, app, sent) { back ->
                            replaceWith(
                                if (from == to) TextFieldValue(back, TextRange(back.length))
                                else TextFieldValue(value.text.replaceRange(from, to, back), TextRange(from, from + back.length)),
                            )
                        }
                    }
                }
                if (helpers.isEmpty()) Text(stringResource(R.string.editor_no_helpers), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Chips {
                Act(stringResource(R.string.editor_versions, doc.versions.size)) { look.panel = EditorPanel.VERSIONS }
                Act(stringResource(R.string.editor_txt_save)) { export(context, doc, value.text, pdf = false, save = true) }
                Act(stringResource(R.string.editor_txt_share)) { export(context, doc, value.text, pdf = false, save = false) }
                Act(stringResource(R.string.editor_pdf_save)) { export(context, doc, value.text, pdf = true, save = true) }
                Act(stringResource(R.string.editor_pdf_share)) { export(context, doc, value.text, pdf = true, save = false) }
                Act(stringResource(R.string.editor_to_shelf)) {
                    if (ShelfStore.addText(context, whole())) Toast.makeText(context, R.string.shelf_added, Toast.LENGTH_SHORT).show()
                }
                // Deleting a document takes two taps.
                Act(stringResource(if (armed) R.string.editor_delete_sure else R.string.editor_delete)) {
                    if (armed) DocStore.delete(context, doc.id) else armed = true
                }
            }
        }
        EditorPanel.VERSIONS -> Column(
            Modifier.fillMaxWidth().heightIn(max = 130.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (doc.versions.isEmpty()) Text(stringResource(R.string.editor_no_versions), style = MaterialTheme.typography.labelSmall)
            doc.versions.asReversed().forEach { v ->
                val at = android.text.format.DateUtils.getRelativeTimeSpanString(v.time).toString()
                Surface(
                    shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().clickable { replaceWith(TextFieldValue(v.text, TextRange(v.text.length))); look.panel = EditorPanel.NONE },
                ) {
                    Text(
                        "$at  ·  ${v.text.replace('\n', ' ').take(60)}", Modifier.padding(8.dp),
                        style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val styled = remember(look.size, primary) { MarkStyling(look.size, primary) }
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.weight(1f).fillMaxWidth()) {
        Box(Modifier.padding(10.dp).verticalScroll(rememberScrollState())) {
            BasicTextField(
                value = value,
                onValueChange = { next ->
                    val list = MarkText.continueList(value.text, next.text, next.selection.start)
                    when {
                        list != null -> apply(list)
                        // A tap right on a task box ticks it.
                        next.text == value.text && next.selection.collapsed && next.selection != value.selection &&
                            MarkText.onBox(next.text, next.selection.start) -> apply(MarkText.check(stateOf(next)))
                        else -> change(next)
                    }
                },
                modifier = Modifier.fillMaxWidth().onFocusChanged { f ->
                    typing(f.isFocused)
                    if (f.isFocused) view.postDelayed({ context.getSystemService(InputMethodManager::class.java)?.showSoftInput(view, 0) }, 300)
                },
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = look.size.sp,
                    fontWeight = if (look.bold) FontWeight.Bold else FontWeight.Normal,
                    textAlign = if (look.align == 1) TextAlign.Center else if (look.align == 2) TextAlign.Right else TextAlign.Left,
                    textDirection = when (look.rtl) { true -> TextDirection.Rtl; false -> TextDirection.Ltr; null -> TextDirection.Content },
                ),
                visualTransformation = styled,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            )
        }
    }
    Text(
        stringResource(R.string.text_count, TextTools.words(value.text), value.text.length),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Draws headings large, ticked tasks struck through and the marks in colour; the text itself is not changed. */
private class MarkStyling(private val size: Int, private val accent: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = AnnotatedString.Builder(text)
        var at = 0
        text.text.split('\n').forEach { line ->
            val mark = MarkText.prefixOf(line)
            if (mark.isNotEmpty()) {
                val end = at + line.length
                if (mark.startsWith("#")) {
                    out.addStyle(SpanStyle(fontSize = (size * if (mark == "# ") 1.5f else 1.25f).sp, fontWeight = FontWeight.Bold), at, end)
                }
                if (mark.startsWith("[x") || mark.startsWith("[X")) {
                    out.addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = accent.copy(alpha = 0.6f)), at + mark.length, end)
                }
                out.addStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold), at, at + mark.length)
            }
            at += line.length + 1
        }
        return TransformedText(out.toAnnotatedString(), OffsetMapping.Identity)
    }
}

@Composable
private fun Chips(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
private fun Act(label: String, onClick: () -> Unit) = AssistChip(onClick = onClick, label = { Text(label) })

private fun textHelpers(context: Context): List<Pair<String, ComponentName>> = runCatching {
    val query = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
    context.packageManager.queryIntentActivities(query, 0)
        .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.exported }
        .map { it.loadLabel(context.packageManager).toString() to ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        .take(12)
}.getOrDefault(emptyList())

private fun export(context: Context, doc: TextDoc, text: String, pdf: Boolean, save: Boolean) {
    val title = doc.label.ifBlank { "OneHand" }
    val app = context.applicationContext
    Thread {
        val file = if (pdf) Exporter.docPdf(app, title, text) else Exporter.txt(app, title, text)
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            val mime = if (pdf) "application/pdf" else "text/plain"
            when {
                file == null -> Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show()
                save -> EditorBridge.save(app, file, mime)
                else -> Exporter.share(app, file, mime)
            }
        }
    }.start()
}

@Composable
internal fun SmallField(text: String, hint: Int, modifier: Modifier, typing: (Boolean) -> Unit, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier) {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            if (text.isEmpty()) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value = text, onValueChange = onChange, singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { f ->
                    typing(f.isFocused)
                    if (f.isFocused) view.postDelayed({ context.getSystemService(InputMethodManager::class.java)?.showSoftInput(view, 0) }, 300)
                },
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun shareWords(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
