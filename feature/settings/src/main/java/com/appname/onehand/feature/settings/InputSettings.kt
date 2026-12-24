package com.appname.onehand.feature.settings

import com.appname.onehand.core.model.CustomRow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.CursorShape
import com.appname.onehand.core.model.InputProfile
import com.appname.onehand.core.model.KbLayoutId
import com.appname.onehand.core.model.KeyShortcut
import com.appname.onehand.core.model.KeyShortcuts
import com.appname.onehand.core.ui.components.ExpandableCard
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SliderRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.groupPos
import com.appname.onehand.core.ui.picker.ActionPickerSheet
import com.appname.onehand.core.ui.rememberUiDeps
import kotlin.math.roundToInt

private fun layoutNames() = listOf("English", "العربية", "123")

/** Cursor look, extra pad gestures and the default keyboard layout, plus the way into profiles and shortcuts. */
@Composable
fun InputExtrasScreen(onBack: () -> Unit, onProfiles: () -> Unit, onShortcuts: () -> Unit, onSnippets: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    ScreenList {
        item { ScreenHeader(stringResource(R.string.input_title), stringResource(R.string.input_sub), onBack) }

        item {
            SettingRow(
                title = stringResource(R.string.snip_title), subtitle = stringResource(R.string.snip_sub),
                icon = Icons.Rounded.Keyboard, pos = GroupPos.SINGLE, onClick = onSnippets,
            )
        }

        item { SectionHeader(stringResource(R.string.input_cursor)) }
        item {
            GroupCard(GroupPos.FIRST) {
                SegmentedPills(
                    listOf(R.string.cursor_arrow, R.string.cursor_dot, R.string.cursor_ring, R.string.cursor_cross).map { stringResource(it) },
                    s.cursorShape.ordinal,
                    { i -> viewModel.edit { it.copy(cursorShape = CursorShape.entries[i]) } },
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.cursor_trail), subtitle = stringResource(R.string.cursor_trail_sub),
                checked = s.cursorTrail, onCheckedChange = { v -> viewModel.edit { it.copy(cursorTrail = v) } }, pos = GroupPos.LAST,
            )
        }

        item { SectionHeader(stringResource(R.string.input_gestures)) }
        item {
            SwitchRow(
                title = stringResource(R.string.pad_corner_taps), subtitle = stringResource(R.string.pad_corner_taps_sub),
                checked = s.mouseCornerTaps, onCheckedChange = { v -> viewModel.edit { it.copy(mouseCornerTaps = v) } }, pos = GroupPos.FIRST,
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.pad_three_swipe), subtitle = stringResource(R.string.pad_three_swipe_sub),
                checked = s.mouseThreeFingerSwipe, onCheckedChange = { v -> viewModel.edit { it.copy(mouseThreeFingerSwipe = v) } }, pos = GroupPos.LAST,
            )
        }

        item { SectionHeader(stringResource(R.string.pad_section)) }
        item {
            SliderRow(
                title = stringResource(R.string.pad_accel), valueLabel = "${s.mouseAccelerationPercent}%", value = s.mouseAccelerationPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(mouseAccelerationPercent = (v / 5f).roundToInt() * 5) } }, range = 0f..100f,
                subtitle = stringResource(R.string.pad_accel_sub), pos = GroupPos.FIRST,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.pad_opacity), valueLabel = "${s.mousePadOpacityPercent}%", value = s.mousePadOpacityPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(mousePadOpacityPercent = (v / 5f).roundToInt() * 5) } }, range = 30f..100f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.pad_size_preset), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
                SegmentedPills(
                    listOf(R.string.size_small, R.string.size_medium, R.string.size_large).map { stringResource(it) },
                    when { s.mousePadWidthDp <= 260 -> 0; s.mousePadWidthDp <= 340 -> 1; else -> 2 },
                    { i ->
                        val (w, h) = listOf(240 to 160, 300 to 190, 380 to 240)[i]
                        viewModel.edit { it.copy(mousePadWidthDp = w, mousePadHeightDp = h) }
                    },
                )
            }
        }
        item { SwitchRow(stringResource(R.string.pad_tap_click), stringResource(R.string.pad_tap_click_sub), s.mouseTapToClick, { v -> viewModel.edit { it.copy(mouseTapToClick = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.pad_side_row), stringResource(R.string.pad_side_row_sub), s.mouseShowSideRow, { v -> viewModel.edit { it.copy(mouseShowSideRow = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.haptics), null, s.mouseHaptics, { v -> viewModel.edit { it.copy(mouseHaptics = v) } }, pos = GroupPos.LAST) }

        item { SectionHeader(stringResource(R.string.input_keyboard)) }
        item {
            GroupCard(GroupPos.FIRST) {
                Text(stringResource(R.string.kb_default_layout), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
                SegmentedPills(layoutNames(), s.keyboardLayout.ordinal, { i -> viewModel.edit { it.copy(keyboardLayout = KbLayoutId.entries[i]) } })
            }
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.kb_mode), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.ui_auto), stringResource(R.string.kb_mode_phone), stringResource(R.string.kb_mode_pc)),
                    s.keyboardMode.ordinal, { i -> viewModel.edit { it.copy(keyboardMode = com.appname.onehand.core.model.KbMode.entries[i]) } },
                )
                Text(stringResource(R.string.kb_mode_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.kb_width), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = 8.dp))
                val widths = listOf(0, 50, 70, 100)
                SegmentedPills(
                    listOf(stringResource(R.string.ui_auto), "50%", "70%", "100%"),
                    widths.indexOf(widths.minByOrNull { kotlin.math.abs(it - s.keyboardWidthPercent) }),
                    { i -> viewModel.edit { it.copy(keyboardWidthPercent = widths[i]) } },
                )
                Text(stringResource(R.string.kb_width_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        item {
            SliderRow(
                title = stringResource(R.string.kb_key_height), valueLabel = "${s.keyboardKeyHeightDp}dp", value = s.keyboardKeyHeightDp.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(keyboardKeyHeightDp = v.roundToInt()) } }, range = 28f..64f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.kb_opacity), valueLabel = "${s.keyboardOpacityPercent}%", value = s.keyboardOpacityPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(keyboardOpacityPercent = (v / 5f).roundToInt() * 5) } }, range = 30f..100f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.kb_corner), valueLabel = "${s.keyboardCornerDp}dp", value = s.keyboardCornerDp.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(keyboardCornerDp = v.roundToInt()) } }, range = 4f..28f, pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.kb_repeat), valueLabel = "${s.keyboardRepeatDelayMs} ms", value = s.keyboardRepeatDelayMs.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(keyboardRepeatDelayMs = (v / 20f).roundToInt() * 20) } }, range = 200f..800f, pos = GroupPos.MIDDLE,
            )
        }
        item { SwitchRow(stringResource(R.string.kb_show_fn), null, s.keyboardShowFnRow, { v -> viewModel.edit { it.copy(keyboardShowFnRow = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.kb_show_nav), null, s.keyboardShowNavRow, { v -> viewModel.edit { it.copy(keyboardShowNavRow = v) } }, pos = GroupPos.MIDDLE) }
        item { SwitchRow(stringResource(R.string.kb_swap), stringResource(R.string.kb_swap_sub), s.keyboardSwapCapsCtrl, { v -> viewModel.edit { it.copy(keyboardSwapCapsCtrl = v) } }, pos = GroupPos.MIDDLE) }
        item {
            val st = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(s.keyboardExtraKeys) }
            androidx.compose.material3.OutlinedTextField(
                st.value, { v -> st.value = v; viewModel.edit { it.copy(keyboardExtraKeys = v) } },
                androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 2.dp), singleLine = true,
                label = { androidx.compose.material3.Text(stringResource(R.string.kb_extra_keys)) },
            )
        }
        item { CustomRowEditor(s.keyboardCustomRow) { row -> viewModel.edit { it.copy(keyboardCustomRow = row) } } }
        item { SwitchRow(stringResource(R.string.haptics), null, s.keyboardHaptics, { v -> viewModel.edit { it.copy(keyboardHaptics = v) } }, pos = GroupPos.LAST) }

        item { SectionHeader(stringResource(R.string.input_more)) }
        item {
            SettingRow(
                title = stringResource(R.string.profiles_title), subtitle = stringResource(R.string.profiles_count, s.inputProfiles.size),
                icon = Icons.Rounded.Tune, pos = GroupPos.FIRST, onClick = onProfiles, trailing = { com.appname.onehand.core.ui.components.ChevronIcon() },
            )
        }
        item {
            SettingRow(
                title = stringResource(R.string.shortcuts_title), subtitle = stringResource(R.string.shortcuts_count, s.keyShortcuts.size),
                icon = Icons.Rounded.Keyboard, pos = GroupPos.LAST, onClick = onShortcuts, trailing = { com.appname.onehand.core.ui.components.ChevronIcon() },
            )
        }
    }
}

