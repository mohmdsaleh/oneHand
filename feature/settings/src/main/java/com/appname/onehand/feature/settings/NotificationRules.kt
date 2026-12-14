package com.appname.onehand.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.AppEntry
import com.appname.onehand.core.model.NotificationRule
import com.appname.onehand.core.model.RuleAction
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.groupPos
import com.appname.onehand.core.ui.rememberUiDeps

/** "Notifications of this app that contain these words: hide, pin to the top or highlight." */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationRulesScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val rules = settings.notificationPrefs.rules
    val deps = rememberUiDeps()
    val apps by produceState(emptyList<AppEntry>()) { value = deps.apps().launchable().distinctBy { it.packageName }.sortedBy { it.label.lowercase() } }
    var adding by rememberSaveable { mutableStateOf(false) }
    fun save(t: (List<NotificationRule>) -> List<NotificationRule>) =
        viewModel.edit { it.copy(notificationPrefs = it.notificationPrefs.copy(rules = t(it.notificationPrefs.rules))) }

    if (adding) RuleDialog(apps, onDismiss = { adding = false }, onSave = { r -> save { it + r }; adding = false })

    ScreenList {
        item { ScreenHeader(stringResource(R.string.notif_rules), stringResource(R.string.notif_rules_sub), onBack) }
        item {
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.padding(start = 6.dp)); Text(stringResource(R.string.notif_rule_add))
            }
        }
        if (rules.isEmpty()) item { Text(stringResource(R.string.notif_rules_empty), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        rules.forEachIndexed { i, r ->
            item(key = r.id) {
                val app = if (r.pkg.isEmpty()) stringResource(R.string.notif_rule_any_app) else apps.firstOrNull { it.packageName == r.pkg }?.label ?: r.pkg
                GroupCard(groupPos(i, rules.size)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(app, style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (r.keywords.isEmpty()) stringResource(R.string.notif_rule_all) else r.keywords.joinToString("، ").let { "\"" + it + "\"" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(stringResource(actionName(r.action)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { save { l -> l.filter { it.id != r.id } } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.notif_rule_delete)) }
                    }
                }
            }
        }
    }
}

private fun actionName(a: RuleAction) = when (a) {
    RuleAction.HIDE -> R.string.notif_rule_hide
    RuleAction.PIN -> R.string.notif_rule_pin
    RuleAction.HIGHLIGHT -> R.string.notif_rule_highlight
    RuleAction.AUTO_COPY_CODE -> R.string.notif_rule_auto_copy
    RuleAction.AUTO_REMOVE -> R.string.notif_rule_auto_remove
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleDialog(apps: List<AppEntry>, onDismiss: () -> Unit, onSave: (NotificationRule) -> Unit) {
    var pkg by rememberSaveable { mutableStateOf("") }
    var keywords by rememberSaveable { mutableStateOf("") }
    var action by rememberSaveable { mutableStateOf(RuleAction.HIDE) }
    var fromH by rememberSaveable { mutableStateOf("") }
    var toH by rememberSaveable { mutableStateOf("") }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val words = keywords.split(',', '،', '\n').map { it.trim() }.filter { it.isNotEmpty() }
    val label = if (pkg.isEmpty()) stringResource(R.string.notif_rule_any_app) else apps.firstOrNull { it.packageName == pkg }?.label ?: pkg

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notif_rule_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (choosing) {
                    OutlinedTextField(query, { query = it }, singleLine = true, shape = CircleShape, modifier = Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.search_apps)) })
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        item { Text(stringResource(R.string.notif_rule_any_app), Modifier.fillMaxWidth().clickable { pkg = ""; choosing = false }.padding(12.dp), style = MaterialTheme.typography.titleSmall) }
                        items(apps.filter { query.isBlank() || it.label.contains(query, true) }, key = { it.packageName }) { a ->
                            Text(a.label, Modifier.fillMaxWidth().clickable { pkg = a.packageName; choosing = false }.padding(12.dp))
                        }
                    }
                } else {
                    OutlinedButton(onClick = { choosing = true }, modifier = Modifier.fillMaxWidth()) { Text(label, maxLines = 1) }
                    OutlinedTextField(
                        keywords, { keywords = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.notif_rule_words)) },
                        supportingText = { Text(stringResource(R.string.notif_rule_words_hint)) },
                    )
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(fromH, { v -> fromH = v.filter { it.isDigit() }.take(2) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.notif_rule_from)) })
                        OutlinedTextField(toH, { v -> toH = v.filter { it.isDigit() }.take(2) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.notif_rule_to)) })
                    }
                    Text(stringResource(R.string.notif_rule_hours_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleAction.entries.forEach { a ->
                            FilterChip(selected = action == a, onClick = { action = a }, label = { Text(stringResource(actionName(a))) }, shape = CircleShape)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !choosing && (pkg.isNotEmpty() || words.isNotEmpty()),
                onClick = { onSave(NotificationRule(
                    id = java.util.UUID.randomUUID().toString(), pkg = pkg, keywords = words, action = action,
                    fromHour = fromH.toIntOrNull()?.takeIf { it in 0..23 && toH.toIntOrNull() in 0..23 } ?: -1,
                    toHour = toH.toIntOrNull()?.takeIf { it in 0..23 && fromH.toIntOrNull() in 0..23 } ?: -1,
                )) },
            ) { Text(stringResource(R.string.notif_rule_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reset_all_cancel)) } },
    )
}
