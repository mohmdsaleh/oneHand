package com.appname.onehand.feature.handle

import androidx.compose.foundation.background
import com.appname.onehand.core.ui.picker.ActionPickerSheet
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.model.HandleGesture
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.ui.rememberUiDeps
import com.appname.onehand.core.model.Preset
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.HandleColorMode
import com.appname.onehand.core.model.HandleConfig
import com.appname.onehand.core.model.HandleIds
import com.appname.onehand.core.model.HandleShape
import com.appname.onehand.core.model.SizeConversion
import com.appname.onehand.core.model.SizeUnit
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.SizeSlider
import com.appname.onehand.core.ui.components.ColorPickerDialog
import com.appname.onehand.core.ui.components.DashedCircleButton
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.HandleSelector
import com.appname.onehand.core.ui.components.LabeledSlider
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SliderRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.displaySizePx
import com.appname.onehand.core.ui.pie.HandlePreview
import com.appname.onehand.core.ui.pie.handleColor
import com.appname.onehand.core.ui.pie.handleShapeNameRes
import com.appname.onehand.core.ui.rememberSizeContext
import com.appname.onehand.core.ui.sizeLabel
import kotlin.math.roundToInt

@Composable
fun HandleScreen(viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val handle = settings.selectedHandle
    var pickTemplate by remember { mutableStateOf(false) }
    var pickColor by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    // The preview belongs to this screen and this handle only.
    androidx.compose.runtime.DisposableEffect(handle?.id) { onDispose { ServiceStatus.setBarTool(null) } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { ServiceStatus.setBarTool(null) }
    val unit = settings.sizeUnit

    ScreenList {
        item { ScreenHeader(stringResource(R.string.handle_title), stringResource(R.string.handle_subtitle)) }
        item { PhonePreview(settings) }

        item { SectionHeader(stringResource(R.string.section_handles), "${settings.handles.size}") }
        item { HandleSelector(settings, viewModel::selectHandle, alwaysShow = true) }
        item {
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 4.dp),
            ) {
                TonalPill(
                    stringResource(R.string.add_handle),
                    onClick = { viewModel.addHandle() },
                    enabled = settings.handles.size < HandleIds.MAX_HANDLES,
                )
                OutlinedButton(
                    onClick = { pickTemplate = true },
                    enabled = settings.handles.size < HandleIds.MAX_HANDLES,
                ) { Text(stringResource(R.string.tpl_button)) }
                OutlinedButton(
                    onClick = { handle?.let { viewModel.addHandle(it.id) } },
                    enabled = handle != null && settings.handles.size < HandleIds.MAX_HANDLES,
                ) {
                    Icon(Icons.Rounded.ContentCopy, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.duplicate_handle))
                }
                OutlinedButton(
                    onClick = { handle?.let { viewModel.addHandle(it.id, mirror = true) } },
                    enabled = handle != null && settings.handles.size < HandleIds.MAX_HANDLES,
                ) { Text(stringResource(R.string.duplicate_mirror)) }
            }
            Text(
                stringResource(R.string.handles_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        if (handle == null) return@ScreenList
        val edit: ((HandleConfig) -> HandleConfig) -> Unit = { f -> viewModel.editHandle(handle.id, f) }

        item { SectionHeader(stringResource(R.string.section_this_handle, handle.name)) }
        item {
            GroupCard(GroupPos.FIRST) {
                var name by remember(handle.id) { mutableStateOf(handle.name) }
                OutlinedTextField(
                    value = name,
                    onValueChange = { v -> name = v.take(20); edit { it.copy(name = v.take(20).ifBlank { it.name }) } },
                    label = { Text(stringResource(R.string.handle_name)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.handle_enabled),
                subtitle = stringResource(R.string.handle_enabled_sub),
                checked = handle.enabled,
                onCheckedChange = { v -> edit { it.copy(enabled = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        item {
            GroupCard(GroupPos.LAST) {
                Text(stringResource(R.string.handle_edge), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.edge_left), stringResource(R.string.edge_right)),
                    if (handle.edge == Edge.LEFT) 0 else 1,
                    { i -> edit { it.copy(edge = if (i == 0) Edge.LEFT else Edge.RIGHT) } },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.handle_edge_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_screen)) }
        item {
            val external by com.appname.onehand.core.data.ServiceStatus.state.collectAsStateWithLifecycle()
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.handle_screen), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.screen_phone), stringResource(R.string.screen_external), stringResource(R.string.screen_both)),
                    handle.display.ordinal,
                    { i -> edit { it.copy(display = com.appname.onehand.core.model.HandleDisplay.entries[i]) } },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(if (external.externalDisplays > 0) R.string.screen_external_connected else R.string.screen_external_none) + " " + stringResource(R.string.handle_screen_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_size)) }
        item {
            GroupCard(GroupPos.SINGLE) {
                Text(
                    stringResource(R.string.side_handles_sub, sizeLabel(handle.lengthDp, unit), sizeLabel(handle.thicknessDp, unit)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(8.dp))
                // The length runs along the screen edge, so in percent mode it is a share of the screen height.
                SizeSlider(stringResource(R.string.length), handle.lengthDp, unit, 2..260, { v -> edit { it.copy(lengthDp = v) } }, referenceDp = SizeConversion.NOMINAL_HEIGHT_DP)
                SizeSlider(stringResource(R.string.thickness), handle.thicknessDp, unit, 2..16, { v -> edit { it.copy(thicknessDp = v) } })
                LabeledSlider(stringResource(R.string.height), "${handle.positionPercent}%", handle.positionPercent.toFloat(), { v -> edit { it.copy(positionPercent = v.roundToInt()) } }, 5f..95f)
            }
        }

        item { SectionHeader(stringResource(R.string.section_per_screen)) }
        item {
            val st by com.appname.onehand.core.data.ServiceStatus.state.collectAsStateWithLifecycle()
            // Screens known right now, plus any that already have a saved layout.
            val keys = (st.displayKeys + handle.layouts.keys).distinct()
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.per_screen_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (keys.isEmpty()) Text(stringResource(R.string.per_screen_none), style = MaterialTheme.typography.bodyMedium)
                keys.forEach { key ->
                    val custom = handle.layouts[key]
                    val shown = custom ?: handle.layoutFor(key)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(key.replace('x', '×') + if (key in st.displayKeys) "" else " " + stringResource(R.string.per_screen_off), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        androidx.compose.material3.Switch(
                            checked = custom != null,
                            onCheckedChange = { on -> edit { h -> h.copy(layouts = if (on) h.layouts + (key to h.layoutFor(key)) else h.layouts - key) } },
                        )
                    }
                    if (custom != null) {
                        fun set(t: (com.appname.onehand.core.model.HandleLayout) -> com.appname.onehand.core.model.HandleLayout) =
                            edit { h -> h.copy(layouts = h.layouts + (key to t(h.layouts[key] ?: h.layoutFor(key)))) }
                        SizeSlider(stringResource(R.string.length), shown.lengthDp, unit, 2..260, { v -> set { it.copy(lengthDp = v) } }, referenceDp = SizeConversion.NOMINAL_HEIGHT_DP)
                        SizeSlider(stringResource(R.string.thickness), shown.thicknessDp, unit, 2..16, { v -> set { it.copy(thicknessDp = v) } })
                        LabeledSlider(stringResource(R.string.height), "${shown.positionPercent}%", shown.positionPercent.toFloat(), { v -> set { it.copy(positionPercent = v.roundToInt()) } }, 5f..95f)
                    }
                }
            }
        }

        item { SectionHeader(stringResource(R.string.section_look)) }
        item {
            val shapeColor = handleColor(handle, MaterialTheme.colorScheme)
            GroupCard(GroupPos.FIRST) {
                Text(stringResource(R.string.shape), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                HandleShape.entries.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        row.forEach { shape ->
                            ShapeTile(
                                shape = shape,
                                selected = handle.shape == shape,
                                color = shapeColor,
                                onClick = { edit { it.copy(shape = shape) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.color), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val modes = listOf(HandleColorMode.THEME, HandleColorMode.ACCENT, HandleColorMode.CONTRAST)
                    SegmentedPills(
                        options = listOf(stringResource(R.string.color_theme), stringResource(R.string.color_accent), stringResource(R.string.color_contrast)),
                        selectedIndex = modes.indexOf(handle.colorMode),
                        onSelect = { i -> edit { it.copy(colorMode = modes[i]) } },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    DashedCircleButton(
                        onClick = { pickColor = true },
                        contentDescription = stringResource(R.string.handle_color_custom),
                        size = 44.dp,
                        fill = if (handle.colorMode == HandleColorMode.CUSTOM) Color(handle.customColor) else null,
                    )
                }
            }
        }
        item {
            SliderRow(
                title = stringResource(R.string.visibility),
                valueLabel = "${handle.opacity}%",
                value = handle.opacity.toFloat(),
                onValueChange = { v -> edit { it.copy(opacity = v.roundToInt()) } },
                range = 5f..100f,
                pos = GroupPos.LAST,
            )
        }

        item { SectionHeader(stringResource(R.string.section_keyboard)) }
        item {
            SwitchRow(
                title = stringResource(R.string.above_keyboard),
                subtitle = stringResource(R.string.above_keyboard_sub),
                checked = settings.stayAboveKeyboard,
                onCheckedChange = { v -> viewModel.edit { it.copy(stayAboveKeyboard = v) } },
            )
        }

        item { SectionHeader(stringResource(R.string.section_open_behavior)) }
        item {
            SwitchRow(
                title = stringResource(R.string.sticky),
                subtitle = stringResource(R.string.sticky_sub),
                checked = settings.stickyMode,
                onCheckedChange = { v -> viewModel.edit { it.copy(stickyMode = v) } },
                pos = GroupPos.FIRST,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.close_after),
                subtitle = stringResource(R.string.close_after_sub),
                checked = settings.closePieAfterAction,
                onCheckedChange = { v -> viewModel.edit { it.copy(closePieAfterAction = v) } },
                pos = GroupPos.LAST,
                enabled = settings.stickyMode,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.swipe_opens), subtitle = stringResource(R.string.swipe_opens_sub),
                checked = handle.swipeOpens,
                onCheckedChange = { v -> viewModel.editHandle(handle.id) { it.copy(swipeOpens = v) } },
                pos = GroupPos.FIRST,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.swipe_to_system), subtitle = stringResource(R.string.swipe_to_system_sub),
                checked = handle.swipeToSystem,
                onCheckedChange = { v -> viewModel.editHandle(handle.id) { it.copy(swipeToSystem = v) } },
                pos = GroupPos.LAST,
                enabled = !handle.swipeOpens,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.swipe_release), subtitle = stringResource(R.string.swipe_release_sub),
                checked = handle.swipeLaunchOnRelease,
                onCheckedChange = { v -> viewModel.editHandle(handle.id) { it.copy(swipeLaunchOnRelease = v) } },
                pos = GroupPos.SINGLE,
                enabled = handle.swipeOpens,
            )
        }
        item {
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.swipe_ring), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.swipe_ring_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                val ref = handle.swipeRef()
                val resolver = rememberUiDeps().resolver()
                var pickSwipe by remember { mutableStateOf(false) }
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(
                        selected = ref.isNone,
                        onClick = { viewModel.editHandle(handle.id) { it.copy(swipeRing = "", swipeAction = ActionRef.None) } },
                        label = { Text(stringResource(R.string.swipe_ring_pie)) },
                    )
                    settings.rings.forEach { r ->
                        androidx.compose.material3.FilterChip(
                            selected = ref.kind == com.appname.onehand.core.model.ActionKind.RING && ref.id == r.id,
                            onClick = { viewModel.editHandle(handle.id) { it.copy(swipeRing = "", swipeAction = ActionRef.ring(r.id)) } },
                            label = { Text(r.name) },
                        )
                    }
                    listOf(
                        com.appname.onehand.core.model.ActionIds.QUICK_VOLUME to R.string.swipe_volume,
                        com.appname.onehand.core.model.ActionIds.QUICK_BRIGHTNESS to R.string.swipe_brightness,
                        com.appname.onehand.core.model.ActionIds.QUICK_SLIDERS to R.string.swipe_both_sliders,
                        com.appname.onehand.core.model.ActionIds.QUICK_RING_VOLUME to R.string.swipe_ring_vol,
                        com.appname.onehand.core.model.ActionIds.QUICK_CALL_VOLUME to R.string.swipe_call_vol,
                        com.appname.onehand.core.model.ActionIds.QUICK_COLOR_TEMP to R.string.swipe_temp,
                        com.appname.onehand.core.model.ActionIds.QUICK_FONT to R.string.swipe_font,
                    ).forEach { (qid, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = ref.kind == com.appname.onehand.core.model.ActionKind.ACTION && ref.id == qid,
                            onClick = { viewModel.editHandle(handle.id) { it.copy(swipeRing = "", swipeAction = ActionRef.action(qid)) } },
                            label = { Text(stringResource(label)) },
                        )
                    }
                    androidx.compose.material3.FilterChip(
                        selected = !ref.isNone && ref.kind != com.appname.onehand.core.model.ActionKind.RING && !handle.swipeIsQuickSlider(),
                        onClick = { pickSwipe = true },
                        label = { Text(if (!ref.isNone && ref.kind != com.appname.onehand.core.model.ActionKind.RING && !handle.swipeIsQuickSlider()) resolver.resolve(ref).title else stringResource(R.string.swipe_other)) },
                    )
                }
                if (pickSwipe) ActionPickerSheet(
                    title = stringResource(R.string.swipe_ring), subtitle = handle.name,
                    usedKeys = emptySet(), rings = settings.allRings, allowRings = true,
                    current = ref.takeIf { !it.isNone },
                    onDismiss = { pickSwipe = false },
                    onPick = { picked -> viewModel.editHandle(handle.id) { it.copy(swipeRing = "", swipeAction = picked) } },
                )
            }
        }
        val sectorBar = handle.sectorsEnabled && handle.sectors.any { it.action.kind == com.appname.onehand.core.model.ActionKind.ACTION && it.action.id in com.appname.onehand.core.model.ActionIds.QUICK_SLIDER_IDS }
        if (handle.swipeOpens && (handle.swipeIsQuickSlider() || sectorBar)) item { QuickSliderCard(handle, viewModel) }
        if (handle.swipeOpens) item { SectorsCard(settings, handle, viewModel) }
        // Only a swipe that opens something by itself can also open something else further on.
        val opens = handle.swipeRef().let { ref ->
            !ref.isNone && !handle.swipeIsQuickSlider() &&
                (ref.kind != com.appname.onehand.core.model.ActionKind.RING || settings.allRings.firstOrNull { it.id == ref.id }?.look == com.appname.onehand.core.model.RingLook.GRID)
        }
        if (handle.swipeOpens && !handle.sectorsEnabled && opens) item { LongSwipeCard(settings, handle, viewModel) }
        item { SectionHeader(stringResource(R.string.section_visibility)) }
        item { VisibilityCard(handle, viewModel) }
        item { SectionHeader(stringResource(R.string.section_open_lock)) }
        item {
            GroupCard(GroupPos.SINGLE) {
                LabeledSlider(
                    stringResource(R.string.open_lock),
                    if (handle.openLockMs == 0) stringResource(R.string.open_lock_off) else "${handle.openLockMs} ms",
                    handle.openLockMs.toFloat(),
                    { v -> viewModel.editHandle(handle.id) { it.copy(openLockMs = ((v / 50f).roundToInt() * 50).coerceIn(0, 3000)) } },
                    0f..3000f,
                )
                Text(stringResource(R.string.open_lock_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { SectionHeader(stringResource(R.string.section_gestures)) }
        item { GesturesCard(settings, handle, viewModel) }
        item { SectionHeader(stringResource(R.string.section_presets)) }
        item { PresetsCard(settings, handle, viewModel) }
        item { SectionHeader(stringResource(R.string.section_app_pies)) }
        item { AppPiesCard(settings, handle, viewModel) }

        item { Spacer(Modifier.height(12.dp)) }
        item {
            OutlinedButton(
                onClick = { confirmDelete = true },
                enabled = settings.handles.size > 1,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Delete, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.delete_handle, handle.name))
            }
        }
    }

    if (pickTemplate) {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickTemplate = false },
            title = { Text(stringResource(R.string.tpl_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        Triple(com.appname.onehand.core.model.HandleTemplate.VOLUME, R.string.tpl_volume, R.string.tpl_volume_sub),
                        Triple(com.appname.onehand.core.model.HandleTemplate.RECENTS, R.string.tpl_recents, R.string.tpl_recents_sub),
                        Triple(com.appname.onehand.core.model.HandleTemplate.GRID, R.string.tpl_grid, R.string.tpl_grid_sub),
                        Triple(com.appname.onehand.core.model.HandleTemplate.NESTED, R.string.tpl_nested, R.string.tpl_nested_sub),
                    ).forEach { (t, title, sub) ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                viewModel.addHandleFromTemplate(t, context.getString(title))
                                pickTemplate = false
                            }.padding(vertical = 8.dp),
                        ) {
                            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { pickTemplate = false }) { Text(stringResource(com.appname.onehand.core.ui.R.string.cancel)) } },
        )
    }

    if (pickColor && handle != null) {
        ColorPickerDialog(
            initial = handle.customColor,
            onDismiss = { pickColor = false },
            onPick = { argb ->
                viewModel.editHandle(handle.id) { it.copy(customColor = argb, colorMode = HandleColorMode.CUSTOM) }
                pickColor = false
            },
        )
    }
    if (confirmDelete && handle != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_handle, handle.name)) },
            text = { Text(stringResource(R.string.delete_handle_body)) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteHandle(handle.id); confirmDelete = false }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(com.appname.onehand.core.ui.R.string.cancel)) } },
        )
    }
}

