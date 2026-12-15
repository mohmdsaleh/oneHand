package com.appname.onehand.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.AppEntry
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.ui.components.AppSwitch
import com.appname.onehand.core.ui.components.ExpandableCard
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.PieIconCircle
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.components.groupPos
import com.appname.onehand.core.ui.picker.intentTutorialItems
import com.appname.onehand.core.ui.rememberUiDeps
import kotlinx.coroutines.delay
import com.appname.onehand.core.ui.R as UiR

private data class OemTip(val brand: String, val keys: List<String>, val text: Int)

private val oemTips = listOf(
    OemTip("Xiaomi", listOf("xiaomi", "redmi", "poco"), R.string.tip_xiaomi),
    OemTip("Samsung", listOf("samsung"), R.string.tip_samsung),
    OemTip("Huawei / Honor", listOf("huawei", "honor"), R.string.tip_huawei),
    OemTip("Oppo / Realme", listOf("oppo", "realme"), R.string.tip_oppo),
    OemTip("Vivo / iQOO", listOf("vivo", "iqoo"), R.string.tip_vivo),
    OemTip("OnePlus", listOf("oneplus"), R.string.tip_oneplus),
)

@Composable
fun ReliabilityScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val perms by viewModel.permissionState.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { android.widget.Toast.makeText(context, context.getString(it), android.widget.Toast.LENGTH_SHORT).show() }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val manufacturer = Build.MANUFACTURER.lowercase()

    ScreenList {
        item { ScreenHeader(stringResource(R.string.reliability), stringResource(R.string.reliability_sub), onBack) }

        item { SectionHeader(stringResource(R.string.section_status)) }
        item {
            GroupCard(GroupPos.FIRST) {
                val running = status.running && perms.accessibility
                StatusLine(stringResource(R.string.status_service), stringResource(if (running) R.string.status_running else R.string.status_stopped))
                if (status.running) {
                    StatusLine(stringResource(R.string.status_uptime), DateUtils.formatElapsedTime((now - status.startedAt).coerceAtLeast(0) / 1000))
                    StatusLine(
                        stringResource(R.string.status_heartbeat),
                        DateUtils.getRelativeTimeSpanString(status.lastHeartbeat, now, DateUtils.SECOND_IN_MILLIS).toString(),
                    )
                    StatusLine(stringResource(R.string.status_handles), stringResource(if (status.handlesVisible) R.string.status_visible else R.string.status_hidden))
                    status.pauseReason?.let { StatusLine(stringResource(R.string.status_paused_by), it) }
                    StatusLine(stringResource(R.string.status_recoveries), status.recoveries.toString())
                }
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.battery_status),
                subtitle = stringResource(if (perms.batteryUnrestricted) R.string.battery_ok else R.string.battery_restricted),
                icon = Icons.Rounded.BatteryAlert,
                pos = GroupPos.MIDDLE,
                trailing = if (perms.batteryUnrestricted) null else {
                    { TonalPill(stringResource(UiR.string.allow), onClick = { runCatching { context.startActivity(viewModel.batteryIntent()) } }) }
                },
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.restart_service),
                subtitle = stringResource(R.string.restart_service_sub),
                icon = Icons.Rounded.RestartAlt,
                pos = GroupPos.MIDDLE,
                trailing = { TonalPill(stringResource(R.string.restart), onClick = { viewModel.restartService() }) },
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.watchdog),
                subtitle = stringResource(R.string.watchdog_sub),
                checked = settings.watchdog,
                onCheckedChange = { v -> viewModel.edit { it.copy(watchdog = v) } },
                pos = GroupPos.LAST,
            )
        }

        item { SectionHeader(stringResource(R.string.section_autostart)) }
        oemTips.forEachIndexed { i, tip ->
            item {
                val mine = tip.keys.any { manufacturer.contains(it) }
                ExpandableCard(
                    title = tip.brand,
                    subtitle = if (mine) stringResource(R.string.your_phone) else null,
                    pos = groupPos(i, oemTips.size),
                    initiallyExpanded = mine,
                ) {
                    Text(stringResource(tip.text), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item { SectionHeader(stringResource(R.string.section_log), log.size.toString()) }
        item {
            GroupCard(GroupPos.SINGLE) {
                if (log.isEmpty()) {
                    Text(stringResource(R.string.log_empty), style = MaterialTheme.typography.bodyMedium)
                } else {
                    log.takeLast(60).reversed().forEach {
                        Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 2.dp))
                    }
                    TextButton(onClick = { viewModel.clearLog() }) { Text(stringResource(R.string.log_clear)) }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ExcludedAppsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    AppPickerScreen(
        title = stringResource(R.string.excluded_apps), subtitle = stringResource(R.string.excluded_sub),
        selected = settings.excludedApps, onBack = onBack,
        onToggle = { pkg, on -> viewModel.edit { s -> s.copy(excludedApps = if (on) s.excludedApps + pkg else s.excludedApps - pkg) } },
    )
}

/** Apps the notifications panel never shows. */
@Composable
fun NotificationExcludedScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    AppPickerScreen(
        title = stringResource(R.string.notif_excluded), subtitle = stringResource(R.string.notif_excluded_sub),
        selected = settings.notificationPrefs.excludedApps, onBack = onBack,
        onToggle = { pkg, on ->
            viewModel.edit { s ->
                val p = s.notificationPrefs
                s.copy(notificationPrefs = p.copy(excludedApps = if (on) p.excludedApps + pkg else p.excludedApps - pkg))
            }
        },
    )
}

@Composable
internal fun AppPickerScreen(title: String, subtitle: String, selected: Set<String>, onToggle: (String, Boolean) -> Unit, onBack: () -> Unit) {
    val deps = rememberUiDeps()
    var query by rememberSaveable { mutableStateOf("") }
    val apps by produceState(emptyList<AppEntry>()) { value = deps.apps().launchable().distinctBy { it.packageName } }
    val q = query.trim().lowercase()
    val filtered = apps.filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.contains(q) }
        .sortedByDescending { it.packageName in selected }

    ScreenList {
        item { ScreenHeader(title, subtitle, onBack) }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { Spacer(Modifier.height(8.dp)) }
        if (apps.isEmpty()) item { Text(stringResource(UiR.string.loading_apps), modifier = Modifier.padding(16.dp)) }
        filtered.forEachIndexed { i, app ->
            item(key = app.packageName) {
                val excluded = app.packageName in selected
                val icon = remember(app.packageName) { deps.apps().icon(app.packageName)?.let { PieIcon.Bitmap(it) } }
                GroupCard(groupPos(i, filtered.size)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.selectable(selected = excluded, role = Role.Switch) {
                            onToggle(app.packageName, !excluded)
                        },
                    ) {
                        icon?.let { PieIconCircle(it) }
                        Spacer(Modifier.padding(start = 12.dp))
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.titleSmall)
                            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        AppSwitch(checked = excluded, onCheckedChange = null)
                    }
                }
            }
        }
    }
}

