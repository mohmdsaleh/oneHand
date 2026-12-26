package com.appname.onehand.feature.rings

import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Circle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.RingSource
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.components.PieIconCircle
import com.appname.onehand.core.ui.components.ReorderableColumn
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.picker.IconPickerDialog
import com.appname.onehand.core.ui.picker.ActionPickerSheet
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.rememberUiDeps

/** Wrapper giving each list entry a stable key even when the same action appears twice. */
private data class Keyed(val key: Int, val ref: ActionRef)

private sealed interface EditTarget {
    data class Replace(val index: Int) : EditTarget
    data object Add : EditTarget
}

/** Add, remove and reorder the outer-ring buttons. */
@Composable
fun RingButtonsScreen(onBack: () -> Unit, viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var target by remember { mutableStateOf<EditTarget?>(null) }
    ActionListEditor(
        title = stringResource(R.string.buttons_title),
        subtitle = stringResource(R.string.buttons_subtitle, AppSettings.MAX_RING_BUTTONS),
        settings = settings,
        refs = settings.ringButtons,
        max = AppSettings.MAX_RING_BUTTONS,
        onBack = onBack,
        onChange = { list -> viewModel.edit { it.copy(ringButtons = list) } },
        target = target,
        onTarget = { target = it },
        preview = { LivePiePreview(settings, showRing = true) },
    )
}