@Composable
private fun ShapeTile(shape: HandleShape, selected: Boolean, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(tileShape)
            .background(if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh)
            .border(2.dp, if (selected) scheme.primary else Color.Transparent, tileShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 36.dp, height = 56.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF0D131B))) {
            HandlePreview(
                shape = shape,
                color = color,
                thicknessDp = 5f,
                alpha = 1f,
                modifier = Modifier.align(Alignment.CenterEnd).size(width = 24.dp, height = 40.dp),
                contrastOutline = false,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(handleShapeNameRes(shape)), style = MaterialTheme.typography.labelMedium)
    }
}

/** A phone outline with every handle at its real size and place; the selected one is outlined. */
@Composable
private fun PhonePreview(settings: AppSettings) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0D131B)),
        contentAlignment = Alignment.Center,
    ) {
        val phoneH = maxHeight - 24.dp
        val phoneW = phoneH * 0.48f
        // The phone outline is the real screen scaled down, so a handle is drawn at its true share of the screen.
        val sizes = rememberSizeContext(settings)
        val context = LocalContext.current
        val (_, screenHeightPx) = displaySizePx(context)
        val screenHeightDp = screenHeightPx / context.resources.displayMetrics.density
        val scale = phoneH.value / screenHeightDp
        Box(
            Modifier
                .size(phoneW, phoneH)
                .clip(RoundedCornerShape(22.dp))
                .border(2.dp, scheme.outline, RoundedCornerShape(22.dp)),
        ) {
            settings.handles.filter { it.enabled }.forEach { h ->
                val len = (sizes.edgeLengthDp(h.lengthDp) * scale).dp
                val top = phoneH * (h.positionPercent / 100f) - len / 2
                val selected = h.id == settings.selectedHandle?.id
                HandlePreview(
                    shape = h.shape,
                    color = handleColor(h, scheme),
                    thicknessDp = (sizes.dp(h.thicknessDp) * scale).coerceAtLeast(1.5f),
                    alpha = if (selected) 1f else h.opacity / 100f * 0.8f,
                    edge = h.edge,
                    contrastOutline = h.colorMode == HandleColorMode.CONTRAST,
                    modifier = Modifier
                        .align(if (h.edge == Edge.LEFT) Alignment.TopStart else Alignment.TopEnd)
                        .offset(y = top)
                        .size(width = 14.dp, height = len),
                )
            }
        }
    }
}


