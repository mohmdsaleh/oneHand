package com.appname.onehand.core.ui.picker

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.IconLibrary
import com.appname.onehand.core.actions.IntentRunner
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.ExtraType
import com.appname.onehand.core.model.IntentExtra
import com.appname.onehand.core.model.IntentSpec
import com.appname.onehand.core.model.IntentTarget
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.FullScreenDialog
import com.appname.onehand.core.ui.components.PieIconCircle
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill

private enum class EditorMode { LINK, INTENT, RAW }

private class Preset(val label: Int, val mode: EditorMode, val spec: IntentSpec, val name: Int)

private val presets = listOf(
    Preset(R.string.preset_link, EditorMode.LINK, IntentSpec(data = "https://"), R.string.preset_link_name),
    Preset(
        R.string.preset_macrodroid, EditorMode.INTENT,
        IntentSpec(target = IntentTarget.BROADCAST, action = "com.onehandpro.RUN_MACRO"), R.string.preset_macrodroid_name,
    ),
    Preset(
        R.string.preset_tasker, EditorMode.INTENT,
        IntentSpec(target = IntentTarget.BROADCAST, action = "com.onehandpro.TASKER_EVENT"), R.string.preset_tasker_name,
    ),
    Preset(R.string.preset_call, EditorMode.INTENT, IntentSpec(action = Intent.ACTION_DIAL, data = "tel:"), R.string.preset_call_name),
    Preset(
        R.string.preset_email, EditorMode.INTENT,
        IntentSpec(action = Intent.ACTION_SENDTO, data = "mailto:", extras = listOf(IntentExtra("android.intent.extra.SUBJECT", "", ExtraType.STRING))),
        R.string.preset_email_name,
    ),
    Preset(
        R.string.preset_share, EditorMode.INTENT,
        IntentSpec(action = Intent.ACTION_SEND, mimeType = "text/plain", extras = listOf(IntentExtra("android.intent.extra.TEXT", "", ExtraType.STRING))),
        R.string.preset_share_name,
    ),
    Preset(R.string.preset_activity, EditorMode.INTENT, IntentSpec(packageName = "", className = ""), R.string.preset_activity_name),
)

private fun IntentTarget.label(): Int = when (this) {
    IntentTarget.ACTIVITY -> R.string.target_activity
    IntentTarget.BROADCAST -> R.string.target_broadcast
    IntentTarget.SERVICE -> R.string.target_service
    IntentTarget.FOREGROUND_SERVICE -> R.string.target_fg_service
}

private class ExtraRow(key: String, value: String, type: ExtraType) {
    var key by mutableStateOf(key)
    var value by mutableStateOf(value)
    var type by mutableStateOf(type)
}

/**
 * Full-screen editor for custom intents and links: delivery (activity, broadcast, service),
 * action, data, MIME type, package/class, categories, typed extras, a raw intent URI, an icon,
 * presets, a live preview of the resulting intent and a Test button.
 */
