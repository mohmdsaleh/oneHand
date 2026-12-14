package com.appname.onehand.feature.slices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.model.SliceConfig
import androidx.compose.foundation.lazy.items
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.components.ChevronIcon
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.HandleSelector
import com.appname.onehand.core.ui.components.IconCircle
import com.appname.onehand.core.ui.components.PieIconCircle
import com.appname.onehand.core.ui.components.ReorderableColumn
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.picker.ActionPickerSheet
import com.appname.onehand.core.ui.picker.IconPickerDialog
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.rememberUiDeps
import java.util.UUID
import com.appname.onehand.core.ui.R as UiR

private sealed interface PickerTarget {
    data class Tap(val sliceId: String) : PickerTarget
    data class Hold(val sliceId: String) : PickerTarget
    data object New : PickerTarget
}

@Composable
fun SlicesScreen(onOpenRings: () -> Unit, viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val resolver = deps.resolver()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var picker by androidx.compose.runtime.remember { mutableStateOf<PickerTarget?>(null) }
    var iconPicker by androidx.compose.runtime.remember { mutableStateOf(false) }
    val editingIndex = settings.slices.indexOfFirst { it.id == editing }

    ScreenList {
        item { ScreenHeader(stringResource(R.string.slices_title), stringResource(R.string.slices_subtitle)) }
        item { HandleSelector(settings, viewModel::selectHandle) }
        item {
            LivePiePreview(
                settings,
                fixedHighlight = if (editingIndex >= 0) PieHit.Slice(editingIndex) else null,
            )
        }
        item {
            SectionHeader(
                stringResource(R.string.slices_section),
                stringResource(R.string.slices_count, settings.slices.size, AppSettings.MAX_SLICES),
            )
        }
        if (settings.slices.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.slices_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        item {
            ReorderableColumn(
                items = settings.slices,
                keyOf = { it.id },
                onCommit = { list -> viewModel.edit { it.copy(slices = list) } },
            ) { slice, _, pos, handle ->
                val r = resolver.resolve(slice.tap, settings.rings)
                SettingRow(
                    title = r.title,
                    subtitle = r.category.ifBlank { r.subtitle },
                    pos = pos,
                    onClick = { editing = slice.id },
                    leading = { PieIconCircle(r.icon) },
                    trailing = handle,
                )
            }
        }
        if (settings.slices.size < AppSettings.MAX_SLICES) {
            item { Spacer(Modifier.padding(top = 3.dp)) }
            item {
                SettingRow(
                    title = stringResource(R.string.add_slice),
                    subtitle = stringResource(R.string.add_slice_sub, AppSettings.MAX_SLICES - settings.slices.size),
                    icon = Icons.Rounded.Add,
                    onClick = { picker = PickerTarget.New },
                )
            }
        }
        item { SectionHeader(stringResource(R.string.more_section)) }
        item {
            SettingRow(
                title = stringResource(R.string.open_rings),
                subtitle = stringResource(R.string.open_rings_sub),
                pos = GroupPos.SINGLE,
                onClick = onOpenRings,
                trailing = { ChevronIcon() },
            )
        }
    }

    val slice = settings.slices.getOrNull(editingIndex)
    if (slice != null && picker == null) {
        SliceSheet(
            settings = settings,
            slice = slice,
            index = editingIndex,
            onDismiss = { editing = null },
            onPickTap = { picker = PickerTarget.Tap(slice.id) },
            onPickHold = { picker = PickerTarget.Hold(slice.id) },
            onPickIcon = { iconPicker = true },
            onClearHold = { viewModel.edit { s -> s.copy(slices = s.slices.map { if (it.id == slice.id) it.copy(hold = ActionRef.None) else it }) } },
            onPickColor = { c -> viewModel.edit { s -> s.copy(slices = s.slices.map { if (it.id == slice.id) it.copy(color = c) else it }) } },
            onHeader = { h -> viewModel.edit { s -> s.copy(slices = s.slices.map { if (it.id == slice.id) it.copy(header = h.take(24)) else it }) } },
            onRemove = {
                editing = null
                viewModel.edit { s -> s.copy(slices = s.slices.filterNot { it.id == slice.id }) }
            },
        )
    }

    if (iconPicker && slice != null) {
        IconPickerDialog(
            currentIcon = slice.tap.icon,
            currentText = slice.tap.iconText,
            onDismiss = { iconPicker = false },
            onPick = { icon, text ->
                viewModel.edit { s ->
                    s.copy(slices = s.slices.map { if (it.id == slice.id) it.copy(tap = it.tap.withIcon(icon, text)) else it })
                }
            },
        )
    }

    picker?.let { target ->
        val name = slice?.let { resolver.resolve(it.tap, settings.rings).title }.orEmpty()
        val (title, subtitle, current) = when (target) {
            is PickerTarget.Tap -> Triple(stringResource(R.string.replace_title, name), stringResource(R.string.replace_subtitle), slice?.tap)
            is PickerTarget.Hold -> Triple(stringResource(R.string.hold_title, name), stringResource(R.string.hold_subtitle), slice?.hold)
            PickerTarget.New -> Triple(stringResource(R.string.new_title), stringResource(R.string.new_subtitle), null)
        }
        ActionPickerSheet(
            title = title,
            subtitle = subtitle,
            usedKeys = settings.usedKeys(),
            rings = settings.rings,
            current = current,
            onDismiss = { picker = null },
            onPick = { ref ->
                when (target) {
                    is PickerTarget.Tap -> viewModel.edit { s ->
                        s.copy(slices = s.slices.map { if (it.id == target.sliceId) it.copy(tap = ref) else it })
                    }

                    is PickerTarget.Hold -> viewModel.edit { s ->
                        s.copy(slices = s.slices.map { if (it.id == target.sliceId) it.copy(hold = ref) else it })
                    }

                    PickerTarget.New -> viewModel.edit { s ->
                        if (s.slices.size >= AppSettings.MAX_SLICES) s
                        else s.copy(slices = s.slices + SliceConfig(UUID.randomUUID().toString(), ref))
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliceSheet(
    settings: AppSettings,
    slice: SliceConfig,
    index: Int,
    onDismiss: () -> Unit,
    onPickTap: () -> Unit,
    onPickHold: () -> Unit,
    onPickIcon: () -> Unit,
    onClearHold: () -> Unit,
    onPickColor: (Long) -> Unit,
    onHeader: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val deps = rememberUiDeps()
    val tap = deps.resolver().resolve(slice.tap, settings.rings)
    val hold = if (slice.hold.isNone) null else deps.resolver().resolve(slice.hold, settings.rings)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(tap.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(tap.category, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.padding(top = 8.dp))
            LivePiePreview(settings, height = 200.dp, fixedHighlight = PieHit.Slice(index), showRing = false, showChip = true)
            Spacer(Modifier.padding(top = 8.dp))
            SettingRow(
                title = stringResource(R.string.row_tap),
                subtitle = tap.title,
                pos = GroupPos.FIRST,
                onClick = onPickTap,
                leading = { IconCircle(Icons.Rounded.TouchApp) },
                trailing = { ChevronIcon() },
            )
            SettingRow(
                title = stringResource(R.string.row_hold),
                subtitle = hold?.title ?: stringResource(R.string.hold_none),
                pos = GroupPos.MIDDLE,
                onClick = onPickHold,
                leading = { IconCircle(Icons.Rounded.PanTool) },
                trailing = {
                    if (hold != null) {
                        IconButton(onClick = onClearHold) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_hold)) }
                    } else {
                        ChevronIcon()
                    }
                },
            )
            SettingRow(
                title = stringResource(R.string.row_icon),
                subtitle = when {
                    !slice.tap.iconText.isNullOrBlank() -> stringResource(R.string.icon_text_summary, slice.tap.iconText.orEmpty())
                    !slice.tap.icon.isNullOrBlank() -> slice.tap.icon.orEmpty()
                    else -> stringResource(R.string.icon_default_summary)
                },
                pos = GroupPos.LAST,
                onClick = onPickIcon,
                leading = { PieIconCircle(tap.icon) },
                trailing = { ChevronIcon() },
            )
            Text(stringResource(R.string.btn_color_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp, top = 10.dp))
            var customDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                item {
                    TextButton(onClick = { onPickColor(0L) }) { Text(stringResource(R.string.btn_color_none), fontWeight = if (slice.color == 0L) FontWeight.Bold else FontWeight.Normal) }
                }
                items(com.appname.onehand.core.model.ActionTint.palette) { p ->
                    com.appname.onehand.core.ui.components.ColorSwatch(androidx.compose.ui.graphics.Color(p), slice.color == p, { onPickColor(p) }, stringResource(R.string.btn_color_title), size = 36.dp)
                }
                item { TextButton(onClick = { customDialog = true }) { Text(stringResource(R.string.btn_color_custom)) } }
            }
            if (customDialog) {
                com.appname.onehand.core.ui.components.ColorPickerDialog(
                    initial = if (slice.color != 0L) slice.color else 0xFF4F8DF7,
                    onDismiss = { customDialog = false },
                    onPick = { onPickColor(it); customDialog = false },
                )
            }
            androidx.compose.material3.OutlinedTextField(
                value = slice.header,
                onValueChange = onHeader,
                label = { Text(stringResource(R.string.slice_header_label)) },
                supportingText = { Text(stringResource(R.string.slice_header_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
            Text(
                stringResource(R.string.hold_hint, settings.holdDelayMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Delete, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.remove_slice))
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onDismiss, shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(UiR.string.done), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
