@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.appname.onehand.core.overlay

import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.appname.onehand.core.model.NotifSwipeAction
import com.appname.onehand.core.model.NotifSwipe
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import com.appname.onehand.core.model.NotifInfo
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.InstalledApps
import com.appname.onehand.core.actions.NotifEntry
import com.appname.onehand.core.actions.NotificationBridge
import com.appname.onehand.core.model.Extracted
import com.appname.onehand.core.model.NotifDensity
import com.appname.onehand.core.model.NotifGroup
import com.appname.onehand.core.model.NotificationExtract
import com.appname.onehand.core.model.NotificationRules
import com.appname.onehand.core.model.NotificationSearch
import com.appname.onehand.core.model.NotificationShare
import com.appname.onehand.core.model.RuleAction
import com.appname.onehand.core.model.NotificationGrouping
import com.appname.onehand.core.model.NotificationText

/**
 * Every active notification, grouped by app (or one flat list), each with its app icon, its sender picture,
 * its own buttons and a reply field. Long-press selects several to copy, share, dismiss or press a shared
 * button on all of them. Search and filters narrow the list; a history keeps removed notifications for a while.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationsPanel(apps: InstalledApps, onGrant: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs by NotificationPrefsBridge.prefs.collectAsStateWithLifecycle()
    val allEntries by NotificationBridge.items.collectAsStateWithLifecycle()
    val removed by NotificationBridge.history.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var conversationsOnly by remember { mutableStateOf(false) }
    val appFilter = remember { mutableStateListOf<String>() }
    var expandAll by remember { mutableStateOf(prefs.density == NotifDensity.EXPANDED || prefs.density == NotifDensity.VERY_EXPANDED) }
    var showOngoing by remember { mutableStateOf(prefs.showOngoingByDefault) }
    val expandedOverride = remember { mutableStateMapOf<String, Boolean>() }
    val ui = remember { context.getSharedPreferences("notif_ui", android.content.Context.MODE_PRIVATE) }
    val collapsedApps = remember {
        mutableStateMapOf<String, Boolean>().also { m ->
            ui.getStringSet("folds", emptySet()).orEmpty().forEach { e -> val i = e.lastIndexOf('|'); if (i > 0) m[e.substring(0, i)] = e.substring(i + 1) == "1" }
        }
    }
    fun saveFolds() = ui.edit().putStringSet("folds", collapsedApps.map { (k, v) -> k + "|" + (if (v) "1" else "0") }.toSet()).apply()
    var tipSeen by remember { mutableStateOf(ui.getBoolean("tip_seen", false)) }
    val floating = LocalInFloating.current
    val selected = remember { mutableStateListOf<String>() }

    val visible = remember(allEntries, prefs.excludedApps) { allEntries.filter { prefs.visible(it.info.pkg) } }
    val byKey = remember(visible) { visible.associateBy { it.info.key } }
    val shown = remember(visible, prefs.rules, query, appFilter.toList(), conversationsOnly, showOngoing) {
        val ruled = NotificationRules.apply(visible.map { it.info }, prefs.rules)
        ruled.filter { (showOngoing || !it.ongoing) && NotificationSearch.matches(it, query, appFilter.toSet(), conversationsOnly) }
    }
    val groups = remember(shown, prefs.groupByApp) {
        if (prefs.groupByApp) NotificationGrouping.byApp(shown, hideOngoing = false)
        else listOf(NotifGroup("", "", shown.sortedByDescending { it.timeMs }))
    }
    val appsPresent = remember(visible) { visible.map { it.info.pkg to it.info.appName }.distinct() }
    val total = shown.size
    // Drop selections of notifications that are gone.
    selected.removeAll { it !in byKey }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val veryBig = prefs.density == NotifDensity.VERY_EXPANDED
    val scale = prefs.fontScalePercent / 100f * (if (veryBig) 1.15f else 1f)

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * scale),
    ) {
    Column(if (floating) Modifier.fillMaxSize() else Modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val listMod = if (floating) Modifier.weight(1f) else Modifier.heightIn(max = 520.dp)
        val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // In a floating window the frame already shows the title: only the count is added here.
            Text(
                if (floating) (if (total > 0 && tab == 0) "$total" else "") else stringResource(R.string.panel_notifications) + if (total > 0 && tab == 0) "  $total" else "",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (NotificationBridge.connected && tab == 0) {
                val filtersOn = query.isNotBlank() || conversationsOnly || appFilter.isNotEmpty()
                MiniIcon(Icons.Rounded.Search, stringResource(R.string.panel_filters), active = searching || filtersOn, dot = filtersOn && !searching) { searching = !searching }
                if (total > 0) MiniIcon(if (expandAll) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(if (expandAll) R.string.panel_collapse_all else R.string.panel_expand_all)) {
                    expandAll = !expandAll; expandedOverride.clear()
                }
                if (total > 0 && prefs.groupByApp && groups.size > 1) {
                    val allFolded = groups.all { collapsedApps[it.pkg] ?: prefs.foldGroupsByDefault }
                    MiniIcon(if (allFolded) Icons.Rounded.UnfoldMore else Icons.Rounded.UnfoldLess, stringResource(if (allFolded) R.string.panel_expand_groups else R.string.panel_collapse_groups)) {
                        groups.forEach { collapsedApps[it.pkg] = !allFolded }; saveFolds()
                    }
                }
            }
            MiniIcon(Icons.Rounded.Close, stringResource(R.string.panel_close), onClick = onClose)
        }
        }
        if (!prefs.toolbarBottom) header()
        if (!NotificationBridge.connected) {
            Text(stringResource(R.string.panel_needs_notifications))
            TextButton(onClick = onGrant) { Text(stringResource(R.string.panel_allow)) }
            if (prefs.toolbarBottom) header()
            return@Column
        }
        if (!tipSeen && tab == 0 && total > 0) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Row(Modifier.padding(start = 10.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.panel_tip), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { tipSeen = true; ui.edit().putBoolean("tip_seen", true).apply() }) { Text(stringResource(R.string.panel_tip_ok)) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text(stringResource(R.string.panel_tab_active)) }, shape = CircleShape)
            FilterChip(selected = tab == 2, onClick = { tab = 2; selected.clear() }, label = { Text(stringResource(R.string.panel_tab_summary)) }, shape = CircleShape)
            val remCount by NotificationReminders.pending.collectAsState()
            FilterChip(selected = tab == 3, onClick = { tab = 3; selected.clear() }, label = { Text(stringResource(R.string.panel_tab_reminders) + if (remCount.isNotEmpty()) "  ${remCount.size}" else "") }, shape = CircleShape)
            if (prefs.historyMinutes > 0) FilterChip(
                selected = tab == 1, onClick = { tab = 1; selected.clear() },
                label = { Text(stringResource(R.string.panel_tab_history) + if (removed.isNotEmpty()) "  ${removed.size}" else "") }, shape = CircleShape,
            )
        }

        if (tab == 1) {
            HistoryList(removed, apps, prefs, context, listMod)
            if (prefs.toolbarBottom) header()
            return@Column
        }
        if (tab == 3) {
            RemindersList(apps, listMod)
            if (prefs.toolbarBottom) header()
            return@Column
        }
        if (tab == 2) {
            SummaryList(visible.map { it.info } , removed.map { it.entry.info }, apps, prefs, listMod)
            if (prefs.toolbarBottom) header()
            return@Column
        }

        if (searching) {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
                placeholder = { Text(stringResource(R.string.panel_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_close)) } },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = conversationsOnly, onClick = { conversationsOnly = !conversationsOnly }, label = { Text(stringResource(R.string.panel_filter_chats)) }, shape = CircleShape)
                FilterChip(selected = showOngoing, onClick = { showOngoing = !showOngoing }, label = { Text(stringResource(R.string.panel_filter_ongoing)) }, shape = CircleShape)
                // Apps are icons only: the icon says which app it is, and it leaves room for many.
                if (appsPresent.size > 1) FilterChip(selected = appFilter.isEmpty(), onClick = { appFilter.clear() }, label = { Text(stringResource(R.string.panel_filter_all_apps)) })
                if (appsPresent.size > 1) appsPresent.forEach { (pkg, name) ->
                    AppFilterIcon(apps.icon(pkg), name, pkg in appFilter) { if (pkg in appFilter) appFilter.remove(pkg) else appFilter.add(pkg) }
                }
            }
        }

        if (selected.isNotEmpty()) {
            SelectionBar(
                selected = selected.mapNotNull { byKey[it] },
                visibleCount = shown.size,
                onSelectAll = { selected.clear(); selected.addAll(shown.map { it.key }) },
                onClear = { selected.clear() },
                prefs = prefs,
            )
        } else if (total > 0) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AssistChip(onClick = { NotificationBridge.dismissKeys(shown.map { it.key }) }, label = { Text(stringResource(R.string.panel_clear_all)) }, shape = CircleShape)
                val ongoingHidden = if (showOngoing) 0 else visible.count { it.info.ongoing }
                if (ongoingHidden > 0) AssistChip(onClick = { showOngoing = true }, label = { Text(stringResource(R.string.panel_ongoing_n, ongoingHidden)) })
                // One app on screen: the buttons all of its notifications share (Mark as read …) work on every one of them at once.
                val oneApp = shown.map { it.pkg }.distinct().size == 1
                if (oneApp) {
                    val entries = shown.mapNotNull { byKey[it.key] }
                    val shared = entries.map { e -> e.actions.filter { !it.isReply }.map { it.title.trim() }.distinctBy { it.lowercase() } }
                        .let { lists -> lists.firstOrNull().orEmpty().filter { t -> lists.all { l -> l.any { it.equals(t, ignoreCase = true) } } } }
                    shared.forEach { title ->
                        AssistChip(
                            onClick = { NotificationBridge.runAction(context, entries.map { it.info.key }, title.lowercase()) },
                            label = { Text("$title (${entries.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
                Text(stringResource(R.string.panel_select_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterVertically))
            }
        }

        if (groups.all { it.items.isEmpty() }) {
            Text(stringResource(R.string.panel_no_notifications), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
        } else {
            LazyColumn(listMod, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                groups.forEach { g ->
                    val folded = prefs.groupByApp && (collapsedApps[g.pkg] ?: prefs.foldGroupsByDefault)
                    if (prefs.groupByApp) item(key = "h_" + g.pkg) {
                        GroupHeader(if (prefs.showAppIcons) apps.icon(g.pkg) else null, g, folded, { collapsedApps[g.pkg] = !folded; saveFolds() }, { NotificationBridge.dismissApp(g.pkg) },
                            onSelectApp = { val keys = g.items.map { it.key }; if (keys.all { it in selected }) selected.removeAll(keys.toSet()) else keys.filter { it !in selected }.forEach { selected.add(it) } })
                    }
                    if (!folded) {
                        val ordered = if (prefs.newestFirst) g.items else g.items.asReversed()
                        val card: @Composable (NotifInfo) -> Unit = { info ->
                            val entry = byKey[info.key]
                            if (entry != null) {
                                val expanded = expandedOverride[info.key] ?: expandAll
                                NotificationCard(
                                    entry = entry,
                                    appIcon = if (prefs.showAppIcons) apps.icon(info.pkg) else null,
                                    prefs = prefs,
                                    expanded = expanded,
                                    selected = info.key in selected,
                                    selecting = selected.isNotEmpty(),
                                    highlighted = RuleAction.HIGHLIGHT in NotificationRules.actionsFor(prefs.rules, info),
                                    onSelect = { if (info.key in selected) selected.remove(info.key) else selected.add(info.key) },
                                    onToggle = { expandedOverride[info.key] = !expanded },
                                    showAppName = !prefs.groupByApp,
                                )
                            }
                        }
                        if (prefs.groupByApp) {
                            items(ordered, key = { it.key }) { info -> card(info) }
                        } else {
                            // One flat list: Today / Yesterday / Earlier headings.
                            var lastDay = -1
                            ordered.forEach { info ->
                                val d = dayBucket(info.timeMs)
                                if (d != lastDay) {
                                    lastDay = d
                                    item(key = "day_$d") {
                                        Text(
                                            stringResource(when (d) { 0 -> R.string.panel_today; 1 -> R.string.panel_yesterday; else -> R.string.panel_earlier }),
                                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 3.dp),
                                        )
                                    }
                                }
                                item(key = info.key) { card(info) }
                            }
                        }
                    }
                }
            }
        }
        if (prefs.toolbarBottom) header()
    }
    }
}

/** 0 = today, 1 = yesterday, 2 = earlier. */
private fun dayBucket(timeMs: Long): Int {
    if (timeMs <= 0) return 0
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0); cal.set(java.util.Calendar.MINUTE, 0); cal.set(java.util.Calendar.SECOND, 0); cal.set(java.util.Calendar.MILLISECOND, 0)
    val today = cal.timeInMillis
    return when {
        timeMs >= today -> 0
        timeMs >= today - 24L * 3600_000L -> 1
        else -> 2
    }
}

