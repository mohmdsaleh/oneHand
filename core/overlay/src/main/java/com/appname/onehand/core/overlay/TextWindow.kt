package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatTextdirectionRToL
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SubdirectoryArrowLeft
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.model.TextTools
import kotlinx.coroutines.delay

/**
 * One text of the shelf in its own floating window: edit it, restyle how it reads, clean it up, find and
 * replace, and put it into the app underneath. Changes are kept as you type.
 */
@Composable
internal fun TextWindow(id: String, initial: String, insert: (String) -> Boolean, typing: (Boolean) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var value by remember { mutableStateOf(TextFieldValue(initial)) }
    var history by remember { mutableStateOf(emptyList<TextFieldValue>()) }
    var size by remember { mutableStateOf(15) }
    var bold by remember { mutableStateOf(false) }
    var rtl by remember { mutableStateOf<Boolean?>(null) }
    var align by remember { mutableStateOf(0) }
    var finding by remember { mutableStateOf(false) }
    var tools by remember { mutableStateOf(false) }
    var find by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }

    fun change(next: TextFieldValue) {
        if (next.text != value.text) history = (history + value).takeLast(50)
        value = next
    }
    val from = value.selection.min
    val to = value.selection.max
    val selected = value.text.substring(from, to)

    /** Replaces the selection, or the whole text when nothing is selected. */
    fun rewrite(block: (String) -> String) {
        if (selected.isEmpty()) {
            val out = block(value.text)
            change(TextFieldValue(out, TextRange(out.length)))
        } else {
            val out = block(selected)
            change(TextFieldValue(value.text.replaceRange(from, to, out), TextRange(from, from + out.length)))
        }
    }

    fun put(words: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("OneHand", words))
        Toast.makeText(context, R.string.shelf_copied, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(value.text) {
        delay(500)
        ShelfStore.updateText(context, id, value.text)
    }

    // Closing the window right after typing must not lose the last words.
    val latest by rememberUpdatedState(value.text)
    DisposableEffect(Unit) { onDispose { ShelfStore.updateText(context, id, latest) } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = 34) { put(selected.ifEmpty { value.text }) }
            IconAct(Icons.Rounded.ContentCut, R.string.text_cut, enabled = selected.isNotEmpty(), size = 34) { put(selected); rewrite { "" } }
            IconAct(Icons.Rounded.ContentPaste, R.string.shelf_paste, size = 34) {
                val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
                val words = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                if (words != null) change(TextFieldValue(value.text.replaceRange(from, to, words), TextRange(from + words.length)))
            }
            IconAct(Icons.Rounded.SelectAll, R.string.ocr_select_all, size = 34) { value = value.copy(selection = TextRange(0, value.text.length)) }
            IconAct(Icons.Rounded.Undo, R.string.snip_undo, enabled = history.isNotEmpty(), size = 34) {
                history.lastOrNull()?.let { value = it; history = history.dropLast(1) }
            }
            IconAct(Icons.Rounded.SubdirectoryArrowLeft, R.string.text_insert, size = 34) {
                if (!insert(selected.ifEmpty { value.text })) Toast.makeText(context, R.string.ocr_no_field, Toast.LENGTH_SHORT).show()
            }
            IconAct(Icons.Rounded.Share, R.string.snip_share, size = 34) { shareWords(context, selected.ifEmpty { value.text }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            IconAct(Icons.Rounded.TextDecrease, R.string.snip_smaller, size = 34) { size = (size - 2).coerceAtLeast(11) }
            IconAct(Icons.Rounded.TextIncrease, R.string.snip_bigger, size = 34) { size = (size + 2).coerceAtMost(33) }
            IconAct(Icons.Rounded.FormatBold, R.string.text_bold, selected = bold, size = 34) { bold = !bold }
            IconAct(
                if (align == 1) Icons.Rounded.FormatAlignCenter else if (align == 2) Icons.Rounded.FormatAlignRight else Icons.Rounded.FormatAlignLeft,
                R.string.text_align, size = 34,
            ) { align = (align + 1) % 3 }
            IconAct(Icons.Rounded.FormatTextdirectionRToL, R.string.text_direction, selected = rtl == true, size = 34) {
                rtl = when (rtl) { null -> true; true -> false; else -> null }
            }
            IconAct(Icons.Rounded.FindReplace, R.string.text_find, selected = finding, size = 34) { finding = !finding }
            IconAct(Icons.Rounded.MoreHoriz, R.string.shelf_more, selected = tools, size = 34) { tools = !tools }
        }
        if (tools) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf<Pair<Int, (String) -> String>>(
                R.string.text_tidy to TextTools::tidySpaces,
                R.string.text_no_empty to TextTools::removeEmptyLines,
                R.string.text_join to TextTools::joinLines,
                R.string.text_sort to TextTools::sortLines,
                R.string.text_unique to TextTools::uniqueLines,
                R.string.text_upper to { s: String -> s.uppercase() },
                R.string.text_lower to { s: String -> s.lowercase() },
            ).forEach { (label, block) -> AssistChip(onClick = { rewrite(block) }, label = { Text(stringResource(label)) }) }
        }
        if (finding) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallField(find, R.string.text_find, Modifier.weight(1f), typing) { find = it }
            SmallField(replacement, R.string.text_replace, Modifier.weight(1f), typing) { replacement = it }
            val count = if (find.isEmpty()) 0 else value.text.split(find, ignoreCase = true).size - 1
            AssistChip(
                enabled = count > 0,
                onClick = { val out = value.text.replace(find, replacement, ignoreCase = true); change(TextFieldValue(out, TextRange(out.length))) },
                label = { Text("$count") },
            )
        }
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.padding(10.dp).verticalScroll(rememberScrollState())) {
                BasicTextField(
                    value = value,
                    onValueChange = { change(it) },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { f ->
                        typing(f.isFocused)
                        if (f.isFocused) view.postDelayed({ context.getSystemService(InputMethodManager::class.java)?.showSoftInput(view, 0) }, 300)
                    },
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = size.sp,
                        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                        textAlign = if (align == 1) TextAlign.Center else if (align == 2) TextAlign.Right else TextAlign.Left,
                        textDirection = when (rtl) { true -> TextDirection.Rtl; false -> TextDirection.Ltr; null -> TextDirection.Content },
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Text(
            stringResource(R.string.text_count, TextTools.words(value.text), value.text.length),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SmallField(text: String, hint: Int, modifier: Modifier, typing: (Boolean) -> Unit, onChange: (String) -> Unit) {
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