/** Mouse and keyboard feel per app, e.g. a fast pointer for games and a calm one for the browser. */
@Composable
fun InputProfilesScreen(onBack: () -> Unit, onApps: (String) -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    fun update(id: String, t: (InputProfile) -> InputProfile) =
        viewModel.edit { st -> st.copy(inputProfiles = st.inputProfiles.map { if (it.id == id) t(it) else it }) }
    ScreenList {
        item { ScreenHeader(stringResource(R.string.profiles_title), stringResource(R.string.profiles_sub), onBack) }
        item {
            OutlinedButton(
                onClick = {
                    viewModel.edit { st ->
                        val n = st.inputProfiles.size + 1
                        st.copy(inputProfiles = st.inputProfiles + InputProfile("p${System.currentTimeMillis()}", "Profile $n"))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.padding(start = 6.dp)); Text(stringResource(R.string.profile_add)) }
        }
        if (s.inputProfiles.isEmpty()) item { Text(stringResource(R.string.profiles_empty), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        s.inputProfiles.forEachIndexed { i, p ->
            item(key = p.id) {
                val appCount = s.inputProfileByApp.count { it.value == p.id }
                ExpandableCard(
                    title = p.name, subtitle = stringResource(R.string.profile_apps_count, appCount),
                    pos = groupPos(i, s.inputProfiles.size), icon = Icons.Rounded.Mouse,
                ) {
                    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            p.name, { v -> update(p.id) { it.copy(name = v.take(24)) } }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.profile_name)) },
                        )
                        SliderRow(
                            title = stringResource(R.string.mouse_speed), valueLabel = "${p.mouseSpeedPercent}%", value = p.mouseSpeedPercent.toFloat(),
                            onValueChange = { v -> update(p.id) { it.copy(mouseSpeedPercent = (v / 5f).roundToInt() * 5) } }, range = 40f..300f,
                        )
                        SliderRow(
                            title = stringResource(R.string.mouse_scroll_speed), valueLabel = "${p.mouseScrollPercent}%", value = p.mouseScrollPercent.toFloat(),
                            onValueChange = { v -> update(p.id) { it.copy(mouseScrollPercent = (v / 5f).roundToInt() * 5) } }, range = 40f..300f,
                        )
                        SwitchRow(
                            title = stringResource(R.string.mouse_natural), checked = p.mouseNaturalScroll,
                            onCheckedChange = { v -> update(p.id) { it.copy(mouseNaturalScroll = v) } },
                        )
                        SliderRow(
                            title = stringResource(R.string.keyboard_size), valueLabel = "${p.keyboardScalePercent}%", value = p.keyboardScalePercent.toFloat(),
                            onValueChange = { v -> update(p.id) { it.copy(keyboardScalePercent = (v / 5f).roundToInt() * 5) } }, range = 60f..140f,
                        )
                        SegmentedPills(layoutNames(), p.keyboardLayout.ordinal, { k -> update(p.id) { it.copy(keyboardLayout = KbLayoutId.entries[k]) } })
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { onApps(p.id) }) { Text(stringResource(R.string.profile_choose_apps)) }
                            IconButton(onClick = {
                                viewModel.edit { st ->
                                    st.copy(
                                        inputProfiles = st.inputProfiles.filter { it.id != p.id },
                                        inputProfileByApp = st.inputProfileByApp.filterValues { it != p.id },
                                    )
                                }
                            }) { Icon(Icons.Rounded.Delete, stringResource(R.string.profile_delete)) }
                        }
                    }
                }
            }
        }
    }
}