@Composable
private fun PresetsCard(settings: AppSettings, handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    var saving by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var confirmApply by remember { mutableStateOf<Preset?>(null) }
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.presets_hint, handle.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        settings.allPresets.forEach { p ->
            val mine = settings.presets.any { it.id == p.id }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { confirmApply = p }) { Text(stringResource(R.string.preset_apply)) }
                if (mine) TextButton(onClick = { viewModel.deletePreset(p.id) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.preset_delete)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        TonalPill(stringResource(R.string.preset_save), onClick = { name = ""; saving = true })
    }
    if (saving) {
        AlertDialog(
            onDismissRequest = { saving = false },
            title = { Text(stringResource(R.string.preset_save)) },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true, label = { Text(stringResource(R.string.preset_name)) }) },
            confirmButton = { TextButton(onClick = { saving = false; viewModel.savePreset(handle.id, name) }) { Text(stringResource(R.string.preset_save_do)) } },
            dismissButton = { TextButton(onClick = { saving = false }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
    confirmApply?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmApply = null },
            title = { Text(p.name) },
            text = { Text(stringResource(R.string.preset_apply_confirm, handle.name)) },
            confirmButton = { TextButton(onClick = { confirmApply = null; viewModel.applyPreset(handle.id, p.id) }) { Text(stringResource(R.string.preset_apply)) } },
            dismissButton = { TextButton(onClick = { confirmApply = null }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
}

@Composable
private fun AppPiesCard(settings: AppSettings, handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val apps = rememberUiDeps().apps()
    var pickApp by remember { mutableStateOf(false) }
    var pendingPkg by remember { mutableStateOf<String?>(null) }
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.app_pies_hint, handle.name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        handle.appProfiles.entries.sortedBy { apps.label(it.key) ?: it.key }.forEach { (pkg, presetId) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(apps.label(pkg) ?: pkg, style = MaterialTheme.typography.bodyLarge)
                    Text(settings.preset(presetId)?.name ?: "?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { viewModel.setAppPreset(handle.id, pkg, null) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.preset_delete)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        TonalPill(stringResource(R.string.app_pie_add), onClick = { pickApp = true })
    }
    if (pickApp) {
        var query by remember { mutableStateOf("") }
        var list by remember { mutableStateOf<List<com.appname.onehand.core.actions.AppEntry>>(emptyList()) }
        androidx.compose.runtime.LaunchedEffect(Unit) { list = apps.launchable() }
        AlertDialog(
            onDismissRequest = { pickApp = false },
            title = { Text(stringResource(R.string.app_pie_pick_app)) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(stringResource(R.string.search)) }, modifier = Modifier.fillMaxWidth())
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.height(320.dp)) {
                        items(list.filter { it.label.contains(query, ignoreCase = true) }.distinctBy { it.packageName }) { a ->
                            Text(
                                a.label,
                                Modifier.fillMaxWidth().clickable { pickApp = false; pendingPkg = a.packageName }.padding(vertical = 12.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickApp = false }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
    pendingPkg?.let { pkg ->
        AlertDialog(
            onDismissRequest = { pendingPkg = null },
            title = { Text(stringResource(R.string.app_pie_pick_pie, apps.label(pkg) ?: pkg)) },
            text = {
                Column {
                    settings.allPresets.forEach { p ->
                        Text(
                            p.name,
                            Modifier.fillMaxWidth().clickable { pendingPkg = null; viewModel.setAppPreset(handle.id, pkg, p.id) }.padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pendingPkg = null }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
}


@Composable
private fun GesturesCard(settings: AppSettings, handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val resolver = rememberUiDeps().resolver()
    var picking by remember { mutableStateOf<HandleGesture?>(null) }
    val labels = mapOf(
        HandleGesture.TAP to R.string.gesture_tap,
        HandleGesture.DOUBLE_TAP to R.string.gesture_double_tap,
        HandleGesture.LONG_PRESS to R.string.gesture_long_press,
        HandleGesture.SWIPE_UP to R.string.gesture_swipe_up,
        HandleGesture.SWIPE_DOWN to R.string.gesture_swipe_down,
    )
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.gestures_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        HandleGesture.entries.forEach { g ->
            val ref = handle.gestures[g]
            Row(Modifier.fillMaxWidth().clickable { picking = g }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(labels.getValue(g)), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        if (ref.isNone) stringResource(R.string.gesture_none) else resolver.resolve(ref).title,
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!(ref.kind == com.appname.onehand.core.model.ActionKind.ACTION && ref.id == com.appname.onehand.core.model.ActionIds.OPEN_PIE)) {
                    TextButton(onClick = { viewModel.editHandle(handle.id) { it.copy(gestures = it.gestures.with(g, ActionRef.action(com.appname.onehand.core.model.ActionIds.OPEN_PIE))) } }) {
                        Text(stringResource(R.string.gesture_open_pie))
                    }
                }
                if (!ref.isNone) {
                    TextButton(onClick = { viewModel.editHandle(handle.id) { it.copy(gestures = it.gestures.with(g, ActionRef.None)) } }) {
                        Icon(Icons.Rounded.Delete, stringResource(R.string.preset_delete))
                    }
                }
            }
        }
    }
    picking?.let { g ->
        ActionPickerSheet(
            title = stringResource(labels.getValue(g)), subtitle = handle.name,
            usedKeys = emptySet(), rings = settings.allRings, allowRings = true,
            current = handle.gestures[g].takeIf { !it.isNone },
            onDismiss = { picking = null },
            onPick = { ref -> viewModel.editHandle(handle.id) { it.copy(gestures = it.gestures.with(g, ref)) } },
        )
    }
}

/** Where this handle shows: on which screens of the phone and in which apps. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VisibilityCard(handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val apps = rememberUiDeps().apps()
    val st by com.appname.onehand.core.data.ServiceStatus.state.collectAsStateWithLifecycle()
    var pickApp by remember { mutableStateOf(false) }
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.visibility_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.visibility_screens), style = MaterialTheme.typography.titleSmall)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.FilterChip(
                selected = handle.onlyScreens.isEmpty(),
                onClick = { viewModel.editHandle(handle.id) { it.copy(onlyScreens = emptyList()) } },
                label = { Text(stringResource(R.string.visibility_all)) },
            )
            (st.displayKeys + handle.onlyScreens).distinct().forEach { key ->
                androidx.compose.material3.FilterChip(
                    selected = key in handle.onlyScreens,
                    onClick = { viewModel.editHandle(handle.id) { h -> h.copy(onlyScreens = if (key in h.onlyScreens) h.onlyScreens - key else h.onlyScreens + key) } },
                    label = { Text(key.replace('x', '×')) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.visibility_apps), style = MaterialTheme.typography.titleSmall)
        if (handle.onlyApps.isEmpty()) Text(stringResource(R.string.visibility_all_apps), style = MaterialTheme.typography.bodySmall)
        handle.onlyApps.forEach { pkg ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(apps.label(pkg) ?: pkg, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { viewModel.editHandle(handle.id) { it.copy(onlyApps = it.onlyApps - pkg) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.preset_delete)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        TonalPill(stringResource(R.string.visibility_add_app), onClick = { pickApp = true })
    }
    if (pickApp) {
        var query by remember { mutableStateOf("") }
        var list by remember { mutableStateOf<List<com.appname.onehand.core.actions.AppEntry>>(emptyList()) }
        androidx.compose.runtime.LaunchedEffect(Unit) { list = apps.launchable() }
        AlertDialog(
            onDismissRequest = { pickApp = false },
            title = { Text(stringResource(R.string.app_pie_pick_app)) },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(stringResource(R.string.search)) }, modifier = Modifier.fillMaxWidth())
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.height(320.dp)) {
                        items(list.filter { it.label.contains(query, ignoreCase = true) }.distinctBy { it.packageName }) { a ->
                            Text(
                                a.label,
                                Modifier.fillMaxWidth().clickable {
                                    pickApp = false
                                    viewModel.editHandle(handle.id) { if (a.packageName in it.onlyApps) it else it.copy(onlyApps = it.onlyApps + a.packageName) }
                                }.padding(vertical = 12.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickApp = false }) { Text(stringResource(R.string.cancel_action)) } },
        )
    }
}

@Composable
private fun QuickSliderCard(handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val q = com.appname.onehand.core.model.BarMath.effective(handle.quickSlider)
    fun edit(t: (com.appname.onehand.core.model.QuickSliderLook) -> com.appname.onehand.core.model.QuickSliderLook) =
        viewModel.editHandle(handle.id) { it.copy(quickSlider = t(com.appname.onehand.core.model.BarMath.effective(it.quickSlider)).copy(custom = true)) }
    var pickColor by remember { mutableStateOf(false) }
    val tool by ServiceStatus.barTool.collectAsStateWithLifecycle()
    val previewing = tool?.mode == ServiceStatus.BarToolMode.PREVIEW
    val fixed = q.place == com.appname.onehand.core.model.BarPlace.FIXED
    val flat = q.style == com.appname.onehand.core.model.SliderStyle.HORIZONTAL
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.ql_title), style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ql_preview), Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = previewing,
                onCheckedChange = { on -> ServiceStatus.setBarTool(if (on) ServiceStatus.BarTool(handle.id, ServiceStatus.BarToolMode.PREVIEW) else null) },
            )
        }
        OutlinedButton(
            onClick = { ServiceStatus.setBarTool(ServiceStatus.BarTool(handle.id, ServiceStatus.BarToolMode.EDIT)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.ql_drag_edit)) }
        Text(stringResource(R.string.ql_place), style = MaterialTheme.typography.titleSmall)
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                com.appname.onehand.core.model.BarPlace.AT_FINGER to R.string.ql_at_finger,
                com.appname.onehand.core.model.BarPlace.FOLLOW to R.string.ql_follow,
                com.appname.onehand.core.model.BarPlace.FIXED to R.string.ql_fixed,
            ).forEach { (place, label) ->
                androidx.compose.material3.FilterChip(selected = q.place == place, onClick = { edit { it.copy(place = place) } }, label = { Text(stringResource(label)) })
            }
            androidx.compose.material3.FilterChip(selected = !flat, onClick = { edit { it.copy(style = com.appname.onehand.core.model.SliderStyle.VERTICAL) } }, label = { Text(stringResource(R.string.ql_vertical)) })
            androidx.compose.material3.FilterChip(selected = flat, onClick = { edit { it.copy(style = com.appname.onehand.core.model.SliderStyle.HORIZONTAL) } }, label = { Text(stringResource(R.string.ql_horizontal)) })
        }
        if (fixed) {
            LabeledSlider(stringResource(R.string.ql_x), "${q.xPercent}%", q.xPercent.toFloat(), { v -> edit { it.copy(xPercent = v.roundToInt()) } }, 0f..100f)
            LabeledSlider(stringResource(R.string.ql_y), "${q.yPercent}%", q.yPercent.toFloat(), { v -> edit { it.copy(yPercent = v.roundToInt()) } }, 0f..100f)
        } else {
            LabeledSlider(
                stringResource(R.string.ql_finger_gap), if (q.edgeGapDp < 0) stringResource(R.string.ql_gap_auto) else "${q.edgeGapDp} dp", q.edgeGapDp.toFloat(),
                { v -> edit { it.copy(edgeGapDp = v.roundToInt()) } }, -1f..200f,
            )
            LabeledSlider(stringResource(R.string.ql_shift), "${q.shiftDp} dp", q.shiftDp.toFloat(), { v -> edit { it.copy(shiftDp = (v / 5f).roundToInt() * 5) } }, -300f..300f)
        }
        LabeledSlider(stringResource(R.string.ql_length), "${q.lengthPercent}%", q.lengthPercent.toFloat(), { v -> edit { it.copy(lengthPercent = (v / 5f).roundToInt() * 5) } }, 20f..400f)
        LabeledSlider(stringResource(R.string.ql_thickness), "${q.thicknessPercent}%", q.thicknessPercent.toFloat(), { v -> edit { it.copy(thicknessPercent = (v / 5f).roundToInt() * 5) } }, 40f..300f)
        LabeledSlider(stringResource(R.string.ql_speed), "${q.speedPercent}%", q.speedPercent.toFloat(), { v -> edit { it.copy(speedPercent = (v / 25f).roundToInt() * 25) } }, 25f..400f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ql_percent), Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = q.showPercent, onCheckedChange = { on -> edit { it.copy(showPercent = on) } })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { pickColor = true }) { Text(stringResource(R.string.ql_color)) }
            if (q.color != 0L) androidx.compose.material3.TextButton(onClick = { edit { it.copy(color = 0L) } }) { Text(stringResource(R.string.ql_color_theme)) }
        }
        Text(stringResource(R.string.ql_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (pickColor) ColorPickerDialog(
        initial = if (q.color != 0L) q.color else 0xFFA8D1FF,
        onDismiss = { pickColor = false },
        onPick = { argb -> edit { it.copy(color = argb) }; pickColor = false },
    )
}

/** A second thing for a swipe that goes on further. */
@Composable
private fun LongSwipeCard(settings: com.appname.onehand.core.model.AppSettings, handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val resolver = rememberUiDeps().resolver()
    var picking by remember { mutableStateOf(false) }
    GroupCard(GroupPos.SINGLE) {
        Text(stringResource(R.string.ls_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.ls_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (handle.longSwipeAction.isNone) stringResource(R.string.sec_choose) else resolver.resolve(handle.longSwipeAction).title)
        }
        if (!handle.longSwipeAction.isNone) {
            androidx.compose.material3.TextButton(onClick = { viewModel.editHandle(handle.id) { it.copy(longSwipeAction = ActionRef.None) } }) { Text(stringResource(R.string.sec_remove)) }
            LabeledSlider(
                stringResource(R.string.ls_distance), "${handle.longSwipePercent}%", handle.longSwipePercent.toFloat(),
                { v -> viewModel.editHandle(handle.id) { it.copy(longSwipePercent = v.roundToInt()) } }, 15f..90f,
            )
        }
    }
    if (picking) ActionPickerSheet(
        title = stringResource(R.string.ls_title), subtitle = handle.name,
        usedKeys = emptySet(), rings = settings.allRings, allowRings = true,
        current = handle.longSwipeAction.takeIf { !it.isNone },
        onDismiss = { picking = false },
        onPick = { picked -> viewModel.editHandle(handle.id) { it.copy(longSwipeAction = picked) } },
    )
}

/** Splits the swipe into angled sectors: each one opens its own thing, and a hint by the finger says which. */
@Composable
private fun SectorsCard(settings: com.appname.onehand.core.model.AppSettings, handle: HandleConfig, viewModel: SettingsEditorViewModel) {
    val resolver = rememberUiDeps().resolver()
    var pickFor by remember { mutableStateOf<Int?>(null) }
    var pickLong by remember { mutableStateOf<Int?>(null) }
    fun setSectors(list: List<com.appname.onehand.core.model.SwipeSector>) = viewModel.editHandle(handle.id) { it.copy(sectors = list) }
    GroupCard(GroupPos.SINGLE) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.sec_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.sec_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(
                checked = handle.sectorsEnabled,
                onCheckedChange = { v ->
                    viewModel.editHandle(handle.id) {
                        it.copy(sectorsEnabled = v, sectors = if (v && it.sectors.isEmpty()) com.appname.onehand.core.model.SwipeSectors.evenSplit(3) else it.sectors)
                    }
                },
            )
        }
        if (handle.sectorsEnabled) {
            val colors = listOf(Color(0xFF4F8CFF), Color(0xFF2EC4A0), Color(0xFFFFB020), Color(0xFFE5547A), Color(0xFF9B6CFF), Color(0xFF6C7A89))
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(110.dp).padding(vertical = 6.dp)) {
                val r = size.height * 0.95f
                val c = androidx.compose.ui.geometry.Offset(0f, size.height / 2f)
                handle.sectors.forEachIndexed { i, s ->
                    drawArc(
                        color = colors[i % colors.size].copy(alpha = if (s.action.isNone) 0.25f else 0.8f),
                        startAngle = -s.toDeg.toFloat(), sweepAngle = (s.toDeg - s.fromDeg).toFloat(), useCenter = true,
                        topLeft = androidx.compose.ui.geometry.Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                    )
                }
            }
            LabeledSlider(
                stringResource(R.string.sec_distance), "${handle.sectorDistancePercent}%", handle.sectorDistancePercent.toFloat(),
                { v -> viewModel.editHandle(handle.id) { it.copy(sectorDistancePercent = v.roundToInt().coerceIn(5, 70)) } }, 5f..70f,
            )
            Text(stringResource(R.string.sec_distance_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.sec_diagram), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 4).forEach { n ->
                    OutlinedButton(onClick = { setSectors(com.appname.onehand.core.model.SwipeSectors.evenSplit(n).mapIndexed { i, s -> s.copy(action = handle.sectors.getOrNull(i)?.action ?: ActionRef.None) }) }) {
                        Text(stringResource(R.string.sec_split, n))
                    }
                }
                OutlinedButton(
                    onClick = { setSectors(handle.sectors + com.appname.onehand.core.model.SwipeSector(-90, 90)) },
                    enabled = handle.sectors.size < 6,
                ) { Text(stringResource(R.string.sec_add)) }
            }
            handle.sectors.forEachIndexed { i, s ->
                Column(Modifier.padding(top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(14.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors[i % colors.size]))
                        Text(stringResource(R.string.sec_n, i + 1, s.fromDeg, s.toDeg), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        androidx.compose.material3.TextButton(onClick = { setSectors(handle.sectors.filterIndexed { j, _ -> j != i }) }) { Text(stringResource(R.string.sec_remove)) }
                    }
                    LabeledSlider(
                        stringResource(R.string.sec_from), "${s.fromDeg}°", s.fromDeg.toFloat(),
                        { v -> setSectors(handle.sectors.mapIndexed { j, x -> if (j == i) x.copy(fromDeg = v.roundToInt().coerceAtMost(x.toDeg - 1)) else x }) }, -90f..89f,
                    )
                    LabeledSlider(
                        stringResource(R.string.sec_to), "${s.toDeg}°", s.toDeg.toFloat(),
                        { v -> setSectors(handle.sectors.mapIndexed { j, x -> if (j == i) x.copy(toDeg = v.roundToInt().coerceAtLeast(x.fromDeg + 1)) else x }) }, -89f..90f,
                    )
                    OutlinedButton(onClick = { pickFor = i }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (s.action.isNone) stringResource(R.string.sec_choose) else resolver.resolve(s.action).title)
                    }
                    val isPie = s.action.kind == com.appname.onehand.core.model.ActionKind.ACTION && s.action.id == com.appname.onehand.core.model.ActionIds.OPEN_PIE
                    androidx.compose.material3.FilterChip(
                        selected = isPie,
                        onClick = { setSectors(handle.sectors.mapIndexed { j, x -> if (j == i) x.copy(action = ActionRef.action(com.appname.onehand.core.model.ActionIds.OPEN_PIE)) else x }) },
                        label = { Text(stringResource(R.string.sec_normal_pie)) },
                    )
                    val barOrPie = s.action.kind == com.appname.onehand.core.model.ActionKind.ACTION &&
                        (s.action.id == com.appname.onehand.core.model.ActionIds.OPEN_PIE || s.action.id in com.appname.onehand.core.model.ActionIds.QUICK_SLIDER_IDS)
                    if (!s.action.isNone && !barOrPie) Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.TextButton(onClick = { pickLong = i }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.sec_long, if (s.longAction.isNone) "—" else resolver.resolve(s.longAction).title))
                        }
                        if (!s.longAction.isNone) androidx.compose.material3.TextButton(onClick = { setSectors(handle.sectors.mapIndexed { j, x -> if (j == i) x.copy(longAction = ActionRef.None) else x }) }) {
                            Text(stringResource(R.string.sec_remove))
                        }
                    }
                }
            }
            if (handle.sectors.any { !it.longAction.isNone }) LabeledSlider(
                stringResource(R.string.ls_distance), "${handle.longSwipePercent}%", handle.longSwipePercent.toFloat(),
                { v -> viewModel.editHandle(handle.id) { it.copy(longSwipePercent = v.roundToInt()) } }, 15f..90f,
            )
            OutlinedButton(
                onClick = { ServiceStatus.setBarTool(ServiceStatus.BarTool(handle.id, ServiceStatus.BarToolMode.TRY)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.sec_try)) }
            Text(stringResource(R.string.sec_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        }
    }
    pickLong?.let { idx ->
        ActionPickerSheet(
            title = stringResource(R.string.ls_title), subtitle = handle.name,
            usedKeys = emptySet(), rings = settings.allRings, allowRings = true,
            current = handle.sectors.getOrNull(idx)?.longAction?.takeIf { !it.isNone },
            onDismiss = { pickLong = null },
            onPick = { picked -> setSectors(handle.sectors.mapIndexed { j, x -> if (j == idx) x.copy(longAction = picked) else x }) },
        )
    }
    pickFor?.let { idx ->
        ActionPickerSheet(
            title = stringResource(R.string.sec_title), subtitle = handle.name,
            usedKeys = emptySet(), rings = settings.allRings, allowRings = true,
            current = handle.sectors.getOrNull(idx)?.action?.takeIf { !it.isNone },
            onDismiss = { pickFor = null },
            onPick = { picked -> setSectors(handle.sectors.mapIndexed { j, x -> if (j == idx) x.copy(action = picked) else x }) },
        )
    }
}
