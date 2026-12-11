package com.appname.onehand.core.ui.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.PanelButton
import com.appname.onehand.core.model.PanelSpec
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.FullScreenDialog
import com.appname.onehand.core.ui.rememberUiDeps

/** An action that types a text you wrote at the caret of the focused field. */
@Composable
fun TextActionDialog(initial: ActionRef?, onDismiss: () -> Unit, onSave: (ActionRef) -> Unit) {
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var text by remember { mutableStateOf(initial?.extra.orEmpty()) }
    FullScreenDialog(stringResource(R.string.text_title), stringResource(R.string.text_sub), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(label, { label = it.take(24) }, singleLine = true, label = { Text(stringResource(R.string.field_label)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                text, { text = it.take(2000) }, label = { Text(stringResource(R.string.text_field)) },
                minLines = 4, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text(stringResource(R.string.text_hint)) },
            )
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = { onSave(ActionRef.text(text, label.trim().ifBlank { null }).copy(icon = initial?.icon, iconText = initial?.iconText)); onDismiss() },
                enabled = text.isNotEmpty(), shape = CircleShape,
            ) { Text(stringResource(R.string.done)) }
        }
    }
}

/** Builds a floating window of buttons, each one linked to its own action. */
@Composable
fun PanelEditorDialog(initial: ActionRef?, rings: List<RingConfig>, onDismiss: () -> Unit, onSave: (ActionRef) -> Unit) {
    val resolver = rememberUiDeps().resolver()
    val start = remember(initial) { PanelSpec.fromJson(initial?.extra) ?: PanelSpec() }
    var title by remember { mutableStateOf(start.title.ifBlank { initial?.label.orEmpty() }) }
    var columns by remember { mutableStateOf(start.columns) }
    var buttons by remember { mutableStateOf(start.buttons) }
    var picking by remember { mutableStateOf(-1) } // index of the button being linked, buttons.size = a new one

    FullScreenDialog(stringResource(R.string.panel_title), stringResource(R.string.panel_sub), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(title, { title = it.take(24) }, singleLine = true, label = { Text(stringResource(R.string.field_label)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.panel_columns), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..4).forEach { n -> FilterChip(selected = columns == n, onClick = { columns = n }, label = { Text("$n") }, shape = CircleShape) }
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.panel_buttons), style = MaterialTheme.typography.titleMedium)
            buttons.forEachIndexed { i, b ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            b.label, { v -> buttons = buttons.toMutableList().also { it[i] = b.copy(label = v.take(20)) } },
                            singleLine = true, label = { Text(stringResource(R.string.field_label)) }, modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { if (i > 0) buttons = buttons.toMutableList().also { it.add(i - 1, it.removeAt(i)) } }, enabled = i > 0) {
                            Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.move_up))
                        }
                        IconButton(onClick = { if (i < buttons.lastIndex) buttons = buttons.toMutableList().also { it.add(i + 1, it.removeAt(i)) } }, enabled = i < buttons.lastIndex) {
                            Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.move_down))
                        }
                        IconButton(onClick = { buttons = buttons.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                    }
                    OutlinedButton(onClick = { picking = i }) {
                        Text(if (b.action.isNone) stringResource(R.string.panel_link) else resolver.resolve(b.action).title)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { picking = buttons.size }, enabled = buttons.size < PanelSpec.MAX_BUTTONS) { Text(stringResource(R.string.panel_add)) }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    val spec = PanelSpec(title.trim(), buttons.filter { !it.action.isNone }, columns)
                    onSave(ActionRef.panel(spec, title.trim().ifBlank { null }).copy(icon = initial?.icon, iconText = initial?.iconText))
                    onDismiss()
                },
                enabled = buttons.any { !it.action.isNone }, shape = CircleShape,
            ) { Text(stringResource(R.string.done)) }
        }
    }
    if (picking >= 0) {
        ActionPickerSheet(
            title = stringResource(R.string.panel_link), subtitle = "", usedKeys = emptySet(), rings = rings, allowRings = true,
            onDismiss = { picking = -1 },
            onPick = { ref ->
                val idx = picking
                buttons = if (idx >= buttons.size) buttons + PanelButton("", ref)
                else buttons.toMutableList().also { it[idx] = it[idx].copy(action = ref) }
                picking = -1
            },
        )
    }
}