/** Builds the person's own key row: add keys, then move them around or take them out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRowEditor(row: String, onChange: (String) -> Unit) {
    val tokens = CustomRow.tokens(row)
    var picked by remember { mutableStateOf(-1) }
    var typed by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.kb_custom_row), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.kb_custom_row_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // The row reads left to right on the keyboard, whatever the language of the screen.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tokens.forEachIndexed { i, t ->
                    FilterChip(selected = picked == i, onClick = { picked = if (picked == i) -1 else i }, label = { Text(t) })
                }
            }
        }
        if (picked in tokens.indices) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = picked > 0, onClick = { onChange(CustomRow.shift(row, picked, -1)); picked-- }) { Text(stringResource(R.string.kb_custom_left)) }
            OutlinedButton(enabled = picked < tokens.lastIndex, onClick = { onChange(CustomRow.shift(row, picked, 1)); picked++ }) { Text(stringResource(R.string.kb_custom_right)) }
            OutlinedButton(onClick = { onChange(CustomRow.join(tokens.filterIndexed { i, _ -> i != picked })); picked = -1 }) { Text(stringResource(R.string.kb_custom_remove)) }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CustomRow.choices.forEach { name ->
                    AssistChip(enabled = tokens.size < CustomRow.MAX, onClick = { onChange(CustomRow.join(tokens + name)) }, label = { Text(name) })
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(typed, { typed = it.take(12) }, Modifier.weight(1f), singleLine = true, placeholder = { Text("^S") })
            IconButton(
                enabled = typed.isNotBlank() && tokens.size < CustomRow.MAX,
                onClick = { onChange(CustomRow.join(tokens + CustomRow.tokens(typed))); typed = "" },
            ) { Icon(Icons.Rounded.Add, stringResource(R.string.kb_custom_row)) }
        }
    }
}

/** Choose the apps that use one input profile. An app belongs to a single profile. */
@Composable
fun InputProfileAppsScreen(profileId: String, onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val name = s.inputProfiles.firstOrNull { it.id == profileId }?.name.orEmpty()
    AppPickerScreen(
        title = name, subtitle = stringResource(R.string.profile_apps_sub),
        selected = s.inputProfileByApp.filterValues { it == profileId }.keys, onBack = onBack,
        onToggle = { pkg, on ->
            viewModel.edit { st -> st.copy(inputProfileByApp = if (on) st.inputProfileByApp + (pkg to profileId) else st.inputProfileByApp - pkg) }
        },
    )
}

