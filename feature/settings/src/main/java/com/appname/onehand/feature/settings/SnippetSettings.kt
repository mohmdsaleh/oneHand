package com.appname.onehand.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.Snippet
import com.appname.onehand.core.model.SnippetMatcher
import com.appname.onehand.core.model.SnippetMode
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.groupPos

/** Text shortcuts: type a trigger in any field and get a ready text, or a small list of texts to pick from. */
@Composable
fun SnippetsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Snippet?>(null) }
    var isNew by remember { mutableStateOf(false) }

    editing?.let { cur ->
        SnippetDialog(
            initial = cur, existing = s.snippets.filter { it.id != cur.id || isNew }.map { it.trigger.lowercase() },
            onDismiss = { editing = null },
            onSave = { sn ->
                viewModel.edit { st ->
                    val kept = st.snippets.filter { it.id != cur.id }
                    st.copy(snippets = SnippetMatcher.sanitize(kept + sn.copy(id = cur.id.ifBlank { "sn" + System.currentTimeMillis() })))
                }
                editing = null
            },
        )
    }

    ScreenList {
        item { ScreenHeader(stringResource(R.string.snip_title), stringResource(R.string.snip_sub), onBack) }
        item {
            androidx.compose.material3.Text(
                stringResource(R.string.snippet_vars),
                androidx.compose.ui.Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.snip_enable), subtitle = stringResource(R.string.snip_enable_sub),
                checked = s.snippetsEnabled, onCheckedChange = { v -> viewModel.edit { it.copy(snippetsEnabled = v) } }, pos = GroupPos.SINGLE,
            )
        }
        item {
            OutlinedButton(
                onClick = { isNew = true; editing = Snippet(trigger = "", mode = SnippetMode.CHOOSE, texts = listOf("")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.padding(start = 6.dp)); Text(stringResource(R.string.snip_add)) }
        }
        if (s.snippets.isEmpty()) {
            item { Text(stringResource(R.string.snip_empty), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        s.snippets.forEachIndexed { i, sn ->
            item(key = sn.id) {
                GroupCard(groupPos(i, s.snippets.size), onClick = { isNew = false; editing = sn }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sn.trigger, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text(
                                if (sn.mode == SnippetMode.DIRECT) sn.texts.firstOrNull().orEmpty().replace('\n', ' ')
                                else stringResource(R.string.snip_options_count, sn.options().size),
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { viewModel.edit { st -> st.copy(snippets = st.snippets.filter { it.id != sn.id }) } }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.shortcut_delete))
                        }
                    }
                }
            }
        }
        item { Text(stringResource(R.string.snip_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp)) }
    }
}

@Composable
private fun SnippetDialog(initial: Snippet, existing: List<String>, onDismiss: () -> Unit, onSave: (Snippet) -> Unit) {
    var trigger by remember { mutableStateOf(initial.trigger) }
    var mode by remember { mutableStateOf(initial.mode) }
    var texts by remember { mutableStateOf(initial.texts.ifEmpty { listOf("") }) }
    val clash = trigger.trim().lowercase() in existing
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snip_edit)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    trigger, { trigger = it.filter { c -> !c.isWhitespace() }.take(Snippet.MAX_TRIGGER) }, singleLine = true,
                    label = { Text(stringResource(R.string.snip_trigger)) }, isError = clash, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text(stringResource(if (clash) R.string.snip_clash else R.string.snip_trigger_hint)) },
                )
                SegmentedPills(
                    listOf(R.string.snip_mode_choose, R.string.snip_mode_direct).map { stringResource(it) },
                    if (mode == SnippetMode.CHOOSE) 0 else 1,
                    { i -> mode = if (i == 0) SnippetMode.CHOOSE else SnippetMode.DIRECT },
                )
                Text(stringResource(if (mode == SnippetMode.DIRECT) R.string.snip_direct_hint else R.string.snip_choose_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                texts.forEachIndexed { i, t ->
                    if (mode == SnippetMode.DIRECT && i > 0) return@forEachIndexed
                    Row(verticalAlignment = Alignment.Top) {
                        OutlinedTextField(
                            t, { v -> texts = texts.toMutableList().also { it[i] = v.take(Snippet.MAX_TEXT_LEN) } },
                            label = { Text(stringResource(R.string.snip_text_n, i + 1)) }, modifier = Modifier.weight(1f), minLines = 2,
                        )
                        if (texts.size > 1) IconButton(onClick = { texts = texts.filterIndexed { j, _ -> j != i } }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.shortcut_delete))
                        }
                    }
                }
                if (mode == SnippetMode.CHOOSE) {
                    OutlinedButton(onClick = { texts = texts + "" }, enabled = texts.size < Snippet.MAX_TEXTS) { Text(stringResource(R.string.snip_add_text)) }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val kept = if (mode == SnippetMode.DIRECT) texts.take(1) else texts
                    onSave(initial.copy(trigger = trigger.trim(), mode = mode, texts = kept.filter { it.isNotEmpty() }))
                },
                enabled = trigger.isNotBlank() && !clash && texts.any { it.isNotEmpty() },
            ) { Text(stringResource(R.string.snip_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.snip_cancel)) } },
    )
}