@Composable
fun IntentEditorDialog(
    initial: ActionRef?,
    startAsLink: Boolean,
    onDismiss: () -> Unit,
    onSave: (ActionRef) -> Unit,
) {
    val context = LocalContext.current
    val initialSpec = remember(initial) {
        IntentSpec.fromJson(initial?.extra) ?: initial?.extra?.takeIf { it.isNotBlank() }?.let {
            if (it.startsWith("http")) IntentSpec(data = it) else IntentSpec(rawUri = it)
        }
    }
    var mode by rememberSaveable {
        mutableStateOf(
            when {
                initialSpec == null -> if (startAsLink) EditorMode.LINK else EditorMode.INTENT
                initialSpec.rawUri.isNotBlank() -> EditorMode.RAW
                initialSpec.action.isBlank() && initialSpec.data.startsWith("http") -> EditorMode.LINK
                else -> EditorMode.INTENT
            },
        )
    }
    var name by rememberSaveable { mutableStateOf(initial?.label.orEmpty()) }
    var iconName by rememberSaveable { mutableStateOf(initial?.icon) }
    var iconText by rememberSaveable { mutableStateOf(initial?.iconText) }
    var target by rememberSaveable { mutableStateOf(initialSpec?.target ?: IntentTarget.ACTIVITY) }
    var action by rememberSaveable { mutableStateOf(initialSpec?.action.orEmpty()) }
    var data by rememberSaveable { mutableStateOf(initialSpec?.data ?: if (startAsLink) "https://" else "") }
    var mime by rememberSaveable { mutableStateOf(initialSpec?.mimeType.orEmpty()) }
    var pkg by rememberSaveable { mutableStateOf(initialSpec?.packageName.orEmpty()) }
    var cls by rememberSaveable { mutableStateOf(initialSpec?.className.orEmpty()) }
    var categories by rememberSaveable { mutableStateOf(initialSpec?.categories?.joinToString(", ").orEmpty()) }
    var raw by rememberSaveable { mutableStateOf(initialSpec?.rawUri.orEmpty()) }
    var newTask by rememberSaveable { mutableStateOf(initialSpec?.newTask ?: true) }
    val extras = remember {
        mutableStateListOf<ExtraRow>().apply { initialSpec?.extras?.forEach { add(ExtraRow(it.key, it.value, it.type)) } }
    }
    var showIcons by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    fun spec(): IntentSpec = when (mode) {
        EditorMode.LINK -> IntentSpec(data = data.trim().let { if (it.isNotEmpty() && !it.contains("://") && !it.contains(':')) "https://$it" else it })
        EditorMode.RAW -> IntentSpec(rawUri = raw.trim(), target = target, newTask = newTask)
        EditorMode.INTENT -> IntentSpec(
            target = target, action = action, data = data, mimeType = mime, packageName = pkg, className = cls,
            categories = categories.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() },
            extras = extras.map { IntentExtra(it.key, it.value, it.type) }, newTask = newTask,
        )
    }

    val invalidText = stringResource(R.string.intent_invalid)
    val built = IntentRunner.build(spec())
    val preview = built.fold(
        onSuccess = { it.toUri(Intent.URI_INTENT_SCHEME) },
        onFailure = { it.message ?: invalidText },
    )
    val defaultLabel = when (mode) {
        EditorMode.LINK -> data.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { stringResource(R.string.kind_link) }
        else -> action.substringAfterLast('.').ifBlank { stringResource(R.string.kind_intent_name) }
    }

    FullScreenDialog(
        title = stringResource(if (mode == EditorMode.LINK) R.string.link_editor_title else R.string.intent_editor_title),
        subtitle = stringResource(R.string.intent_editor_subtitle),
        onDismiss = onDismiss,
    ) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(stringResource(R.string.intent_presets), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.padding(top = 6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets) { p ->
                        AssistChip(
                            onClick = {
                                val s = p.spec
                                mode = p.mode
                                target = s.target; action = s.action; data = s.data; mime = s.mimeType
                                pkg = s.packageName; cls = s.className
                                extras.clear(); s.extras.forEach { extras.add(ExtraRow(it.key, it.value, it.type)) }
                                if (name.isBlank()) name = context.getString(p.name)
                            },
                            label = { Text(stringResource(p.label)) },
                            shape = CircleShape,
                        )
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_label)) },
                    placeholder = { Text(defaultLabel) },
                    singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val preview = iconText?.let { PieIcon.Text(it) } ?: PieIcon.Vector(IconLibrary[iconName] ?: Icons.Rounded.PlayArrow)
                    PieIconCircle(preview, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.intent_icon), style = MaterialTheme.typography.titleSmall)
                        Text(
                            when {
                                iconText != null -> stringResource(R.string.icon_summary_text, iconText.orEmpty())
                                iconName != null -> iconName.orEmpty()
                                else -> stringResource(R.string.icon_default)
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TonalPill(stringResource(R.string.icon_change), onClick = { showIcons = true })
                }
            }
            item {
                SegmentedPills(
                    listOf(stringResource(R.string.mode_link), stringResource(R.string.mode_intent), stringResource(R.string.mode_raw)),
                    mode.ordinal, { mode = EditorMode.entries[it] },
                )
            }
            when (mode) {
                EditorMode.LINK -> item {
                    OutlinedTextField(
                        value = data, onValueChange = { data = it },
                        label = { Text(stringResource(R.string.field_url)) },
                        supportingText = { Text(stringResource(R.string.link_hint)) },
                        singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                }

                EditorMode.RAW -> {
                    item { TargetPicker(target) { target = it } }
                    item {
                        OutlinedTextField(
                            value = raw, onValueChange = { raw = it },
                            label = { Text(stringResource(R.string.field_raw)) },
                            supportingText = { Text(stringResource(R.string.raw_hint)) },
                            shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                        )
                    }
                }

                EditorMode.INTENT -> {
                    item { TargetPicker(target) { target = it } }
                    item { Field(action, { action = it }, R.string.field_action, R.string.hint_action) }
                    item { Field(data, { data = it }, R.string.field_data, R.string.hint_data, KeyboardType.Uri) }
                    item { Field(mime, { mime = it }, R.string.field_mime, R.string.hint_mime) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box1(Modifier.weight(1f)) { Field(pkg, { pkg = it }, R.string.field_package, R.string.hint_package) }
                            Box1(Modifier.weight(1f)) { Field(cls, { cls = it }, R.string.field_class, R.string.hint_class) }
                        }
                    }
                    item { Field(categories, { categories = it }, R.string.field_categories, R.string.hint_categories) }
                    item {
                        Text(stringResource(R.string.field_extras), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.hint_extras), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(extras.size) { i ->
                        val row = extras[i]
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = row.key, onValueChange = { row.key = it },
                                    label = { Text(stringResource(R.string.extra_key)) }, singleLine = true,
                                    shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { extras.removeAt(i) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.extra_remove)) }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = row.value, onValueChange = { row.value = it },
                                    label = { Text(stringResource(R.string.extra_value)) }, singleLine = true,
                                    shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(onClick = { row.type = ExtraType.entries[(row.type.ordinal + 1) % ExtraType.entries.size] }) {
                                    Text(row.type.name.lowercase())
                                }
                            }
                        }
                    }
                    item {
                        TextButton(onClick = { extras.add(ExtraRow("", "", ExtraType.STRING)) }) {
                            Icon(Icons.Rounded.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.extra_add))
                        }
                    }
                }
            }
            if (mode != EditorMode.LINK && target == IntentTarget.ACTIVITY) {
                item {
                    SwitchRow(
                        title = stringResource(R.string.new_task),
                        subtitle = stringResource(R.string.new_task_sub),
                        checked = newTask, onCheckedChange = { newTask = it },
                    )
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(R.string.intent_preview), style = MaterialTheme.typography.titleSmall)
                    Text(
                        preview, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                        color = if (built.isSuccess) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            val ok = IntentRunner.run(context, spec()) { testMessage = it }
                            if (ok) testMessage = context.getString(R.string.test_sent)
                        },
                        enabled = built.isSuccess,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.intent_test))
                    }
                    OutlinedButton(onClick = { showHelp = true }) {
                        Icon(Icons.Rounded.HelpOutline, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.intent_help))
                    }
                }
                testMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = built.isSuccess,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp),
                onClick = {
                    val s = spec()
                    val ref = ActionRef.intent(s, name.trim().ifBlank { defaultLabel }, iconName, iconText)
                    onSave(if (mode == EditorMode.LINK) ref.copy(kind = ActionKind.INTENT) else ref)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.done), fontWeight = FontWeight.SemiBold) }
        }
    }

    if (showIcons) IconPickerDialog(iconName, iconText, { showIcons = false }) { i, t -> iconName = i; iconText = t }
    if (showHelp) {
        val appName = stringResource(R.string.app_name)
        FullScreenDialog(title = stringResource(R.string.tutorial_title), onDismiss = { showHelp = false }) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { intentTutorialItems(appName) }
        }
    }
}

@Composable
private fun TargetPicker(target: IntentTarget, onChange: (IntentTarget) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.field_target), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        SegmentedPills(IntentTarget.entries.map { stringResource(it.label()) }, target.ordinal, { onChange(IntentTarget.entries[it]) })
        Text(
            stringResource(
                when (target) {
                    IntentTarget.ACTIVITY -> R.string.target_activity_hint
                    IntentTarget.BROADCAST -> R.string.target_broadcast_hint
                    IntentTarget.SERVICE -> R.string.target_service_hint
                    IntentTarget.FOREGROUND_SERVICE -> R.string.target_fg_service_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: Int, hint: Int, keyboard: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(hint)) },
        singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}

@Composable
private fun Box1(modifier: Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(modifier) { content() }
}
