package com.appname.onehand.feature.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.NotificationPrefs
import com.appname.onehand.core.ui.components.ChevronIcon
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SliderRow
import com.appname.onehand.core.ui.components.SwitchRow
import kotlin.math.roundToInt

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
/** Everything about the notifications panel in one place. */
@Composable
fun NotificationSettingsScreen(onBack: () -> Unit, onExcluded: () -> Unit, onShareTarget: () -> Unit, onRules: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val p = settings.notificationPrefs
    fun edit(t: (NotificationPrefs) -> NotificationPrefs) = viewModel.edit { it.copy(notificationPrefs = t(it.notificationPrefs)) }

    ScreenList {
        item { ScreenHeader(stringResource(R.string.notif_title), stringResource(R.string.notif_sub), onBack) }

        item { SectionHeader(stringResource(R.string.notif_buttons)) }
        item { SwitchRow(stringResource(R.string.notif_copy), stringResource(R.string.notif_copy_sub), p.showCopy, { v -> edit { it.copy(showCopy = v) } }, pos = GroupPos.FIRST) }
        item { SwitchRow(stringResource(R.string.notif_share), stringResource(R.string.notif_share_sub), p.showShare, { v -> edit { it.copy(showShare = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_remind), stringResource(R.string.notif_remind_sub), p.showRemind, { v -> edit { it.copy(showRemind = v) } }, pos = GroupPos.LAST) }
        item {
            val options = listOf(1, 2, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                options.forEach { m ->
                    androidx.compose.material3.FilterChip(
                        selected = m in p.remindPresets,
                        onClick = { edit { it.copy(remindPresets = if (m in it.remindPresets) it.remindPresets - m else it.remindPresets + m) } },
                        label = { androidx.compose.material3.Text(if (m >= 60 && m % 60 == 0) "${m / 60} h" else "$m min") },
                        shape = androidx.compose.foundation.shape.CircleShape,
                    )
                }
            }
        }

        item {
            val deps = com.appname.onehand.core.ui.rememberUiDeps()
            val label by androidx.compose.runtime.produceState<String?>(null, p.shareTargetPackage) {
                value = p.shareTargetPackage.takeIf { it.isNotBlank() }?.let { pkg ->
                    runCatching { deps.apps().launchable().firstOrNull { it.packageName == pkg }?.label }.getOrNull() ?: pkg
                }
            }
            SettingRow(
                title = stringResource(R.string.notif_share_target),
                subtitle = label ?: stringResource(R.string.notif_share_ask),
                icon = Icons.Rounded.Share, pos = GroupPos.SINGLE, onClick = onShareTarget, trailing = { ChevronIcon() },
            )
        }

        item { SectionHeader(stringResource(R.string.notif_smart)) }
        item { SwitchRow(stringResource(R.string.notif_extract), stringResource(R.string.notif_extract_sub), p.showExtracted, { v -> edit { it.copy(showExtracted = v) } }, pos = GroupPos.FIRST) }
        item {
            SettingRow(
                title = stringResource(R.string.notif_rules),
                subtitle = stringResource(R.string.notif_rules_count, p.rules.size),
                icon = Icons.Rounded.Rule, pos = GroupPos.LAST, onClick = onRules, trailing = { ChevronIcon() },
            )
        }

        item { SectionHeader(stringResource(R.string.notif_history)) }
        item {
            val options = listOf(0, 15, 30, 60, 180, 720, 1440)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                options.forEach { m ->
                    androidx.compose.material3.FilterChip(
                        selected = p.historyMinutes == m,
                        onClick = { edit { it.copy(historyMinutes = m) } },
                        label = { androidx.compose.material3.Text(when { m == 0 -> stringResource(R.string.notif_history_off); m >= 60 && m % 60 == 0 -> "${m / 60} h"; else -> "$m min" }) },
                        shape = androidx.compose.foundation.shape.CircleShape,
                    )
                }
            }
        }
        item { androidx.compose.material3.Text(stringResource(R.string.notif_history_sub), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant) }

        item { SectionHeader(stringResource(R.string.notif_look)) }
        item {
            val names = listOf(R.string.notif_d_compact, R.string.notif_d_normal, R.string.notif_d_expanded, R.string.notif_d_very).map { stringResource(it) }
            com.appname.onehand.core.ui.components.SegmentedPills(names, p.density.ordinal, { i -> edit { it.copy(density = com.appname.onehand.core.model.NotifDensity.entries[i]) } })
        }
        item {
            SliderRow(
                title = stringResource(R.string.notif_font), valueLabel = "${p.fontScalePercent}%",
                value = p.fontScalePercent.toFloat(), onValueChange = { v -> edit { it.copy(fontScalePercent = (v / 5f).roundToInt() * 5) } },
                range = 80f..150f, pos = GroupPos.FIRST,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.notif_lines), valueLabel = p.collapsedLines.toString(),
                value = p.collapsedLines.toFloat(), onValueChange = { v -> edit { it.copy(collapsedLines = v.roundToInt()) } },
                range = 1f..6f, steps = 4, pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.notif_title_size), valueLabel = "${p.titleScalePercent}%",
                value = p.titleScalePercent.toFloat(), onValueChange = { v -> edit { it.copy(titleScalePercent = (v / 5f).roundToInt() * 5) } },
                range = 80f..160f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.notif_corner), valueLabel = "${p.cornerDp}dp",
                value = p.cornerDp.toFloat(), onValueChange = { v -> edit { it.copy(cornerDp = v.roundToInt()) } },
                range = 4f..32f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            com.appname.onehand.core.ui.components.GroupCard(GroupPos.MIDDLE) {
                val styles = listOf(R.string.notif_style_filled, R.string.notif_style_outlined, R.string.notif_style_flat).map { stringResource(it) }
                androidx.compose.material3.Text(stringResource(R.string.notif_style), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = androidx.compose.ui.Modifier.padding(bottom = 8.dp))
                com.appname.onehand.core.ui.components.SegmentedPills(styles, p.cardStyle.ordinal, { i -> edit { it.copy(cardStyle = com.appname.onehand.core.model.NotifCardStyle.entries[i]) } })
            }
        }
        item { SwitchRow(stringResource(R.string.notif_count_badge), stringResource(R.string.notif_count_badge_sub), p.showCountBadge, { v -> edit { it.copy(showCountBadge = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_avatars), stringResource(R.string.notif_avatars_sub), p.showAvatars, { v -> edit { it.copy(showAvatars = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_app_icons), null, p.showAppIcons, { v -> edit { it.copy(showAppIcons = v) } }, pos = GroupPos.LAST) }

        item {
            com.appname.onehand.core.ui.components.GroupCard(GroupPos.FIRST) {
                val modifier = androidx.compose.ui.Modifier.padding(bottom = 8.dp)
                androidx.compose.material3.Text(stringResource(R.string.notif_time), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = modifier)
                com.appname.onehand.core.ui.components.SegmentedPills(
                    listOf(R.string.notif_time_relative, R.string.notif_time_clock, R.string.notif_time_hidden).map { stringResource(it) },
                    p.timeFormat.ordinal, { i -> edit { it.copy(timeFormat = com.appname.onehand.core.model.NotifTimeFormat.entries[i]) } },
                )
            }
        }
        item {
            com.appname.onehand.core.ui.components.GroupCard(GroupPos.MIDDLE) {
                val modifier = androidx.compose.ui.Modifier.padding(bottom = 8.dp)
                androidx.compose.material3.Text(stringResource(R.string.notif_tap), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = modifier)
                com.appname.onehand.core.ui.components.SegmentedPills(
                    listOf(R.string.notif_tap_open, R.string.notif_tap_expand, R.string.notif_tap_select).map { stringResource(it) },
                    p.tapAction.ordinal, { i -> edit { it.copy(tapAction = com.appname.onehand.core.model.NotifTapAction.entries[i]) } },
                )
            }
        }
        item {
            com.appname.onehand.core.ui.components.GroupCard(GroupPos.MIDDLE) {
                val modifier = androidx.compose.ui.Modifier.padding(bottom = 8.dp)
                androidx.compose.material3.Text(stringResource(R.string.notif_width), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = modifier)
                com.appname.onehand.core.ui.components.SegmentedPills(
                    listOf(R.string.notif_width_narrow, R.string.notif_width_normal, R.string.notif_width_wide).map { stringResource(it) },
                    p.panelWidth.ordinal, { i -> edit { it.copy(panelWidth = com.appname.onehand.core.model.NotifPanelWidth.entries[i]) } },
                )
                androidx.compose.material3.Text(stringResource(R.string.notif_width_sub), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = androidx.compose.ui.Modifier.padding(top = 6.dp))
            }
        }
        item { SwitchRow(stringResource(R.string.notif_swipe), stringResource(R.string.notif_swipe_sub), p.swipeToDismiss, { v -> edit { it.copy(swipeToDismiss = v) } }, pos = GroupPos.MIDDLE) }
        item {
            com.appname.onehand.core.ui.components.GroupCard(GroupPos.MIDDLE) {
                androidx.compose.material3.Text(stringResource(R.string.notif_swipe_actions), style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                androidx.compose.material3.Text(stringResource(R.string.notif_swipe_actions_sub), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, modifier = androidx.compose.ui.Modifier.padding(bottom = 6.dp))
                SwipePicker(R.string.swipe_slot_right, p.swipeRight, false) { v -> edit { it.copy(swipeRight = v) } }
                SwipePicker(R.string.swipe_slot_long_right, p.swipeLongRight, true) { v -> edit { it.copy(swipeLongRight = v) } }
                SwipePicker(R.string.swipe_slot_left, p.swipeLeft, false) { v -> edit { it.copy(swipeLeft = v) } }
                SwipePicker(R.string.swipe_slot_long_left, p.swipeLongLeft, true) { v -> edit { it.copy(swipeLongLeft = v) } }
            }
        }
        item { SwitchRow(stringResource(R.string.notif_show_actions), stringResource(R.string.notif_show_actions_sub), p.showActions, { v -> edit { it.copy(showActions = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_keep_open), stringResource(R.string.notif_keep_open_sub), p.keepOpen, { v -> edit { it.copy(keepOpen = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_tools_menu), stringResource(R.string.notif_tools_menu_sub), p.toolsInMenu, { v -> edit { it.copy(toolsInMenu = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_stripe), stringResource(R.string.notif_stripe_sub), p.appStripe, { v -> edit { it.copy(appStripe = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_toolbar_bottom), stringResource(R.string.notif_toolbar_bottom_sub), p.toolbarBottom, { v -> edit { it.copy(toolbarBottom = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_ultra), stringResource(R.string.notif_ultra_sub), p.ultraCompact, { v -> edit { it.copy(ultraCompact = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_dock), stringResource(R.string.notif_dock_sub), p.dockSide, { v -> edit { it.copy(dockSide = v) } }, pos = GroupPos.MIDDLE) }
        item {
            androidx.compose.material3.OutlinedButton(onClick = { viewModel.allowSensitive() }, modifier = androidx.compose.ui.Modifier.fillMaxWidth()) {
                androidx.compose.material3.Text(stringResource(R.string.notif_sens))
            }
            androidx.compose.material3.Text(stringResource(R.string.notif_sens_sub), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { SwitchRow(stringResource(R.string.notif_sys), stringResource(R.string.notif_sys_sub), p.removeSystemNotices, { v -> edit { it.copy(removeSystemNotices = v) }; if (v) viewModel.silenceSystemNotices(true) }, pos = GroupPos.MIDDLE) }
        item {
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { viewModel.silenceSystemNotices(true) }) { androidx.compose.material3.Text(stringResource(R.string.notif_sys_hide)) }
                androidx.compose.material3.OutlinedButton(onClick = { viewModel.silenceSystemNotices(false) }) { androidx.compose.material3.Text(stringResource(R.string.notif_sys_restore)) }
            }
        }
        item {
            val state = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(p.quickReplies.joinToString(", ")) }
            androidx.compose.material3.OutlinedTextField(
                state.value, { v -> state.value = v; edit { it.copy(quickReplies = v.split(',', '،').map { r -> r.trim() }.filter { r -> r.isNotEmpty() }) } },
                Modifier.padding(top = 2.dp).fillMaxWidth(),
                label = { androidx.compose.material3.Text(stringResource(R.string.notif_quick_replies)) },
            )
        }

        item { SectionHeader(stringResource(R.string.notif_behavior)) }
        item { SwitchRow(stringResource(R.string.notif_group), stringResource(R.string.notif_group_sub), p.groupByApp, { v -> edit { it.copy(groupByApp = v) } }, pos = GroupPos.FIRST) }
        item { SwitchRow(stringResource(R.string.notif_newest), stringResource(R.string.notif_newest_sub), p.newestFirst, { v -> edit { it.copy(newestFirst = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_fold), stringResource(R.string.notif_fold_sub), p.foldGroupsByDefault, { v -> edit { it.copy(foldGroupsByDefault = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.notif_ongoing), stringResource(R.string.notif_ongoing_sub), p.showOngoingByDefault, { v -> edit { it.copy(showOngoingByDefault = v) } }, pos = GroupPos.LAST) }

        item { SectionHeader(stringResource(R.string.notif_filter)) }
        item {
            SettingRow(
                title = stringResource(R.string.notif_excluded),
                subtitle = stringResource(R.string.notif_excluded_count, p.excludedApps.size),
                icon = Icons.Rounded.Block, pos = GroupPos.SINGLE, onClick = onExcluded, trailing = { ChevronIcon() },
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Pick the app "Share" always sends to; tap the checked one again for "ask every time". */
@Composable
fun NotificationShareTargetScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val p = settings.notificationPrefs
    AppPickerScreen(
        title = stringResource(R.string.notif_share_target), subtitle = stringResource(R.string.notif_share_target_sub),
        selected = setOfNotNull(p.shareTargetPackage.takeIf { it.isNotBlank() }), onBack = onBack,
        onToggle = { pkg, on -> viewModel.edit { it.copy(notificationPrefs = it.notificationPrefs.copy(shareTargetPackage = if (on) pkg else "")) } },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
private fun SwipePicker(title: Int, value: com.appname.onehand.core.model.NotifSwipeAction, isLong: Boolean, onPick: (com.appname.onehand.core.model.NotifSwipeAction) -> Unit) {
    androidx.compose.material3.Text(stringResource(title), style = androidx.compose.material3.MaterialTheme.typography.labelLarge, modifier = androidx.compose.ui.Modifier.padding(top = 8.dp))
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        com.appname.onehand.core.model.NotifSwipeAction.entries.forEach { a ->
            val label = when (a) {
                com.appname.onehand.core.model.NotifSwipeAction.NONE -> if (isLong) R.string.swipe_act_same else R.string.swipe_act_none
                com.appname.onehand.core.model.NotifSwipeAction.REMOVE -> R.string.swipe_act_remove
                com.appname.onehand.core.model.NotifSwipeAction.READ -> R.string.swipe_act_read
                com.appname.onehand.core.model.NotifSwipeAction.SNOOZE -> R.string.swipe_act_snooze
                com.appname.onehand.core.model.NotifSwipeAction.COPY -> R.string.swipe_act_copy
                com.appname.onehand.core.model.NotifSwipeAction.OPEN -> R.string.swipe_act_open
            }
            androidx.compose.material3.FilterChip(selected = value == a, onClick = { onPick(a) }, label = { androidx.compose.material3.Text(stringResource(label)) })
        }
    }
}
