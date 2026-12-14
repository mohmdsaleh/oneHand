package com.appname.onehand.core.overlay

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.NoteStore
import com.appname.onehand.core.model.FindOptions
import com.appname.onehand.core.model.Note
import com.appname.onehand.core.model.NoteList
import com.appname.onehand.core.model.TextHistory
import com.appname.onehand.core.model.TextSearch
import com.appname.onehand.core.model.TextStats
import kotlinx.coroutines.delay

/** Quick notes as a small text editor in a pop-up window: list, search, find and replace, undo, copy, share. */
@Composable
internal fun NoteEditorPanel() {
    val context = LocalContext.current
    val notes by NoteStore.notes(context).collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by remember { mutableStateOf<Note?>(null) }
    val request by NoteStore.request.collectAsStateWithLifecycle()
    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        var text = ""
        if (r.fromClipboard) {
            // The window needs a moment to get focus before Android lets us read the clipboard.
            delay(250)
            com.appname.onehand.core.actions.ClipboardHistory.capture(context)
            text = com.appname.onehand.core.actions.ClipboardHistory.items.value.firstOrNull().orEmpty()
        }
        val n = NoteStore.newNote().copy(text = text)
        fresh = n
        openId = n.id
        NoteStore.consume(r)
    }
    val list = notes.orEmpty()
    val current = openId?.let { id -> list.firstOrNull { it.id == id } ?: fresh?.takeIf { it.id == id } }
    if (current != null) {
        NoteEditor(current, onBack = { openId = null; fresh = null })
    } else {
        NoteList(list, onOpen = { openId = it.id }, onNew = { val n = NoteStore.newNote(); fresh = n; openId = n.id })
    }
}