@Composable
fun IntentTutorialScreen(onBack: () -> Unit) {
    val appName = stringResource(UiR.string.app_name)
    ScreenList {
        item { ScreenHeader(stringResource(R.string.tutorial_row), stringResource(R.string.tutorial_screen_sub), onBack) }
        intentTutorialItems(appName)
    }
}

private data class PermissionInfo(val name: Int, val reason: Int)

private val permissionList = listOf(
    PermissionInfo(R.string.perm_accessibility, R.string.perm_accessibility_why),
    PermissionInfo(R.string.perm_write_settings, R.string.perm_write_settings_why),
    PermissionInfo(R.string.perm_notifications, R.string.perm_notifications_why),
    PermissionInfo(R.string.perm_dnd, R.string.perm_dnd_why),
    PermissionInfo(R.string.perm_battery, R.string.perm_battery_why),
    PermissionInfo(R.string.perm_usage, R.string.perm_usage_why),
    PermissionInfo(R.string.perm_query, R.string.perm_query_why),
    PermissionInfo(R.string.perm_camera, R.string.perm_camera_why),
    PermissionInfo(R.string.perm_boot, R.string.perm_boot_why),
    PermissionInfo(R.string.perm_vibrate, R.string.perm_vibrate_why),
    PermissionInfo(R.string.perm_calls, R.string.perm_calls_why),
    PermissionInfo(R.string.perm_secure, R.string.perm_secure_why),
    PermissionInfo(R.string.perm_shizuku, R.string.perm_shizuku_why),
)