/** Hardware-keyboard shortcuts that run pie actions, e.g. Ctrl+Space opens the pie. */
@Composable
fun KeyShortcutsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val resolver = deps.resolver()
    var capturing by rememberSaveable { mutableStateOf(false) }
    var captured by remember { mutableStateOf<KeyShortcut?>(null) }
    var picking by remember { mutableStateOf(false) }

    if (capturing) CaptureDialog(onDismiss = { capturing = false }, onCaptured = { captured = it; capturing = false; picking = true })
    if (picking) {
        ActionPickerSheet(
            title = stringResource(R.string.shortcut_pick_action), subtitle = captured?.label.orEmpty(),
            usedKeys = s.usedKeys(), rings = s.rings, onDismiss = { picking = false },
            onPick = { ref ->
                captured?.let { c ->
                    val sc = c.copy(action = ref)
                    viewModel.edit { st ->
                        st.copy(keyShortcuts = st.keyShortcuts.filterNot { it.keyCode == sc.keyCode && it.ctrl == sc.ctrl && it.shift == sc.shift && it.alt == sc.alt && it.meta == sc.meta } + sc)
                    }
                }
                picking = false
            },
        )
    }
    ScreenList {
        item { ScreenHeader(stringResource(R.string.shortcuts_title), stringResource(R.string.shortcuts_sub), onBack) }
        item {
            OutlinedButton(onClick = { capturing = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.padding(start = 6.dp)); Text(stringResource(R.string.kbshortcut_add))
            }
        }
        if (s.keyShortcuts.isEmpty()) item { Text(stringResource(R.string.shortcuts_empty), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        s.keyShortcuts.forEachIndexed { i, k ->
            item(key = k.id) {
                GroupCard(groupPos(i, s.keyShortcuts.size)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(k.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            Text(resolver.resolve(k.action, s.rings).title, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { viewModel.edit { st -> st.copy(keyShortcuts = st.keyShortcuts.filter { it.id != k.id }) } }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.shortcut_delete))
                        }
                    }
                }
            }
        }
        item { Text(stringResource(R.string.shortcuts_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp)) }
    }
}

@Composable
private fun CaptureDialog(onDismiss: () -> Unit, onCaptured: (KeyShortcut) -> Unit) {
    val focus = remember { FocusRequester() }
    var last by remember { mutableStateOf<KeyShortcut?>(null) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.shortcut_press)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(72.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp))
                        .focusRequester(focus).focusable()
                        .onPreviewKeyEvent { e ->
                            if (e.type == KeyEventType.KeyDown) {
                                val c = KeyShortcut(
                                    id = "k${System.currentTimeMillis()}", keyCode = e.key.nativeKeyCode,
                                    ctrl = e.isCtrlPressed, shift = e.isShiftPressed, alt = e.isAltPressed, meta = e.isMetaPressed,
                                )
                                if (KeyShortcuts.isValid(c)) last = c
                            }
                            true
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(last?.label ?: "…", style = MaterialTheme.typography.headlineSmall) }
                Text(stringResource(R.string.shortcut_press_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = last != null, onClick = { last?.let(onCaptured) }) { Text(stringResource(R.string.shortcut_use)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