/** What came in during the last hour: a count per app, newest title first. */
@Composable
private fun SummaryList(active: List<NotifInfo>, removed: List<NotifInfo>, apps: InstalledApps, prefs: com.appname.onehand.core.model.NotificationPrefs, modifier: Modifier) {
    val since = System.currentTimeMillis() - 3600_000L
    val all = (active + removed).filter { prefs.visible(it.pkg) && it.timeMs >= since && !it.ongoing }.distinctBy { it.key + it.timeMs }
    Text(stringResource(R.string.panel_summary_note, all.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (all.isEmpty()) {
        Text(stringResource(R.string.panel_no_notifications), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
        return
    }
    val byApp = all.groupBy { it.pkg }.entries.sortedByDescending { e -> e.value.size }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items(byApp.toList(), key = { it.key }) { (pkg, list) ->
            val latest = list.maxByOrNull { it.timeMs }!!
            Surface(shape = RoundedCornerShape(prefs.cornerDp.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(if (prefs.showAppIcons) apps.icon(pkg) else null, 30)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(latest.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(latest.title, NotificationText.collapsed(latest)).filter { it.isNotBlank() }.joinToString(" — "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${list.size}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** Bar shown while notifications are selected: copy, share, dismiss and any button the selection has in common. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(
    selected: List<NotifEntry>, visibleCount: Int, onSelectAll: () -> Unit, onClear: () -> Unit,
    prefs: com.appname.onehand.core.model.NotificationPrefs,
) {
    val context = LocalContext.current
    val infos = selected.map { it.info }
    val keys = selected.map { it.info.key }
    // Button titles and how many of the selected notifications have each.
    val common = remember(selected) {
        selected.flatMap { e -> e.actions.filter { !it.isReply }.map { it.title.trim().lowercase() to it.title.trim() }.distinctBy { it.first } }
            .groupBy { it.first }.map { (k, v) -> Triple(k, v.first().second, v.size) }.sortedByDescending { it.third }
    }
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.panel_selected, selected.size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (selected.size < visibleCount) TextButton(onClick = onSelectAll) { Text(stringResource(R.string.panel_select_all)) }
                IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_clear_selection)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                AssistChip(onClick = { copyText(context, NotificationShare.bulkText(infos)) }, label = { Text(stringResource(R.string.panel_copy)) },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(14.dp)) }, shape = CircleShape)
                AssistChip(onClick = { shareText(context, "", NotificationShare.bulkText(infos), prefs.shareTargetPackage) }, label = { Text(stringResource(R.string.panel_share)) },
                    leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(14.dp)) }, shape = CircleShape)
                if (selected.any { it.info.clearable }) AssistChip(
                    onClick = { NotificationBridge.dismissKeys(keys); onClear() }, label = { Text(stringResource(R.string.panel_remove)) },
                    leadingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(14.dp)) }, shape = CircleShape,
                )
                common.forEach { (k, title, count) ->
                    AssistChip(
                        onClick = { NotificationBridge.runAction(context, keys, k) },
                        label = { Text(if (count == selected.size) title else "$title ($count/${selected.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = CircleShape,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryList(
    removed: List<NotificationBridge.Removed>, apps: InstalledApps,
    prefs: com.appname.onehand.core.model.NotificationPrefs, context: android.content.Context, listModifier: Modifier,
) {
    var hq by remember { mutableStateOf("") }
    val list = removed.filter { prefs.visible(it.entry.info.pkg) && (hq.isBlank() || NotificationSearch.matches(it.entry.info, hq, emptySet(), false)) }
    Text(stringResource(R.string.panel_history_note, minutesLabel(prefs.historyMinutes)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (removed.isNotEmpty()) OutlinedTextField(
        hq, { hq = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
        placeholder = { Text(stringResource(R.string.panel_search_hint)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
    )
    if (list.isEmpty()) {
        Text(stringResource(R.string.panel_history_empty), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
        return
    }
    AssistChip(onClick = { NotificationBridge.clearHistory() }, label = { Text(stringResource(R.string.panel_history_clear)) }, shape = CircleShape)
    LazyColumn(listModifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items(list, key = { it.entry.info.key + it.removedAt }) { r ->
            val n = r.entry.info
            val plain = remember(n) { NotificationShare.plainText(n) }
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        AppIcon(if (prefs.showAppIcons) apps.icon(n.pkg) else null, 36)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                n.appName + " · " + DateUtils.getRelativeTimeSpanString(r.removedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                            )
                            if (n.title.isNotBlank()) Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(NotificationText.expanded(n).ifBlank { NotificationText.collapsed(n) }, style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { NotificationBridge.removeFromHistory(n.key) }) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_remove)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        AssistChip(onClick = { copyText(context, plain) }, label = { Text(stringResource(R.string.panel_copy)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(14.dp)) }, shape = CircleShape)
                        AssistChip(onClick = { shareText(context, n.appName, plain, prefs.shareTargetPackage) }, label = { Text(stringResource(R.string.panel_share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(14.dp)) }, shape = CircleShape)
                        if (prefs.showExtracted) ExtractedChips(NotificationExtract.extract(n), context)
                    }
                }
            }
        }
    }
}

/** Copy a code, open a link, call a number: found in the text, Arabic or English. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtractedChips(x: Extracted, context: android.content.Context) {
    x.codes.forEach { c ->
        AssistChip(onClick = { copyText(context, c) }, label = { Text(stringResource(R.string.panel_copy_code, c)) },
            leadingIcon = { Icon(Icons.Rounded.Pin, null, Modifier.size(14.dp)) }, shape = CircleShape)
    }
    x.links.forEach { l ->
        AssistChip(onClick = { openLink(context, l) }, label = { Text(l.removePrefix("https://").removePrefix("http://").take(28), maxLines = 1) },
            leadingIcon = { Icon(Icons.Rounded.Link, null, Modifier.size(14.dp)) }, shape = CircleShape)
    }
    x.phones.forEach { ph ->
        AssistChip(onClick = { dial(context, ph) }, label = { Text(ph, maxLines = 1) },
            leadingIcon = { Icon(Icons.Rounded.Call, null, Modifier.size(14.dp)) }, shape = CircleShape)
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun GroupHeader(icon: ImageBitmap?, g: NotifGroup, folded: Boolean, onFold: () -> Unit, onClear: () -> Unit, onSelectApp: () -> Unit) {
    Row(Modifier.fillMaxWidth().combinedClickable(onClick = onFold, onLongClick = onSelectApp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(icon, 24)
        Spacer(Modifier.width(8.dp))
        Text(g.appName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${g.items.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MiniIcon(Icons.Rounded.SelectAll, stringResource(R.string.panel_select_app), onClick = onSelectApp)
        Icon(if (folded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess, stringResource(if (folded) R.string.panel_expand else R.string.panel_collapse), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_clear_app)) }
    }
}

@Composable
private fun AppIcon(icon: ImageBitmap?, size: Int) {
    if (icon != null) {
        Image(icon, null, Modifier.size(size.dp).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(Modifier.size(size.dp).clip(CircleShape).let { it })
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NotificationCard(
    entry: NotifEntry, appIcon: ImageBitmap?, prefs: com.appname.onehand.core.model.NotificationPrefs, expanded: Boolean,
    selected: Boolean, selecting: Boolean, highlighted: Boolean, onSelect: () -> Unit, onToggle: () -> Unit, showAppName: Boolean,
) {
    val context = LocalContext.current
    val n = entry.info
    var replying by remember { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf("") }
    val canExpand = NotificationText.canExpand(n)
    val count = NotificationText.messageCount(n)
    var showExtras by remember { mutableStateOf(false) }
    val extracted = remember(n, prefs.showExtracted) { if (prefs.showExtracted) NotificationExtract.extract(n) else Extracted(emptyList(), emptyList(), emptyList()) }
    val plain = remember(n) { com.appname.onehand.core.model.NotificationShare.plainText(n) }
    var reminding by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { NotificationReminders.load(context) }
    val pendingAll by NotificationReminders.pending.collectAsState()
    val pendingHere = pendingAll[n.key]
    val clock by androidx.compose.runtime.produceState(System.currentTimeMillis(), pendingHere) {
        while (pendingHere != null) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(15_000) }
    }
    val forceScope = androidx.compose.runtime.rememberCoroutineScope()
    fun removeHard() {
        forceScope.launch {
            val msg = when (NotificationBridge.forceRemove(context, n)) {
                NotificationBridge.RemoveResult.REMOVED -> R.string.panel_force_removed
                NotificationBridge.RemoveResult.SILENCED -> R.string.panel_force_silenced
                NotificationBridge.RemoveResult.HIDDEN -> R.string.panel_force_hidden
            }
            android.widget.Toast.makeText(context, context.getString(msg), android.widget.Toast.LENGTH_LONG).show()
        }
    }
    var customMinutes by remember { mutableStateOf("") }
    val doneFmt = stringResource(R.string.panel_remind_done, 0)
    val blocked = stringResource(R.string.panel_remind_blocked)
    var repeatMin by remember { mutableStateOf(0) }
    var atTime by remember { mutableStateOf(false) }
    fun remind(minutes: Int) {
        val ok = NotificationReminders.schedule(context, n.key, n.pkg, n.title.ifBlank { n.appName }, plain.ifBlank { n.text }, minutes, repeatMin)
        android.widget.Toast.makeText(context, if (ok) doneFmt.replace("0", minutes.toString()) else blocked, android.widget.Toast.LENGTH_SHORT).show()
    }
    fun remindAt(at: Long) {
        val ok = NotificationReminders.scheduleAt(context, n.key, n.pkg, n.title.ifBlank { n.appName }, plain.ifBlank { n.text }, at, repeatMin)
        val left = com.appname.onehand.core.model.ReminderTime.minutesLeft(at, System.currentTimeMillis())
        android.widget.Toast.makeText(context, if (ok) doneFmt.replace("0", left.toString()) else blocked, android.widget.Toast.LENGTH_SHORT).show()
    }

    val ultra = prefs.ultraCompact && !expanded
    val compact = (prefs.density == NotifDensity.COMPACT || prefs.ultraCompact) && !expanded
    var menuOpen by remember { mutableStateOf(false) }
    fun tap() = when (prefs.tapAction) {
        com.appname.onehand.core.model.NotifTapAction.OPEN_APP -> launchPending(context, entry.contentIntent, n.pkg)
        com.appname.onehand.core.model.NotifTapAction.EXPAND -> if (canExpand) onToggle() else launchPending(context, entry.contentIntent, n.pkg)
        com.appname.onehand.core.model.NotifTapAction.SELECT -> onSelect()
    }
    val toolsOn = (prefs.showCopy || prefs.showShare || prefs.showRemind) && !selecting
    val big = prefs.density == NotifDensity.VERY_EXPANDED
    val cardColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        highlighted -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val shape = RoundedCornerShape(prefs.cornerDp.dp)
    val flat = prefs.cardStyle == com.appname.onehand.core.model.NotifCardStyle.FLAT
    val outlined = prefs.cardStyle == com.appname.onehand.core.model.NotifCardStyle.OUTLINED
    var dragX by remember { mutableStateOf(0f) }
    val swipeable = prefs.swipeToDismiss && !selecting
    var cardW by remember { mutableStateOf(0) }
    val readAction = entry.actions.firstOrNull { a -> !a.isReply && a.title.lowercase().let { "read" in it || "مقروء" in it } }
    Box(Modifier.fillMaxWidth().onSizeChanged { cardW = it.width }) {
    // What lifting the finger now would do, shown behind the card while it moves.
    if (swipeable && dragX != 0f && cardW > 0) {
        val frac = kotlin.math.abs(dragX) / cardW
        val act = NotifSwipe.effective(NotifSwipe.pick(prefs, dragX > 0, frac), readAction != null, n.clearable)
        val armed = frac > NotifSwipe.ARM && act != NotifSwipeAction.NONE
        val cs = MaterialTheme.colorScheme
        val bg = when (act) {
            NotifSwipeAction.REMOVE -> cs.errorContainer
            NotifSwipeAction.READ -> cs.primaryContainer
            NotifSwipeAction.SNOOZE -> cs.tertiaryContainer
            NotifSwipeAction.COPY -> cs.secondaryContainer
            NotifSwipeAction.OPEN -> cs.surfaceContainerHighest
            NotifSwipeAction.NONE -> cs.surfaceContainer
        }
        val fg = when (act) {
            NotifSwipeAction.REMOVE -> cs.onErrorContainer
            NotifSwipeAction.READ -> cs.onPrimaryContainer
            NotifSwipeAction.SNOOZE -> cs.onTertiaryContainer
            NotifSwipeAction.COPY -> cs.onSecondaryContainer
            else -> cs.onSurface
        }
        val icon = when (act) {
            NotifSwipeAction.REMOVE -> Icons.Rounded.Delete
            NotifSwipeAction.READ -> Icons.Rounded.DoneAll
            NotifSwipeAction.SNOOZE -> Icons.Rounded.Alarm
            NotifSwipeAction.COPY -> Icons.Rounded.ContentCopy
            NotifSwipeAction.OPEN -> Icons.Rounded.Close
            NotifSwipeAction.NONE -> Icons.Rounded.Close
        }
        val label = when (act) {
            NotifSwipeAction.REMOVE -> stringResource(R.string.swipe_remove)
            NotifSwipeAction.READ -> stringResource(R.string.swipe_read)
            NotifSwipeAction.SNOOZE -> stringResource(R.string.swipe_snooze, prefs.remindPresets.firstOrNull() ?: 15)
            NotifSwipeAction.COPY -> stringResource(R.string.panel_copy)
            NotifSwipeAction.OPEN -> stringResource(R.string.swipe_open)
            NotifSwipeAction.NONE -> stringResource(R.string.swipe_nothing)
        }
        Surface(shape = shape, color = bg, modifier = Modifier.matchParentSize()) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 18.dp).graphicsLayer { alpha = if (armed) 1f else 0.55f },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (dragX > 0) Arrangement.Start else Arrangement.End,
            ) {
                if (act != NotifSwipeAction.NONE) { Icon(icon, null, tint = fg); Spacer(Modifier.width(8.dp)) }
                Text(label, color = fg, fontWeight = FontWeight.Bold, maxLines = 1)
                if (!armed && act != NotifSwipeAction.NONE) Text("  ›", color = fg)
            }
        }
    }
    Surface(
        shape = shape,
        color = if (outlined) (if (selected || highlighted) cardColor else Color.Transparent) else if (flat && !selected && !highlighted) MaterialTheme.colorScheme.surfaceContainer else cardColor,
        border = if (outlined) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = Modifier.fillMaxWidth()
            .graphicsLayer { translationX = dragX; alpha = 1f - (kotlin.math.abs(dragX) / 600f).coerceIn(0f, 0.7f) }
            .then(
                if (!swipeable) Modifier else Modifier.pointerInput(n.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val frac = kotlin.math.abs(dragX) / size.width
                            val act = NotifSwipe.effective(NotifSwipe.pick(prefs, dragX > 0, frac), readAction != null, n.clearable)
                            if (frac <= NotifSwipe.ARM || act == NotifSwipeAction.NONE) dragX = 0f
                            else when (act) {
                                NotifSwipeAction.REMOVE -> if (n.clearable) NotificationBridge.dismiss(n.key) else { removeHard(); dragX = 0f }
                                NotifSwipeAction.READ -> readAction?.let { NotificationBridge.runAction(context, listOf(n.key), it.title.trim().lowercase()) }
                                NotifSwipeAction.SNOOZE -> {
                                    val m = prefs.remindPresets.firstOrNull() ?: 15
                                    NotificationReminders.schedule(context, n.key, n.pkg, n.title.ifBlank { n.appName }, plain.ifBlank { n.text }, m)
                                    android.widget.Toast.makeText(context, doneFmt.replace("0", m.toString()), android.widget.Toast.LENGTH_SHORT).show()
                                    NotificationBridge.dismiss(n.key)
                                }
                                NotifSwipeAction.COPY -> { copyText(context, plain); dragX = 0f }
                                NotifSwipeAction.OPEN -> { launchPending(context, entry.contentIntent, n.pkg); dragX = 0f }
                                NotifSwipeAction.NONE -> dragX = 0f
                            }
                        },
                        onDragCancel = { dragX = 0f },
                    ) { change, delta -> change.consume(); dragX += delta }
                },
            ),
    ) {
        val stripe = if (prefs.appStripe) androidx.compose.ui.graphics.Color.hsv((kotlin.math.abs(n.pkg.hashCode()) % 360).toFloat(), 0.55f, 0.85f) else Color.Transparent
        val fresh = n.timeMs > 0 && System.currentTimeMillis() - n.timeMs < 120_000L
        Column(
            Modifier.drawBehind { if (stripe != Color.Transparent) drawRect(stripe, size = Size((if (fresh) 6.dp else 3.dp).toPx(), size.height)) }
                .padding(start = if (prefs.appStripe) 6.dp else 0.dp).padding(if (compact) 4.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().combinedClickable(
                    onClick = { if (selecting) onSelect() else tap() },
                    onLongClick = onSelect,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The sender's picture for chats; the app's icon otherwise.
                val avatarSize = if (compact) 28 else if (big) 44 else if (n.isConversation) 40 else 34
                val avatarBitmap = entry.avatar.takeIf { prefs.showAvatars }
                if (avatarBitmap != null) Image(avatarBitmap, null, Modifier.size(avatarSize.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else AppIcon(appIcon, avatarSize)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    val timeText = when {
                        n.timeMs <= 0 || prefs.timeFormat == com.appname.onehand.core.model.NotifTimeFormat.HIDDEN -> null
                        prefs.timeFormat == com.appname.onehand.core.model.NotifTimeFormat.CLOCK -> DateUtils.formatDateTime(context, n.timeMs, DateUtils.FORMAT_SHOW_TIME)
                        else -> DateUtils.getRelativeTimeSpanString(n.timeMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
                    }
                    val meta = listOfNotNull(n.appName.takeIf { showAppName }, n.subText.takeIf { it.isNotBlank() }).joinToString(" · ")
                    val titleSize = MaterialTheme.typography.titleMedium.fontSize * (prefs.titleScalePercent / 100f)
                    if (ultra) {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(n.title.ifBlank { n.appName }) }
                                if (prefs.showCountBadge && count > 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color(0xFFE53935))) { append(" ($count)") }
                                val t = NotificationText.collapsed(n)
                                if (t.isNotBlank()) { append("  "); append(t.replace('\n', ' ')) }
                            },
                            style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (n.title.isNotBlank()) Text(
                                n.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                                fontSize = titleSize, modifier = Modifier.weight(1f),
                                maxLines = if (expanded) 3 else 1, overflow = TextOverflow.Ellipsis,
                            ) else Spacer(Modifier.weight(1f))
                            if (prefs.showCountBadge && count > 1) Surface(
                                shape = CircleShape, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp),
                            ) {
                                Text(
                                    if (count > 99) "99+" else "$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onError, modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp), maxLines = 1,
                                )
                            }
                            if (timeText != null) Text(timeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                        }
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // Small icon buttons next to expand and close: no words, no wasted height.
                if (prefs.toolsInMenu) {
                    if ((toolsOn || (!extracted.isEmpty && !compact)) && !selecting) MiniIcon(Icons.Rounded.MoreHoriz, stringResource(R.string.panel_more), active = menuOpen) { menuOpen = !menuOpen }
                } else if (!extracted.isEmpty && !selecting && !compact) MiniIcon(Icons.Rounded.Pin, stringResource(R.string.panel_options), active = showExtras) { showExtras = !showExtras }
                if (toolsOn && !prefs.toolsInMenu) {
                    if (prefs.showCopy) MiniIcon(Icons.Rounded.ContentCopy, stringResource(R.string.panel_copy)) { copyText(context, plain) }
                    if (prefs.showShare) MiniIcon(Icons.Rounded.Share, stringResource(R.string.panel_share)) { shareText(context, n.appName, plain, prefs.shareTargetPackage) }
                    if (prefs.showRemind) MiniIcon(Icons.Rounded.Alarm, stringResource(R.string.panel_remind), active = reminding || pendingHere != null) { reminding = !reminding }
                }
                MiniIcon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(if (expanded) R.string.panel_collapse else R.string.panel_expand), onClick = onToggle)
                if (n.clearable) MiniIcon(Icons.Rounded.Close, stringResource(R.string.panel_remove)) { NotificationBridge.dismiss(n.key) }
                else MiniIcon(Icons.Rounded.Close, stringResource(R.string.panel_force_remove)) { removeHard() }
            }
            if (menuOpen && prefs.toolsInMenu && !selecting) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (prefs.showCopy) AssistChip(onClick = { copyText(context, plain); menuOpen = false }, label = { Text(stringResource(R.string.panel_copy)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null, Modifier.size(14.dp)) })
                    if (prefs.showShare) AssistChip(onClick = { shareText(context, n.appName, plain, prefs.shareTargetPackage); menuOpen = false }, label = { Text(stringResource(R.string.panel_share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(14.dp)) })
                    if (prefs.showRemind) AssistChip(onClick = { reminding = !reminding }, label = { Text(stringResource(R.string.panel_remind)) }, leadingIcon = { Icon(Icons.Rounded.Alarm, null, Modifier.size(14.dp)) })
                    if (!extracted.isEmpty) AssistChip(onClick = { showExtras = !showExtras }, label = { Text(stringResource(R.string.panel_options)) }, leadingIcon = { Icon(Icons.Rounded.Pin, null, Modifier.size(14.dp)) })
                }
            }
            // The text and the chat bubbles use the whole width of the card. Tapping the text folds or unfolds it.
            if (!ultra) Box(Modifier.fillMaxWidth().combinedClickable(
                onClick = { if (selecting) onSelect() else if (prefs.tapAction == com.appname.onehand.core.model.NotifTapAction.SELECT) onSelect() else onToggle() },
                onLongClick = onSelect,
            )) { Body(entry, expanded, if (compact) 1 else prefs.collapsedLines) }
            if (prefs.showActions && entry.actions.isNotEmpty() && !compact && !selecting) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    entry.actions.forEachIndexed { i, a ->
                        AssistChip(
                            onClick = {
                                if (a.isReply) replying = if (replying == i) null else i
                                else launchPending(context, a.intent, null)
                            },
                            label = { Text(a.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            shape = CircleShape,
                        )
                    }
                }
            }
            // Codes, links and numbers found in the text sit behind one small button instead of a long row of buttons.
            if (showExtras && !compact && !selecting && !extracted.isEmpty) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                    FlowRow(Modifier.padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { ExtractedChips(extracted, context) }
                }
            }
            if (pendingHere != null) {
                val left = com.appname.onehand.core.model.ReminderTime.minutesLeft(pendingHere.due, clock)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Alarm, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.panel_remind_left, left), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { NotificationReminders.cancel(context, n.key) }) { Text(stringResource(R.string.panel_remind_cancel)) }
                }
            }
            if (reminding) {
                Text(stringResource(R.string.panel_remind_in), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    prefs.remindPresets.forEach { m ->
                        FilterChip(selected = false, onClick = { remind(m); reminding = false }, label = { Text(minutesLabel(m)) }, shape = CircleShape)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        customMinutes, { v -> customMinutes = v.filter { it.isDigit() }.take(4) }, Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.panel_minutes)) }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    )
                    // Steps for when no keyboard is available.
                    TextButton(onClick = { customMinutes = ((customMinutes.toIntOrNull() ?: 0) - 5).coerceAtLeast(1).toString() }) { Text("−5") }
                    TextButton(onClick = { customMinutes = ((customMinutes.toIntOrNull() ?: 0) + 5).coerceAtMost(9999).toString() }) { Text("+5") }
                    TextButton(
                        onClick = { customMinutes.toIntOrNull()?.takeIf { it > 0 }?.let { remind(it); reminding = false; customMinutes = "" } },
                        enabled = customMinutes.toIntOrNull()?.let { it > 0 } == true,
                    ) { Text(stringResource(R.string.panel_remind_set)) }
                }
                FilterChip(selected = atTime, onClick = { atTime = !atTime }, label = { Text(stringResource(R.string.panel_remind_at)) }, shape = CircleShape)
                if (atTime) {
                    val is24 = android.text.format.DateFormat.is24HourFormat(context)
                    val tp = androidx.compose.material3.rememberTimePickerState(initialHour = ((java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) + 1) % 24), initialMinute = 0, is24Hour = is24)
                    androidx.compose.material3.TimeInput(tp)
                    TextButton(onClick = { remindAt(com.appname.onehand.core.model.ReminderTime.nextAt(System.currentTimeMillis(), tp.hour, tp.minute)); reminding = false; atTime = false }) {
                        Text(stringResource(R.string.panel_remind_set))
                    }
                }
                Text(stringResource(R.string.panel_repeat), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    FilterChip(selected = repeatMin == 0, onClick = { repeatMin = 0 }, label = { Text(stringResource(R.string.panel_repeat_off)) }, shape = CircleShape)
                    listOf(5, 15, 30, 60).forEach { m ->
                        FilterChip(selected = repeatMin == m, onClick = { repeatMin = m }, label = { Text(stringResource(R.string.panel_repeat_every, minutesLabel(m))) }, shape = CircleShape)
                    }
                }
                if (repeatMin > 0) Text(stringResource(R.string.panel_repeat_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            replying?.let { i ->
                val qr = com.appname.onehand.core.model.QuickReplies.forApp(prefs.quickReplies, n.pkg, n.appName)
                if (qr.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    qr.forEach { q -> AssistChip(onClick = { draft = q }, label = { Text(q, maxLines = 1) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        draft, { draft = it }, Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.panel_reply_hint)) }, maxLines = 3,
                    )
                    IconButton(
                        onClick = { if (NotificationBridge.reply(context, n.key, i, draft)) { draft = ""; replying = null } },
                        enabled = draft.isNotBlank(),
                    ) { Icon(Icons.Rounded.Send, stringResource(R.string.panel_send)) }
                }
            }
        }
    }
    }
}

/** The text of a notification: a few chat lines for conversations, the text itself for everything else. */
@Composable
private fun Body(entry: NotifEntry, expanded: Boolean, collapsedLines: Int) {
    val n = entry.info
    if (n.messages.size > 1 && expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
            NotificationText.conversation(n).forEach { m ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                        if (m.sender.isNotBlank() && (n.isGroupChat || n.messages.map { it.sender }.distinct().size > 1)) {
                            Text(m.sender, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }
                        Text(m.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        return
    }
    val text = if (expanded) (if (n.messages.size == 1) n.messages.single().text else NotificationText.expanded(n)) else NotificationText.collapsed(n)
    if (text.isNotBlank()) {
        Text(
            text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth(),
            maxLines = if (expanded) Int.MAX_VALUE else collapsedLines, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Runs a notification's PendingIntent from the overlay. Android 14+ blocks activity starts from the
 * background unless the sender opts in, so we allow it explicitly; if that still fails we open the app itself.
 */
private fun launchPending(context: android.content.Context, pi: android.app.PendingIntent?, pkg: String?) {
    val sent = pi != null && runCatching {
        val opts = if (android.os.Build.VERSION.SDK_INT >= 34) {
            android.app.ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
            ).toBundle()
        } else null
        pi!!.send(context, 0, null, null, null, null, opts)
    }.isSuccess
    if (!sent && pkg != null) {
        runCatching {
            context.packageManager.getLaunchIntentForPackage(pkg)?.let {
                context.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

@Composable
private fun minutesLabel(m: Int): String = when {
    m % 1440 == 0 && m >= 1440 -> "${m / 1440} d"
    m % 60 == 0 && m >= 60 -> "${m / 60} h"
    else -> "$m min"
}

internal fun copyText(context: android.content.Context, text: String) {
    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
    cm.setPrimaryClip(android.content.ClipData.newPlainText("notification", text))
    android.widget.Toast.makeText(context, context.getString(R.string.panel_copied), android.widget.Toast.LENGTH_SHORT).show()
}

internal fun shareText(context: android.content.Context, subject: String, text: String, targetPkg: String = "") {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, text)
    if (subject.isNotBlank()) send.putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
    val direct = targetPkg.isNotBlank() && runCatching {
        // Straight to the chosen app; if it isn't installed or refuses, fall through to the chooser.
        context.startActivity(android.content.Intent(send).setPackage(targetPkg).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!direct) runCatching {
        context.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

internal fun openLink(context: android.content.Context, url: String) {
    val u = if (url.startsWith("www.", ignoreCase = true)) "https://$url" else url
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

internal fun dial(context: android.content.Context, number: String) {
    runCatching {
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(number))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** A small round icon button (30 dp) for dense rows. [dot] marks that something behind it is switched on. */
@Composable
private fun MiniIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, active: Boolean = false, dot: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(18.dp), tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

/** An app as a filter: just its icon (the first letter when it has none). */
@Composable
private fun AppFilterIcon(icon: ImageBitmap?, name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Image(icon, name, Modifier.size(26.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        else Text(name.take(1), style = MaterialTheme.typography.labelLarge)
    }
}

/** A small pill button with little padding, used instead of the roomy Material chips. */
@Composable
private fun CompactChip(label: @Composable () -> Unit, onClick: () -> Unit, selected: Boolean = false, leadingIcon: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.height(26.dp).clip(CircleShape)
            .background(if (selected) c.secondaryContainer else Color.Transparent)
            .border(1.dp, if (selected) c.secondaryContainer else c.outlineVariant, CircleShape)
            .clickable(onClick = onClick).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (if (selected) c.onSecondaryContainer else c.onSurface),
            androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.labelMedium,
        ) {
            if (leadingIcon != null) { leadingIcon(); Spacer(Modifier.width(4.dp)) }
            label()
        }
    }
}

@Composable
private fun AssistChip(
    onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null, shape: androidx.compose.ui.graphics.Shape = CircleShape,
) = CompactChip(label, onClick, false, leadingIcon)

@Composable
private fun FilterChip(
    selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
) = CompactChip(label, onClick, selected)

/** Every reminder still to come, soonest first, with a way to move it later or cancel it. */
@Composable
private fun RemindersList(apps: InstalledApps, mod: Modifier) {
    val context = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { NotificationReminders.load(context) }
    val all by NotificationReminders.pending.collectAsState()
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(15_000) } }
    val items = all.entries.sortedBy { it.value.due }
    val fmt = remember { android.text.format.DateFormat.getTimeFormat(context) }
    Column(mod, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.isEmpty()) Text(stringResource(R.string.panel_reminders_empty), modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        items.forEach { (key, p) ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        apps.icon(p.pkg)?.let { Image(it, null, Modifier.size(22.dp)) }
                        Text(p.title.ifBlank { p.pkg }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    if (p.text.isNotBlank()) Text(p.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(R.string.panel_reminder_when, fmt.format(java.util.Date(p.due)), com.appname.onehand.core.model.ReminderTime.minutesLeft(p.due, now)) +
                            if (p.repeatMin > 0) "  ·  " + stringResource(R.string.panel_repeat_every, p.repeatMin.toString()) else "",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AssistChip(onClick = { NotificationReminders.postpone(context, key, 10) }, label = { Text("+10") })
                        AssistChip(onClick = { NotificationReminders.postpone(context, key, 60) }, label = { Text("+1h") })
                        AssistChip(onClick = { NotificationReminders.postpone(context, key, -5) }, label = { Text("−5") })
                        AssistChip(onClick = { NotificationReminders.cancel(context, key) }, label = { Text(stringResource(R.string.panel_remind_cancel)) })
                    }
                }
            }
        }
    }
}