/** Edit a sub-ring: its name and items. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RingEditorScreen(ringId: String, onBack: () -> Unit, viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val ring = settings.ring(ringId)
    var target by remember { mutableStateOf<EditTarget?>(null) }
    if (ring == null) {
        ScreenList { item { ScreenHeader(stringResource(R.string.ring_missing), "", onBack) } }
        return
    }
    if (ring.source == RingSource.RECENT_APPS) {
        ScreenList {
            item { ScreenHeader(ring.name, stringResource(R.string.ring_recent_info_sub), onBack) }
            item {
                SettingRow(
                    title = stringResource(R.string.ring_recent_info_title),
                    subtitle = stringResource(R.string.ring_recent_info_body),
                    icon = Icons.Rounded.History,
                )
            }
            item { RecentsLookCard(settings, viewModel) }
        }
        return
    }
    var name by remember(ringId) { mutableStateOf(ring.name) }
    ActionListEditor(
        title = ring.name.ifBlank { stringResource(R.string.new_ring_name) },
        subtitle = stringResource(R.string.ring_editor_subtitle),
        settings = settings,
        refs = ring.items,
        max = if (ring.look == com.appname.onehand.core.model.RingLook.PIE) AppSettings.MAX_SLICES else 36,
        allowSpan = ring.look == com.appname.onehand.core.model.RingLook.GRID,
        folders = if (ring.look == com.appname.onehand.core.model.RingLook.GRID) {
            ring.items.filter { it.kind == com.appname.onehand.core.model.ActionKind.RING }
                .mapNotNull { settings.rings.firstOrNull { r -> r.id == it.id } }
                .filter { it.look == com.appname.onehand.core.model.RingLook.GRID && it.source == RingSource.ITEMS }
        } else emptyList(),
        onMove = { index, folderId ->
            viewModel.edit { s ->
                val moved = ring.items.getOrNull(index)
                if (moved == null) s else s.copy(rings = s.rings.map {
                    when (it.id) {
                        ringId -> it.copy(items = it.items.filterIndexed { i, _ -> i != index })
                        folderId -> it.copy(items = it.items + moved.copy(fx = -1f, fy = -1f))
                        else -> it
                    }
                })
            }
        },
        onBack = onBack,
        onChange = { list ->
            viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(items = list) else it }) }
        },
        target = target,
        onTarget = { target = it },
        excludeRingId = ringId,
        header = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { v ->
                    name = v
                    viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(name = v) else it }) }
                },
                label = { Text(stringResource(R.string.ring_name)) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            RingPathCard(settings, ringId)
            Text(stringResource(R.string.ring_look_title), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                listOf(com.appname.onehand.core.model.RingLook.PIE to R.string.ring_style_pie, com.appname.onehand.core.model.RingLook.GRID to R.string.ring_style_grid, com.appname.onehand.core.model.RingLook.LIST to R.string.ring_style_list).forEach { (st, label) ->
                    androidx.compose.material3.FilterChip(
                        selected = ring.look == st,
                        onClick = { viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(look = st) else it }) } },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
            if (ring.look == com.appname.onehand.core.model.RingLook.GRID) {
                Text(stringResource(R.string.ring_preview_title), style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                if (ring.gridFree) FreeGridEditor(ring, settings.rings, onSnap = { g -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridSnapDp = g) else it }) } }) { list ->
                    viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(items = list) else it }) }
                } else GridPreview(ring, settings.rings)
                SwitchRow(
                    title = stringResource(R.string.ring_free_layout), subtitle = stringResource(R.string.ring_free_layout_sub),
                    checked = ring.gridFree,
                    onCheckedChange = { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridFree = v) else it }) } },
                )
                TextButton(onClick = {
                    val id = "ring_" + java.util.UUID.randomUUID().toString().take(8)
                    viewModel.edit { s ->
                        val name = "Folder ${s.rings.size + 1}"
                        s.copy(rings = s.rings.map {
                            if (it.id == ringId) it.copy(items = it.items + ActionRef.ring(id, name).withIcon(null, "\uD83D\uDCC1")) else it
                        } + com.appname.onehand.core.model.RingConfig(id, name, emptyList(), look = com.appname.onehand.core.model.RingLook.GRID))
                    }
                }) { Icon(Icons.Rounded.Folder, null); Text(stringResource(R.string.new_folder), modifier = Modifier.padding(start = 6.dp)) }
                if (ring.gridFree) GridSlider(stringResource(R.string.ring_free_height), ring.gridFreeHeightDp, 160..560, " dp") { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridFreeHeightDp = v) else it }) } }
                Text(stringResource(R.string.ring_grid_hint), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ring_grid_columns))
                    (3..6).forEach { n ->
                        androidx.compose.material3.FilterChip(
                            selected = ring.gridColumns == n,
                            onClick = { viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridColumns = n) else it }) } },
                            label = { Text("$n") },
                        )
                    }
                }
                GridSlider(stringResource(R.string.ring_grid_opacity), ring.gridOpacity, 40..100, "%") { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridOpacity = v) else it }) } }
                GridSlider(stringResource(R.string.ring_grid_icon), ring.gridIconDp, 44..84, " dp") { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridIconDp = v) else it }) } }
                GridSlider(stringResource(R.string.ring_grid_round), ring.gridRoundness, 10..50, "%") { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridRoundness = v) else it }) } }
                Text(stringResource(R.string.ring_grid_place), style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    listOf(
                        com.appname.onehand.core.model.GridPlace.AT_RING to R.string.ring_place_at_ring,
                        com.appname.onehand.core.model.GridPlace.SIDE to R.string.ring_place_side,
                        com.appname.onehand.core.model.GridPlace.CENTER to R.string.ring_place_center,
                        com.appname.onehand.core.model.GridPlace.TOP to R.string.ring_place_top,
                        com.appname.onehand.core.model.GridPlace.BOTTOM to R.string.ring_place_bottom,
                    ).forEach { (pl, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = ring.gridPlace == pl,
                            onClick = { viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridPlace = pl) else it }) } },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                SwitchRow(
                    title = stringResource(R.string.ring_grid_labels),
                    subtitle = null,
                    checked = ring.gridLabels,
                    onCheckedChange = { v -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridLabels = v) else it }) } },
                )
                var pickWidget by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                androidx.compose.material3.OutlinedButton(onClick = { pickWidget = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.wp_button)) }
                if (pickWidget) WidgetPickerDialog(
                    onDismiss = { pickWidget = false },
                    onPick = { ref -> viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(items = it.items + ref) else it }) } },
                )
                fun gs(t: (com.appname.onehand.core.model.GridStyle) -> com.appname.onehand.core.model.GridStyle) =
                    viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(gridStyle = t(it.gridStyle)) else it }) }
                val st = ring.gridStyle
                Text(stringResource(R.string.gs_title), style = androidx.compose.material3.MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                ColorRow(stringResource(R.string.gs_bg), st.bgColor) { v -> gs { it.copy(bgColor = v) } }
                ColorRow(stringResource(R.string.gs_text), st.textColor) { v -> gs { it.copy(textColor = v) } }
                ColorRow(stringResource(R.string.gs_tile), st.tileColor) { v -> gs { it.copy(tileColor = v) } }
                ColorRow(stringResource(R.string.gs_icon), st.iconColor) { v -> gs { it.copy(iconColor = v) } }
                ColorRow(stringResource(R.string.gs_border_color), st.borderColor) { v -> gs { it.copy(borderColor = v) } }
                GridSlider(stringResource(R.string.gs_border), st.borderDp, 0..8, " dp") { v -> gs { it.copy(borderDp = v) } }
                GridSlider(stringResource(R.string.gs_label_size), st.labelSp, 8..20, " sp") { v -> gs { it.copy(labelSp = v) } }
                GridSlider(stringResource(R.string.gs_gap), st.gapDp, 0..32, " dp") { v -> gs { it.copy(gapDp = v) } }
                SwitchRow(title = stringResource(R.string.gs_show_title), subtitle = null, checked = st.showTitle, onCheckedChange = { v -> gs { it.copy(showTitle = v) } })
                SwitchRow(title = stringResource(R.string.gs_shadow), subtitle = null, checked = st.shadow, onCheckedChange = { v -> gs { it.copy(shadow = v) } })
            }
            }
        },
        footer = {
            SwitchRow(
                title = stringResource(R.string.ring_extend),
                subtitle = stringResource(R.string.ring_extend_sub),
                checked = ring.extend,
                onCheckedChange = { v ->
                    viewModel.edit { s -> s.copy(rings = s.rings.map { if (it.id == ringId) it.copy(extend = v) else it }) }
                },
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = {
                viewModel.edit { s ->
                    s.copy(
                        rings = s.rings.filterNot { it.id == ringId },
                        slices = s.slices.filterNot { it.tap.kind == com.appname.onehand.core.model.ActionKind.RING && it.tap.id == ringId },
                    )
                }
                onBack()
            }) {
                Icon(Icons.Rounded.Delete, null)
                Text(stringResource(R.string.delete_ring), modifier = Modifier.padding(start = 6.dp))
            }
        },
    )
}

@Composable
private fun ActionListEditor(
    title: String,
    subtitle: String,
    settings: AppSettings,
    refs: List<ActionRef>,
    max: Int,
    onBack: () -> Unit,
    onChange: (List<ActionRef>) -> Unit,
    target: EditTarget?,
    onTarget: (EditTarget?) -> Unit,
    excludeRingId: String? = null,
    allowSpan: Boolean = false,
    folders: List<com.appname.onehand.core.model.RingConfig> = emptyList(),
    onMove: (Int, String) -> Unit = { _, _ -> },
    preview: (@Composable () -> Unit)? = null,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val deps = rememberUiDeps()
    val resolver = deps.resolver()
    val keyed = refs.mapIndexed { i, r -> Keyed(i * 31 + r.key.hashCode(), r) }
    var iconIndex by remember { mutableStateOf<Int?>(null) }
    var colorIndex by remember { mutableStateOf<Int?>(null) }
    var moveIndex by remember { mutableStateOf<Int?>(null) }

    ScreenList {
        item { ScreenHeader(title, subtitle, onBack) }
        if (preview != null) item { preview() }
        if (header != null) item { Spacer(Modifier.height(8.dp)); header() }
        item { SectionHeader(stringResource(R.string.items_section), stringResource(R.string.items_count, refs.size, max)) }
        if (refs.isEmpty()) {
            item { Text(stringResource(R.string.items_empty), modifier = Modifier.padding(8.dp)) }
        }
        item {
            ReorderableColumn(
                items = keyed,
                keyOf = { it.key },
                onCommit = { list -> onChange(list.map { it.ref }) },
            ) { entry, index, pos, handle ->
                val r = resolver.resolve(entry.ref, settings.rings)
                SettingRow(
                    title = r.title,
                    subtitle = r.category.ifBlank { r.subtitle },
                    pos = pos,
                    onClick = { onTarget(EditTarget.Replace(index)) },
                    leading = { PieIconCircle(r.icon) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { iconIndex = index }) {
                                Icon(Icons.Rounded.Palette, stringResource(R.string.change_icon))
                            }
                            if (allowSpan && !com.appname.onehand.core.model.GridLayout.isFullRow(entry.ref)) {
                                androidx.compose.material3.TextButton(onClick = {
                                    val next = if (entry.ref.span >= 3) 1 else entry.ref.span + 1
                                    onChange(refs.mapIndexed { i, r -> if (i == index) r.withSpan(next) else r })
                                }) { Text("×${entry.ref.span}") }
                            }
                            if (folders.isNotEmpty() && entry.ref.kind != com.appname.onehand.core.model.ActionKind.RING && !com.appname.onehand.core.model.GridLayout.isFullRow(entry.ref)) {
                                IconButton(onClick = { moveIndex = index }) { Icon(Icons.Rounded.Folder, stringResource(R.string.move_to_folder)) }
                            }
                            IconButton(onClick = { colorIndex = index }) {
                                Icon(
                                    Icons.Rounded.Circle, stringResource(R.string.change_color),
                                    tint = if (entry.ref.color != 0L) androidx.compose.ui.graphics.Color(entry.ref.color) else androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.5f),
                                )
                            }
                            IconButton(onClick = { onChange(refs.filterIndexed { i, _ -> i != index }) }) {
                                Icon(Icons.Rounded.Delete, stringResource(R.string.remove_item))
                            }
                            handle()
                        }
                    },
                )
            }
        }
        if (refs.size < max) {
            item { Spacer(Modifier.height(3.dp)) }
            item {
                SettingRow(
                    title = stringResource(R.string.add_item),
                    icon = Icons.Rounded.Add,
                    onClick = { onTarget(EditTarget.Add) },
                )
            }
        }
        if (footer != null) item { Spacer(Modifier.height(16.dp)); footer() }
    }

    moveIndex?.let { idx ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { moveIndex = null },
            title = { Text(stringResource(R.string.move_to_folder)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    folders.forEach { f ->
                        Text(
                            f.name, Modifier.fillMaxWidth().clickable { moveIndex = null; onMove(idx, f.id) }.padding(vertical = 12.dp),
                            style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveIndex = null }) { Text(stringResource(com.appname.onehand.core.ui.R.string.cancel)) } },
        )
    }

    colorIndex?.let { idx ->
        val ref = refs.getOrNull(idx)
        if (ref != null) {
            com.appname.onehand.core.ui.components.ButtonColorDialog(
                current = ref.color,
                onDismiss = { colorIndex = null },
                onPick = { c -> onChange(refs.mapIndexed { i, r -> if (i == idx) r.withColor(c) else r }) },
            )
        } else colorIndex = null
    }

    iconIndex?.let { idx ->
        val ref = refs.getOrNull(idx)
        if (ref != null) {
            IconPickerDialog(
                currentIcon = ref.icon,
                currentText = ref.iconText,
                onDismiss = { iconIndex = null },
                onPick = { icon, text -> onChange(refs.mapIndexed { i, r -> if (i == idx) r.withIcon(icon, text) else r }) },
            )
        } else iconIndex = null
    }

    target?.let { t ->
        val current = (t as? EditTarget.Replace)?.let { refs.getOrNull(it.index) }
        val name = current?.let { resolver.resolve(it, settings.rings).title }.orEmpty()
        ActionPickerSheet(
            title = if (current != null) stringResource(R.string.replace_item, name) else stringResource(R.string.add_item),
            subtitle = stringResource(R.string.pick_item_subtitle),
            usedKeys = refs.map { it.key }.toSet(),
            rings = settings.rings,
            current = current,
            excludeRingId = excludeRingId,
            onDismiss = { onTarget(null) },
            onPick = { ref ->
                when (t) {
                    is EditTarget.Replace -> onChange(refs.mapIndexed { i, r -> if (i == t.index) ref else r })
                    EditTarget.Add -> if (refs.size < max) onChange(refs + ref)
                }
            },
        )
    }
}

@Composable
private fun GridSlider(title: String, value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    androidx.compose.foundation.layout.Column {
        Text("$title: $value$unit", style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        androidx.compose.material3.Slider(
            value = value.toFloat(), onValueChange = { onChange(it.toInt().coerceIn(range.first, range.last)) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

/** A color setting: a swatch to pick with, and a button to go back to the theme color (0). */
@Composable
private fun ColorRow(title: String, color: Long, onPick: (Long) -> Unit) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (color != 0L) androidx.compose.ui.graphics.Color(color) else androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outline, androidx.compose.foundation.shape.CircleShape),
        )
        Text(title, Modifier.weight(1f), style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        if (color != 0L) androidx.compose.material3.TextButton(onClick = { onPick(0L) }) { Text(stringResource(R.string.gs_theme)) }
    }
    if (open) com.appname.onehand.core.ui.components.ColorPickerDialog(
        initial = if (color != 0L) color else 0xFFA8D1FF,
        onDismiss = { open = false },
        onPick = { onPick(it); open = false },
    )
}