private val licenses = listOf(
    "AndroidX, Jetpack Compose, Material 3" to "Apache License 2.0 · The Android Open Source Project",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0 · JetBrains s.r.o.",
    "Dagger / Hilt" to "Apache License 2.0 · The Dagger Authors",
    "Shizuku-API" to "Apache License 2.0 · RikkaApps",
    "HiddenApiBypass" to "Apache License 2.0 · LSPosed",
    "Material Symbols / Icons" to "Apache License 2.0 · Google",
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val appName = stringResource(UiR.string.app_name)
    ScreenList {
        item { ScreenHeader(stringResource(R.string.about_title, appName), stringResource(R.string.about_version, versionName(context)), onBack) }
        item {
            SettingRow(
                title = stringResource(R.string.about_maker),
                subtitle = stringResource(R.string.about_maker_sub, appName),
                icon = Icons.Rounded.Favorite,
            )
        }
        item { SectionHeader(stringResource(R.string.section_privacy)) }
        item {
            GroupCard(GroupPos.SINGLE) {
                Row(verticalAlignment = Alignment.Top) {
                    androidx.compose.material3.Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.padding(start = 12.dp))
                    Text(stringResource(R.string.privacy_text, appName), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item { SectionHeader(stringResource(R.string.section_permissions)) }
        permissionList.forEachIndexed { i, p ->
            item {
                SettingRow(
                    title = stringResource(p.name),
                    subtitle = stringResource(p.reason, appName),
                    pos = groupPos(i, permissionList.size),
                )
            }
        }
        item { SectionHeader(stringResource(R.string.section_licenses)) }
        licenses.forEachIndexed { i, (name, license) ->
            item { SettingRow(title = name, subtitle = license, pos = groupPos(i, licenses.size)) }
        }
        item {
            Button(
                onClick = { onBack() },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) { Text(stringResource(UiR.string.done)) }
        }
    }
}


@Composable
fun DiagnosticsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val perms by viewModel.permissionState.collectAsStateWithLifecycle()
    val log by viewModel.log.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val issues = remember(settings, perms) { viewModel.diagnose(settings, perms) }
    val fixFirst = remember(issues) { com.appname.onehand.core.actions.Diagnostics.missingOverall(issues) }
    val yes = stringResource(R.string.diag_yes)
    val no = stringResource(R.string.diag_no)

    ScreenList {
        item { ScreenHeader(stringResource(R.string.diag_title), stringResource(R.string.diag_sub), onBack) }

        item { SectionHeader(stringResource(R.string.diag_permissions)) }
        val reqs = com.appname.onehand.core.actions.Requirement.entries
        reqs.forEachIndexed { i, r ->
            item(key = "req_" + r.name) {
                val ok = perms.satisfied(r)
                SettingRow(
                    title = stringResource(r.badgeRes),
                    subtitle = if (ok) yes else no + if (r in fixFirst) " · " + stringResource(R.string.diag_needed) else "",
                    pos = groupPos(i, reqs.size),
                    trailing = {
                        if (!ok) TextButton(onClick = { viewModel.request(r) }) { Text(stringResource(R.string.diag_fix)) }
                    },
                )
            }
        }

        item(key = "perf") {
            var tick by remember { mutableStateOf(0) }
            val snap = remember(tick) { com.appname.onehand.core.data.PerfStats.snapshot() }
            val bat = remember(tick) {
                val b = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
                val lv = b?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val sc = b?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (lv < 0) -1 else lv * 100 / sc
            }
            val rt = Runtime.getRuntime()
            val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
            val start = com.appname.onehand.core.data.PerfStats.startBattery
            val mins = (System.currentTimeMillis() - com.appname.onehand.core.data.PerfStats.startedAt) / 60000
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionHeader(stringResource(R.string.perf_title))
                Text(stringResource(R.string.perf_open, snap.count, snap.avgMs, snap.p95Ms, snap.maxMs), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.perf_memory, usedMb), style = MaterialTheme.typography.bodyMedium)
                if (bat >= 0 && start >= 0 && com.appname.onehand.core.data.PerfStats.startedAt > 0)
                    Text(stringResource(R.string.perf_battery, start, bat, mins), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.perf_note), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { tick++ }) { Text(stringResource(R.string.perf_refresh)) }
            }
        }

        item { SectionHeader(stringResource(R.string.diag_problems), "${issues.size}") }
        if (issues.isEmpty()) {
            item { Text(stringResource(R.string.diag_all_good), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 8.dp)) }
        }
        issues.forEachIndexed { i, issue ->
            item(key = "issue_$i") {
                val needs = issue.missing.joinToString { context.getString(it.badgeRes) }
                SettingRow(
                    title = viewModel.titleOf(issue.ref),
                    subtitle = issue.where + " · " + when {
                        issue.unsupported -> stringResource(R.string.diag_unsupported)
                        else -> needs
                    },
                    pos = groupPos(i, issues.size),
                )
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
        item {
            TonalPill(stringResource(R.string.diag_copy), onClick = {
                val sb = StringBuilder()
                sb.appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}")
                reqs.forEach { sb.appendLine("${it.name}: ${if (perms.satisfied(it)) "ok" else "MISSING"}") }
                issues.forEach { sb.appendLine("${it.where}: ${viewModel.titleOf(it.ref)} -> " + (if (it.unsupported) "unsupported" else it.missing.joinToString { m -> m.name })) }
                sb.appendLine("--- log ---")
                log.takeLast(40).forEach { sb.appendLine(it) }
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(sb.toString()))
                android.widget.Toast.makeText(context, context.getString(R.string.diag_copied), android.widget.Toast.LENGTH_SHORT).show()
            })
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
