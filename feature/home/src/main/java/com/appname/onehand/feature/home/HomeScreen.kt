package com.appname.onehand.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import com.appname.onehand.core.data.ServiceStatus.Command
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.ui.components.AppSwitch
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.HandleSelector
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.IconCircle
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.pie.SliderVisuals
import com.appname.onehand.core.ui.R as UiR

@Composable
fun HomeScreen(
    onOpenSlices: () -> Unit,
    onOpenRings: () -> Unit,
    onOpenHandle: () -> Unit,
    onPractice: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val permissions by viewModel.permissionState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val appName = stringResource(UiR.string.app_name)
    val attention = attentionItems(permissions)

    ScreenList {
        item { ScreenHeader(appName, stringResource(UiR.string.tagline)) }
        item {
            MasterCard(
                appName = appName,
                on = !settings.paused,
                onToggle = { viewModel.setPaused(!it) },
            )
        }
        if (attention.isNotEmpty()) {
            item { Spacer(Modifier.height(8.dp)) }
            item { AttentionCard(attention, appName, onFix = viewModel::fix) }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { HandleSelector(settings, viewModel::selectHandle) }
        item { LivePiePreview(settings) }
        item {
            Button(
                onClick = onPractice,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.practice), style = MaterialTheme.typography.titleMedium)
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { QuickTools() }
        item { Spacer(Modifier.height(12.dp)) }
        item { SummaryGrid(settings, onOpenSlices, onOpenRings, onOpenHandle) }
    }
}

@Composable
fun MasterCard(appName: String, on: Boolean, onToggle: (Boolean) -> Unit) {
    GroupCard(
        GroupPos.SINGLE,
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = { onToggle(!on) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 56.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (on) R.string.home_master_on else R.string.home_master_paused, appName),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(if (on) R.string.home_master_on_sub else R.string.home_master_paused_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AppSwitch(checked = on, onCheckedChange = onToggle)
        }
    }
}

private fun Attention.icon(): ImageVector = when (this) {
    Attention.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
    Attention.WRITE_SETTINGS -> Icons.Rounded.Brightness6
    Attention.BATTERY -> Icons.Rounded.BatteryAlert
    Attention.NOTIFICATIONS -> Icons.Rounded.Notifications
    Attention.DND -> Icons.Rounded.DoNotDisturbOn
    Attention.SHIZUKU -> Icons.Rounded.Code
}

private fun Attention.titleRes(): Int = when (this) {
    Attention.ACCESSIBILITY -> R.string.att_accessibility_title
    Attention.WRITE_SETTINGS -> R.string.att_write_title
    Attention.BATTERY -> R.string.att_battery_title
    Attention.NOTIFICATIONS -> R.string.att_notif_title
    Attention.DND -> R.string.att_dnd_title
    Attention.SHIZUKU -> R.string.att_shizuku_title
}

private fun Attention.subtitleRes(): Int = when (this) {
    Attention.ACCESSIBILITY -> R.string.att_accessibility_sub
    Attention.WRITE_SETTINGS -> R.string.att_write_sub
    Attention.BATTERY -> R.string.att_battery_sub
    Attention.NOTIFICATIONS -> R.string.att_notif_sub
    Attention.DND -> R.string.att_dnd_sub
    Attention.SHIZUKU -> R.string.att_shizuku_sub
}

@Composable
fun AttentionCard(items: List<Attention>, appName: String, onFix: (Attention) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(items.contains(Attention.ACCESSIBILITY)) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "attention")
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { expanded = !expanded },
            ) {
                Icon(Icons.Rounded.Warning, null)
                Spacer(Modifier.width(12.dp))
                Text(
                    pluralStringResource(R.plurals.home_attention, items.size, items.size),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ExpandMore, null, Modifier.rotate(rotation))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconCircle(
                                item.icon(),
                                container = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(item.titleRes()), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(item.subtitleRes(), appName), style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.width(8.dp))
                            TonalPill(stringResource(UiR.string.allow), onClick = { onFix(item) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryGrid(settings: AppSettings, onSlices: () -> Unit, onRings: () -> Unit, onHandle: () -> Unit) {
    val context = LocalContext.current
    val ringsInPie = (if (settings.outerRingEnabled) 1 else 0) + settings.slices.count { it.tap.kind == ActionKind.RING }
    val sliderNames = listOf(settings.topSlider, settings.bottomSlider)
        .filter { it != com.appname.onehand.core.model.SliderTarget.NONE }
        .map { context.getString(SliderVisuals.labelRes(it)) }
    val slidersSub = if (settings.outerRingEnabled && settings.slidersEnabled && sliderNames.isNotEmpty()) {
        if (sliderNames.size == 2) stringResource(R.string.sliders_and, sliderNames[0], sliderNames[1]) else sliderNames[0]
    } else stringResource(R.string.tile_sliders_off)
    val on = settings.handles.filter { it.enabled }
    val handleSub = when {
        on.isEmpty() -> stringResource(R.string.handle_none)
        on.size == 1 -> stringResource(if (on[0].edge == com.appname.onehand.core.model.Edge.LEFT) R.string.handle_left else R.string.handle_right)
        else -> pluralStringResource(R.plurals.handles_on, on.size, on.size)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile(Icons.Rounded.Tune, stringResource(R.string.tile_slices), pluralStringResource(R.plurals.in_the_pie, settings.slices.size, settings.slices.size), onSlices, Modifier.weight(1f))
            SummaryTile(Icons.Rounded.DonutLarge, stringResource(R.string.tile_rings), pluralStringResource(R.plurals.in_the_pie, ringsInPie, ringsInPie), onRings, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryTile(
                if (settings.topSlider == com.appname.onehand.core.model.SliderTarget.BRIGHTNESS) Icons.Rounded.WbSunny else Icons.AutoMirrored.Rounded.VolumeUp,
                stringResource(R.string.tile_sliders), slidersSub, onRings, Modifier.weight(1f),
            )
            SummaryTile(Icons.Rounded.DragHandle, stringResource(R.string.tile_handle), handleSub, onHandle, Modifier.weight(1f))
        }
    }
}

@Composable
fun SummaryTile(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp).heightIn(min = 104.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconCircle(icon, size = 40.dp)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One-tap shortcuts to the tools that work without the pie. They need the accessibility service to be running. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun QuickTools() {
    val send = { c: com.appname.onehand.core.data.ServiceStatus.Command -> com.appname.onehand.core.data.ServiceStatus.send(c) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.quick_tools), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QuickChip(Icons.Rounded.NoteAdd, stringResource(R.string.qt_new_note)) { send(Command.NEW_NOTE) }
            QuickChip(Icons.Rounded.ContentPaste, stringResource(R.string.qt_note_clipboard)) { send(Command.NEW_NOTE_PASTE) }
            QuickChip(Icons.Rounded.Notifications, stringResource(R.string.qt_notifications)) { send(Command.SHOW_NOTIFICATIONS) }
            QuickChip(Icons.Rounded.Mouse, stringResource(R.string.qt_mouse)) { send(Command.TOGGLE_MOUSE_PAD) }
            QuickChip(Icons.Rounded.Keyboard, stringResource(R.string.qt_keyboard)) { send(Command.TOGGLE_KEYBOARD) }
        }
    }
}

@Composable
private fun QuickChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = CircleShape,
        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