/** How many recent apps show, where the list opens and how it looks. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecentsLookCard(settings: AppSettings, viewModel: SettingsEditorViewModel) {
    val r = settings.recents
    fun set(t: (com.appname.onehand.core.model.RecentsPrefs) -> com.appname.onehand.core.model.RecentsPrefs) = viewModel.edit { s -> s.copy(recents = t(s.recents)) }
    androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        GridSlider(stringResource(R.string.recents_count), r.count, 1..20, "") { v -> set { it.copy(count = v) } }
        SwitchRow(title = stringResource(R.string.recents_current), subtitle = null, checked = r.showCurrent, onCheckedChange = { v -> set { it.copy(showCurrent = v) } })
        SwitchRow(title = stringResource(R.string.recents_peek), subtitle = stringResource(R.string.recents_peek_sub), checked = r.peek, onCheckedChange = { v -> set { it.copy(peek = v) } })
        SwitchRow(title = stringResource(R.string.recents_drag), subtitle = stringResource(R.string.recents_drag_sub), checked = r.dragOut, onCheckedChange = { v -> set { it.copy(dragOut = v) } })
        Text(stringResource(R.string.recents_opens), style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilterChip(selected = !r.beside, onClick = { set { it.copy(beside = false) } }, label = { Text(stringResource(R.string.recents_panel)) })
            androidx.compose.material3.FilterChip(selected = r.beside, onClick = { set { it.copy(beside = true) } }, label = { Text(stringResource(R.string.recents_beside)) })
        }
        Text(stringResource(R.string.recents_opens_sub), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.recents_shape), style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilterChip(selected = r.shape == com.appname.onehand.core.model.RecentsShape.PILLS, onClick = { set { it.copy(shape = com.appname.onehand.core.model.RecentsShape.PILLS) } }, label = { Text(stringResource(R.string.recents_pills)) })
            androidx.compose.material3.FilterChip(selected = r.shape == com.appname.onehand.core.model.RecentsShape.ROWS, onClick = { set { it.copy(shape = com.appname.onehand.core.model.RecentsShape.ROWS) } }, label = { Text(stringResource(R.string.recents_rows)) })
            androidx.compose.material3.FilterChip(selected = r.shape == com.appname.onehand.core.model.RecentsShape.ICONS, onClick = { set { it.copy(shape = com.appname.onehand.core.model.RecentsShape.ICONS) } }, label = { Text(stringResource(R.string.recents_icons)) })
        }
        GridSlider(stringResource(R.string.recents_row_height), r.rowDp, 28..120, " dp") { v -> set { it.copy(rowDp = v) } }
        GridSlider(stringResource(R.string.recents_gap), r.gapDp, 0..40, " dp") { v -> set { it.copy(gapDp = v) } }
        GridSlider(stringResource(R.string.recents_icon), r.iconDp, 16..96, " dp") { v -> set { it.copy(iconDp = v) } }
        GridSlider(stringResource(R.string.recents_text), r.textSp, 9..28, " sp") { v -> set { it.copy(textSp = v) } }
        GridSlider(stringResource(R.string.recents_width), r.widthDp, 120..600, " dp") { v -> set { it.copy(widthDp = v) } }
        GridSlider(stringResource(R.string.recents_corner), r.cornerDp, 0..60, " dp") { v -> set { it.copy(cornerDp = v) } }
        GridSlider(stringResource(R.string.recents_opacity), r.opacity, 30..100, "%") { v -> set { it.copy(opacity = v) } }
        ColorRow(stringResource(R.string.gs_bg), r.bgColor) { v -> set { it.copy(bgColor = v) } }
        ColorRow(stringResource(R.string.gs_text), r.textColor) { v -> set { it.copy(textColor = v) } }
        ColorRow(stringResource(R.string.gs_border_color), r.borderColor) { v -> set { it.copy(borderColor = v) } }
        GridSlider(stringResource(R.string.gs_border), r.borderDp, 0..8, " dp") { v -> set { it.copy(borderDp = v) } }
        SwitchRow(title = stringResource(R.string.recents_bold), subtitle = null, checked = r.boldText, onCheckedChange = { v -> set { it.copy(boldText = v) } })
        SwitchRow(title = stringResource(R.string.recents_show_text), subtitle = null, checked = r.showText, onCheckedChange = { v -> set { it.copy(showText = v) } })
        SwitchRow(
            title = stringResource(R.string.recents_close_button), subtitle = null,
            checked = r.closeButton, onCheckedChange = { v -> set { it.copy(closeButton = v) } },
        )
        Text(stringResource(R.string.recents_per_screen), style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The whole path from the pie: which slices open this ring, and which rings it opens in turn, each with its look. */