@Composable
private fun NoteList(notes: List<Note>, onOpen: (Note) -> Unit, onNew: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(notes, query) { NoteList.search(NoteList.sorted(notes), query) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.panel_notes), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
            Button(onClick = onNew, shape = CircleShape) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.note_new))
            }
        }
        if (notes.isNotEmpty()) OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
            placeholder = { Text(stringResource(R.string.note_search)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_close)) } },
        )
        if (shown.isEmpty()) {
            Text(stringResource(if (notes.isEmpty()) R.string.note_empty else R.string.note_no_match), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
        } else {
            LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(shown, key = { it.id }) { n ->
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().clickable { onOpen(n) }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(n.displayTitle.ifBlank { stringResource(R.string.note_untitled) }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (n.preview.isNotBlank()) Text(n.preview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    DateUtils.getRelativeTimeSpanString(n.updatedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (n.pinned) Icon(Icons.Rounded.PushPin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Paints every find-and-replace match; the current one stronger. */
private class MatchHighlight(
    private val matches: List<IntRange>, private val current: Int,
    private val all: androidx.compose.ui.graphics.Color, private val cur: androidx.compose.ui.graphics.Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (matches.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val out = buildAnnotatedString {
            append(text)
            matches.forEachIndexed { i, r ->
                if (r.last < text.length) addStyle(SpanStyle(background = if (i == current) cur else all), r.first, r.last + 1)
            }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteEditor(note: Note, onBack: () -> Unit) {
    val context = LocalContext.current
    var title by rememberSaveable(note.id) { mutableStateOf(note.title) }
    var body by remember(note.id) { mutableStateOf(TextFieldValue(note.text, TextRange(note.text.length))) }
    var pinned by rememberSaveable(note.id) { mutableStateOf(note.pinned) }
    val history = remember(note.id) { TextHistory(note.text) }
    var finding by rememberSaveable { mutableStateOf(false) }
    var findQ by rememberSaveable { mutableStateOf("") }
    var replQ by rememberSaveable { mutableStateOf("") }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var wholeWord by rememberSaveable { mutableStateOf(false) }
    var useRegex by rememberSaveable { mutableStateOf(false) }
    var matchIndex by remember { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var fontSize by rememberSaveable { mutableStateOf(16) }
    var message by remember { mutableStateOf<String?>(null) }

    val opts = FindOptions(matchCase, wholeWord, useRegex)
    val matches = remember(body.text, findQ, matchCase, wholeWord, useRegex, finding) { if (finding) TextSearch.find(body.text, findQ, opts) else emptyList() }
    val currentMatch = if (matches.isEmpty()) -1 else matchIndex.coerceIn(0, matches.lastIndex)
    val stats = remember(body.text) { TextStats.of(body.text) }

    fun persist() {
        NoteStore.save(context, note.copy(title = title.trim(), text = body.text, pinned = pinned, updatedAt = if (title.trim() != note.title || body.text != note.text) System.currentTimeMillis() else note.updatedAt))
    }
    val save by rememberUpdatedState(::persist)
    LaunchedEffect(title, body.text, pinned) { delay(500); save() }
    LaunchedEffect(body.text) { delay(700); history.commit(body.text) }
    DisposableEffect(note.id) { onDispose { save() } }

    fun setText(t: String, caret: Int = t.length) { body = TextFieldValue(t, TextRange(caret.coerceIn(0, t.length))) }
    fun jump(i: Int) {
        val r = matches.getOrNull(i) ?: return
        matchIndex = i
        body = body.copy(selection = TextRange(r.first, r.last + 1))
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { save(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.note_back)) }
            Text(stringResource(R.string.note_stats, stats.words, stats.characters), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            IconButton(onClick = { history.commit(body.text); history.undo()?.let { setText(it) } }) { Icon(Icons.Rounded.Undo, stringResource(R.string.note_undo)) }
            IconButton(onClick = { history.redo()?.let { setText(it) } }) { Icon(Icons.Rounded.Redo, stringResource(R.string.note_redo)) }
            IconButton(onClick = { finding = !finding }) { Icon(Icons.Rounded.Search, stringResource(R.string.note_find), tint = if (finding) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
        }
        OutlinedTextField(
            title, { title = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
            placeholder = { Text(stringResource(R.string.note_title_hint)) },
            textStyle = TextStyle(fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content),
        )
        if (finding) {
            OutlinedTextField(
                findQ, { findQ = it; matchIndex = 0 }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                placeholder = { Text(stringResource(R.string.note_find_hint)) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (matches.isEmpty()) "0" else "${currentMatch + 1}/${matches.size}", style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { jump(TextSearch.nextIndex(matches, body.selection.min, false)) }, enabled = matches.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.note_prev)) }
                        IconButton(onClick = { jump(TextSearch.nextIndex(matches, body.selection.max, true)) }, enabled = matches.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.note_next)) }
                    }
                },
            )
            OutlinedTextField(
                replQ, { replQ = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp),
                placeholder = { Text(stringResource(R.string.note_replace_hint)) },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(matchCase, { matchCase = !matchCase }, { Text(stringResource(R.string.note_match_case)) }, shape = CircleShape)
                FilterChip(wholeWord, { wholeWord = !wholeWord }, { Text(stringResource(R.string.note_whole_word)) }, shape = CircleShape)
                FilterChip(useRegex, { useRegex = !useRegex }, { Text(stringResource(R.string.note_regex)) }, shape = CircleShape)
                AssistChip(
                    onClick = {
                        val r = matches.getOrNull(currentMatch) ?: return@AssistChip
                        history.commit(body.text)
                        val t = TextSearch.replaceRange(body.text, r, replQ)
                        setText(t, r.first + replQ.length); history.commit(t)
                    },
                    label = { Text(stringResource(R.string.note_replace)) }, enabled = matches.isNotEmpty(), shape = CircleShape,
                )
                AssistChip(
                    onClick = {
                        history.commit(body.text)
                        val (t, n) = TextSearch.replaceAll(body.text, findQ, replQ, opts)
                        setText(t); history.commit(t)
                        message = context.getString(R.string.note_replaced, n)
                    },
                    label = { Text(stringResource(R.string.note_replace_all)) }, enabled = matches.isNotEmpty(), shape = CircleShape,
                )
            }
            message?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
        }
        OutlinedTextField(
            body, { body = it; message = null }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = if (finding) 220.dp else 320.dp), shape = RoundedCornerShape(14.dp),
            placeholder = { Text(stringResource(R.string.panel_note_hint)) },
            textStyle = TextStyle(fontSize = fontSize.sp, lineHeight = (fontSize * 1.45f).sp, textDirection = TextDirection.Content),
            visualTransformation = if (matches.isEmpty()) VisualTransformation.None
            else MatchHighlight(matches, currentMatch, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.primaryContainer),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { pinned = !pinned }) { Icon(Icons.Rounded.PushPin, stringResource(R.string.note_pin), tint = if (pinned) MaterialTheme.colorScheme.primary else LocalContentColor.current) }
            IconButton(onClick = { fontSize = (fontSize - 2).coerceAtLeast(12) }) { Icon(Icons.Rounded.TextDecrease, stringResource(R.string.note_smaller)) }
            IconButton(onClick = { fontSize = (fontSize + 2).coerceAtMost(32) }) { Icon(Icons.Rounded.TextIncrease, stringResource(R.string.note_bigger)) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {
                val sel = body.selection
                copyText(context, if (!sel.collapsed) body.text.substring(sel.min, sel.max) else body.text)
            }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.panel_copy)) }
            IconButton(onClick = { shareText(context, title, body.text) }) { Icon(Icons.Rounded.Share, stringResource(R.string.panel_share)) }
            if (confirmDelete) {
                TextButton(onClick = { NoteStore.delete(context, note.id); onBack() }) { Text(stringResource(R.string.note_delete_confirm), color = MaterialTheme.colorScheme.error) }
            } else {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.note_delete)) }
            }
        }
    }
}