@Composable
private fun RingPathCard(settings: AppSettings, ringId: String) {
    val kindRing = com.appname.onehand.core.model.ActionKind.RING
    fun lookName(r: com.appname.onehand.core.model.RingConfig): Int = when {
        r.source == RingSource.RECENT_APPS -> R.string.ring_path_recent
        r.look == com.appname.onehand.core.model.RingLook.GRID -> R.string.ring_style_grid
        r.look == com.appname.onehand.core.model.RingLook.LIST -> R.string.ring_style_list
        else -> R.string.ring_style_pie
    }
    val lines = remember(settings.rings, settings.slices, ringId) {
        val out = mutableListOf<Pair<Int, com.appname.onehand.core.model.RingConfig>>()
        val seen = mutableSetOf<String>()
        fun walk(id: String, depth: Int) {
            val r = settings.ring(id) ?: return
            if (!seen.add(id) || depth > 3) return
            out.add(depth to r)
            r.items.filter { it.kind == kindRing }.forEach { walk(it.id, depth + 1) }
        }
        walk(ringId, 0)
        out
    }
    val owners = settings.slices.filter { it.tap.kind == kindRing && it.tap.id == ringId }.size
    androidx.compose.foundation.layout.Column(Modifier.padding(vertical = 4.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.ring_path_title), style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.ring_path_from, owners),
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
        lines.forEach { (depth, r) ->
            Text(
                "${"    ".repeat(depth)}${if (depth == 0) "●" else "↳"} ${r.name} · " + stringResource(lookName(r)),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
