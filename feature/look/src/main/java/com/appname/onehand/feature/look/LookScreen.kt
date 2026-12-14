package com.appname.onehand.feature.look

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.CenterContent
import com.appname.onehand.core.model.ColorSource
import com.appname.onehand.core.model.ColorStyle
import com.appname.onehand.core.model.OpenAnimation
import com.appname.onehand.core.model.PieThemeId
import com.appname.onehand.core.model.SoundMode
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.components.ColorPickerDialog
import com.appname.onehand.core.ui.components.ColorSwatch
import com.appname.onehand.core.ui.components.ExpandableCard
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.HandleSelector
import com.appname.onehand.core.ui.components.LabeledSlider
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SliderRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.pie.ThemeThumbnail
import com.appname.onehand.core.ui.pie.themeNameRes
import com.appname.onehand.core.ui.SizeSlider
import com.appname.onehand.core.ui.rememberUiDeps
import com.appname.onehand.core.ui.sizeLabel
import kotlin.math.roundToInt

private enum class ColorTarget { HIGHLIGHT, BACKGROUND }

fun animationRes(a: OpenAnimation): Int = when (a) {
    OpenAnimation.FAN -> R.string.anim_fan
    OpenAnimation.POP -> R.string.anim_pop
    OpenAnimation.SLIDE -> R.string.anim_slide
    OpenAnimation.FADE -> R.string.anim_fade
    OpenAnimation.BOUNCE -> R.string.anim_bounce
    OpenAnimation.SPIN -> R.string.anim_spin
}

fun styleRes(s: ColorStyle): Int = when (s) {
    ColorStyle.TONAL -> R.string.style_tonal
    ColorStyle.VIBRANT -> R.string.style_vibrant
    ColorStyle.NEUTRAL -> R.string.style_neutral
}

fun centerRes(c: CenterContent): Int = when (c) {
    CenterContent.CLOCK -> R.string.center_clock
    CenterContent.BATTERY -> R.string.center_option_battery
    CenterContent.NOTHING -> R.string.center_nothing
    CenterContent.NOW_PLAYING -> R.string.center_now_playing
    CenterContent.CUSTOM_TEXT -> R.string.center_custom
}

fun soundRes(s: SoundMode): Int = when (s) {
    SoundMode.OFF -> R.string.sound_off
    SoundMode.SOFT_TICK -> R.string.sound_soft
    SoundMode.CLICK -> R.string.sound_click
    SoundMode.CUSTOM -> R.string.sound_custom
}

@Composable
fun LookScreen(viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val context = LocalContext.current
    val theme = settings.pieTheme
    val themeName = stringResource(themeNameRes(theme))
    val c = settings.customization(theme)
    val unit = settings.sizeUnit
    var colorTarget by remember { mutableStateOf<ColorTarget?>(null) }

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.edit { it.copy(customSoundUri = uri.toString(), soundMode = SoundMode.CUSTOM) }
        }
    }

    ScreenList {
        item { ScreenHeader(stringResource(R.string.look_title), stringResource(R.string.look_subtitle)) }
        item { HandleSelector(settings, viewModel::selectHandle) }
        item { LivePiePreview(settings) }

        item { SectionHeader(stringResource(R.string.section_theme)) }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                items(PieThemeId.entries) { id ->
                    ThemeThumbnail(
                        settings = settings,
                        theme = id,
                        selected = id == theme,
                        label = stringResource(themeNameRes(id)),
                        onClick = { viewModel.edit { it.copy(pieTheme = id) } },
                    )
                }
            }
        }

        item { SectionHeader(stringResource(R.string.section_customize, themeName)) }
        item {
            val colorSub = stringResource(if (c.colorSource == ColorSource.APP_THEME) R.string.color_app else R.string.color_custom) +
                " · " + stringResource(styleRes(c.colorStyle))
            ExpandableCard(stringResource(R.string.card_color), colorSub, GroupPos.FIRST, Icons.Rounded.Palette) {
                SegmentedPills(
                    listOf(stringResource(R.string.color_app), stringResource(R.string.color_custom)),
                    c.colorSource.ordinal,
                    { i -> viewModel.editTheme(theme) { it.copy(colorSource = ColorSource.entries[i]) } },
                )
                SegmentedPills(
                    ColorStyle.entries.map { stringResource(styleRes(it)) },
                    c.colorStyle.ordinal,
                    { i -> viewModel.editTheme(theme) { it.copy(colorStyle = ColorStyle.entries[i]) } },
                )
                if (c.colorSource == ColorSource.CUSTOM) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.color_highlight), modifier = Modifier.weight(1f))
                        ColorSwatch(Color(c.highlightColor), false, { colorTarget = ColorTarget.HIGHLIGHT }, stringResource(R.string.color_highlight), size = 32.dp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.color_background), modifier = Modifier.weight(1f))
                        ColorSwatch(Color(c.backgroundColor), false, { colorTarget = ColorTarget.BACKGROUND }, stringResource(R.string.color_background), size = 32.dp)
                    }
                }
            }
        }
        item {
            ExpandableCard(
                stringResource(R.string.card_shape),
                stringResource(R.string.shape_sub, c.holePercent, sizeLabel(c.cornerDp, unit)),
                GroupPos.MIDDLE, Icons.Rounded.Category,
            ) {
                LabeledSlider(stringResource(R.string.shape_hole), "${c.holePercent}%", c.holePercent.toFloat(), { v -> viewModel.editTheme(theme) { it.copy(holePercent = v.roundToInt()) } }, 10f..70f)
                SizeSlider(stringResource(R.string.shape_corners), c.cornerDp, unit, 0..32, { v -> viewModel.editTheme(theme) { it.copy(cornerDp = v) } })
                SizeSlider(stringResource(R.string.shape_gap), c.gapDp, unit, 0..12, { v -> viewModel.editTheme(theme) { it.copy(gapDp = v) } })
            }
        }
        item {
            ExpandableCard(
                stringResource(R.string.card_surface),
                stringResource(R.string.surface_sub, c.shadowPercent, c.dimPercent),
                GroupPos.MIDDLE, Icons.Rounded.Layers,
            ) {
                LabeledSlider(stringResource(R.string.surface_shadow), "${c.shadowPercent}%", c.shadowPercent.toFloat(), { v -> viewModel.editTheme(theme) { it.copy(shadowPercent = v.roundToInt()) } }, 0f..100f)
                LabeledSlider(stringResource(R.string.surface_dim), "${c.dimPercent}%", c.dimPercent.toFloat(), { v -> viewModel.editTheme(theme) { it.copy(dimPercent = v.roundToInt()) } }, 0f..90f)
            }
        }
        item {
            ExpandableCard(
                stringResource(R.string.card_icons),
                stringResource(R.string.icons_sub, sizeLabel(c.iconSizeDp, unit)),
                GroupPos.MIDDLE, Icons.Rounded.Apps,
            ) {
                SizeSlider(stringResource(R.string.icons_size), c.iconSizeDp, unit, 16..40, { v -> viewModel.editTheme(theme) { it.copy(iconSizeDp = v) } })
                LabeledSlider(
                    stringResource(R.string.icons_text_scale),
                    if (c.textScalePercent == 100) stringResource(R.string.icons_text_auto) else "${c.textScalePercent}%",
                    c.textScalePercent.toFloat(),
                    { v -> viewModel.editTheme(theme) { it.copy(textScalePercent = (v / 5f).roundToInt() * 5) } }, 50f..220f,
                )
                Text(
                    stringResource(R.string.icons_text_scale_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().selectable(selected = c.showLabels, role = Role.Switch) {
                        viewModel.editTheme(theme) { it.copy(showLabels = !it.showLabels) }
                    },
                ) {
                    Text(stringResource(R.string.icons_labels), modifier = Modifier.weight(1f))
                    com.appname.onehand.core.ui.components.AppSwitch(checked = c.showLabels, onCheckedChange = null)
                }
            }
        }
        item {
            ExpandableCard(
                stringResource(R.string.card_motion),
                stringResource(R.string.motion_sub, c.animSpeedPercent, stringResource(animationRes(c.openAnimation))),
                GroupPos.MIDDLE, Icons.Rounded.Speed,
            ) {
                LabeledSlider(stringResource(R.string.motion_speed), "${c.animSpeedPercent}%", c.animSpeedPercent.toFloat(), { v -> viewModel.editTheme(theme) { it.copy(animSpeedPercent = v.roundToInt()) } }, 25f..300f)
                SegmentedPills(
                    OpenAnimation.entries.map { stringResource(animationRes(it)) },
                    c.openAnimation.ordinal,
                    { i -> viewModel.editTheme(theme) { it.copy(openAnimation = OpenAnimation.entries[i]) } },
                )
            }
        }
        if (theme == PieThemeId.GLASS) {
            item {
                ExpandableCard(
                    stringResource(R.string.card_glass),
                    stringResource(R.string.glass_sub, c.glassTransparency, c.glassBlur),
                    GroupPos.MIDDLE, Icons.Rounded.BlurOn,
                    initiallyExpanded = true,
                ) {
                    LabeledSlider(
                        stringResource(R.string.glass_transparency), "${c.glassTransparency}%", c.glassTransparency.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(glassTransparency = v.roundToInt()) } }, 0f..100f,
                    )
                    LabeledSlider(
                        stringResource(R.string.glass_blur), "${c.glassBlur}%", c.glassBlur.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(glassBlur = v.roundToInt()) } }, 0f..100f,
                    )
                    Text(
                        stringResource(R.string.glass_blur_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (theme == PieThemeId.LIST) {
            item {
                ExpandableCard(
                    stringResource(R.string.card_list),
                    stringResource(R.string.list_sub, sizeLabel(c.listWidthDp, unit), sizeLabel(c.listHeightDp, unit), c.listTextSp),
                    GroupPos.MIDDLE, Icons.Rounded.ViewList,
                    initiallyExpanded = true,
                ) {
                    SizeSlider(
                        stringResource(R.string.list_width), c.listWidthDp, unit, 120..320,
                        { v -> viewModel.editTheme(theme) { it.copy(listWidthDp = v) } },
                    )
                    SizeSlider(
                        stringResource(R.string.list_height), c.listHeightDp, unit, 32..84,
                        { v -> viewModel.editTheme(theme) { it.copy(listHeightDp = v) } },
                    )
                    LabeledSlider(
                        stringResource(R.string.list_text), "${c.listTextSp} sp", c.listTextSp.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listTextSp = v.roundToInt()) } }, 11f..24f,
                    )
                    SizeSlider(
                        stringResource(R.string.list_edge), c.listEdgeDistanceDp, unit, 24..120,
                        { v -> viewModel.editTheme(theme) { it.copy(listEdgeDistanceDp = v) } },
                    )
                    InlineSwitch(stringResource(R.string.list_show_buttons), c.listShowButtons) { v ->
                        viewModel.editTheme(theme) { it.copy(listShowButtons = v) }
                    }
                    InlineSwitch(stringResource(R.string.list_show_sliders), c.listShowSliders) { v ->
                        viewModel.editTheme(theme) { it.copy(listShowSliders = v) }
                    }
                    Text(
                        stringResource(R.string.list_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                ExpandableCard(
                    stringResource(R.string.card_list_rows), stringResource(R.string.card_list_rows_sub),
                    GroupPos.MIDDLE, Icons.Rounded.ViewList,
                    initiallyExpanded = false,
                ) {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                        listOf(
                            com.appname.onehand.core.model.ListPreset.COMPACT to R.string.lp_compact, com.appname.onehand.core.model.ListPreset.CARDS to R.string.lp_cards,
                            com.appname.onehand.core.model.ListPreset.PILLS to R.string.lp_pills, com.appname.onehand.core.model.ListPreset.MINIMAL to R.string.lp_minimal,
                            com.appname.onehand.core.model.ListPreset.OUTLINED to R.string.lp_outlined,
                        ).forEach { (p, label) ->
                            androidx.compose.material3.AssistChip(
                                onClick = { viewModel.editTheme(theme) { com.appname.onehand.core.model.ListPresets.apply(it, p) } },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                        listOf(0 to R.string.la_touch, 1 to R.string.la_center, 2 to R.string.la_top, 3 to R.string.la_bottom).forEach { (a, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = c.listAnchor == a,
                                onClick = { viewModel.editTheme(theme) { it.copy(listAnchor = a) } },
                                label = { Text(stringResource(label)) },
                            )
                        }
                    }
                    LabeledSlider(
                        stringResource(R.string.list_button_cols), "${c.listButtonColumns}", c.listButtonColumns.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listButtonColumns = v.roundToInt()) } }, 2f..6f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_slider_height), "${c.listSliderHeightPercent}%", c.listSliderHeightPercent.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listSliderHeightPercent = (v / 5f).roundToInt() * 5) } }, 50f..120f,
                    )
                    Text(stringResource(R.string.list_touch_title), style = MaterialTheme.typography.titleSmall)
                    LabeledSlider(
                        stringResource(R.string.list_sticky), "${c.listStickyPercent}%", c.listStickyPercent.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listStickyPercent = (v / 5f).roundToInt() * 5) } }, 0f..60f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_dead_zone), "${c.listDeadZoneDp}", c.listDeadZoneDp.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listDeadZoneDp = v.roundToInt()) } }, 0f..14f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_guard), if (c.listReleaseGuardMs == 0) stringResource(R.string.list_auto_off) else "${c.listReleaseGuardMs} ms", c.listReleaseGuardMs.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listReleaseGuardMs = (v / 10f).roundToInt() * 10) } }, 0f..400f,
                    )
                    Text(stringResource(R.string.list_touch_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    InlineSwitch(stringResource(R.string.list_icon_right), c.listIconRight) { v -> viewModel.editTheme(theme) { it.copy(listIconRight = v) } }
                    LabeledSlider(
                        stringResource(R.string.list_row_gap), if (c.listRowGapDp < 0) stringResource(R.string.list_auto) else "${c.listRowGapDp}", c.listRowGapDp.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listRowGapDp = v.roundToInt()) } }, -1f..20f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_row_opacity), "${c.listRowOpacityPercent}%", c.listRowOpacityPercent.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listRowOpacityPercent = (v / 5f).roundToInt() * 5) } }, 30f..100f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_border), "${c.listBorderDp}", c.listBorderDp.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listBorderDp = v.roundToInt()) } }, 0f..4f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_grow), "${c.listGrowDp}", c.listGrowDp.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listGrowDp = v.roundToInt()) } }, 0f..8f,
                    )
                    LabeledSlider(
                        stringResource(R.string.list_weight), listOf("Light", "Normal", "Semi-bold", "Bold")[c.listTextWeight.coerceIn(0, 3)], c.listTextWeight.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(listTextWeight = v.roundToInt()) } }, 0f..3f,
                    )
                    InlineSwitch(stringResource(R.string.list_center_text), c.listCenterText) { v -> viewModel.editTheme(theme) { it.copy(listCenterText = v) } }
                    InlineSwitch(stringResource(R.string.list_show_icons), c.listShowIcons) { v -> viewModel.editTheme(theme) { it.copy(listShowIcons = v) } }
                    InlineSwitch(stringResource(R.string.list_icon_tile), c.listIconTile) { v -> viewModel.editTheme(theme) { it.copy(listIconTile = v) } }
                    InlineSwitch(stringResource(R.string.list_accent_bar), c.listAccentBar) { v -> viewModel.editTheme(theme) { it.copy(listAccentBar = v) } }
                    InlineSwitch(stringResource(R.string.list_subtitles), c.listSubtitles) { v -> viewModel.editTheme(theme) { it.copy(listSubtitles = v) } }
                    InlineSwitch(stringResource(R.string.list_dividers), c.listDividers) { v -> viewModel.editTheme(theme) { it.copy(listDividers = v) } }
                    InlineSwitch(stringResource(R.string.btn_auto_colors), c.autoButtonColors) { v -> viewModel.editTheme(theme) { it.copy(autoButtonColors = v) } }
                    LabeledSlider(
                        stringResource(R.string.btn_color_strength), "${c.buttonColorStrength}%", c.buttonColorStrength.toFloat(),
                        { v -> viewModel.editTheme(theme) { it.copy(buttonColorStrength = (v / 5f).roundToInt() * 5) } }, 20f..100f,
                    )
                    Text(stringResource(R.string.btn_colors_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.reset_theme, themeName),
                subtitle = stringResource(R.string.reset_theme_sub),
                pos = GroupPos.LAST,
                trailing = {
                    TonalPill(
                        stringResource(com.appname.onehand.core.ui.R.string.reset),
                        onClick = { viewModel.resetTheme(theme) },
                        enabled = viewModel.isThemeModified(settings, theme),
                    )
                },
            )
        }

        item { SectionHeader(stringResource(R.string.section_every)) }
        item {
            GroupCard(GroupPos.FIRST) {
                SizeSlider(stringResource(R.string.pie_size), settings.pieSizeDp, unit, 120..240, { v -> viewModel.edit { it.copy(pieSizeDp = v) } })
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.fill_edge),
                subtitle = stringResource(R.string.fill_edge_sub),
                checked = settings.fillEdge,
                onCheckedChange = { v -> viewModel.edit { it.copy(fillEdge = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        item {
            ExpandableCard(
                stringResource(R.string.center_title),
                stringResource(centerRes(settings.centerContent)),
                GroupPos.MIDDLE, Icons.Rounded.Schedule,
            ) {
                CenterContent.entries.forEach { option ->
                    RadioRow(stringResource(centerRes(option)), settings.centerContent == option) {
                        viewModel.edit { it.copy(centerContent = option) }
                    }
                }
                if (settings.centerContent == CenterContent.CUSTOM_TEXT) {
                    var text by remember { mutableStateOf(settings.centerCustomText) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v.take(12); viewModel.edit { it.copy(centerCustomText = v.take(12)) } },
                        label = { Text(stringResource(R.string.center_custom_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            ExpandableCard(
                stringResource(R.string.sound_title),
                stringResource(soundRes(settings.soundMode)),
                GroupPos.LAST, Icons.Rounded.MusicNote,
            ) {
                SoundMode.entries.forEach { option ->
                    RadioRow(stringResource(soundRes(option)), settings.soundMode == option) {
                        if (option == SoundMode.CUSTOM && settings.customSoundUri == null) {
                            soundPicker.launch(arrayOf("audio/*"))
                        } else {
                            viewModel.edit { it.copy(soundMode = option) }
                            deps.feedback().playSound(option)
                        }
                    }
                }
                if (settings.soundMode == SoundMode.CUSTOM) {
                    TextButton(onClick = { soundPicker.launch(arrayOf("audio/*")) }) { Text(stringResource(R.string.sound_choose)) }
                }
                if (settings.soundMode != SoundMode.OFF) {
                    LabeledSlider(
                        stringResource(R.string.sound_volume), "${settings.soundVolume}%", settings.soundVolume.toFloat(),
                        { v -> viewModel.edit { it.copy(soundVolume = v.roundToInt()) } }, 0f..100f,
                        onValueChangeFinished = { deps.feedback().playSound() },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }

    colorTarget?.let { target ->
        ColorPickerDialog(
            initial = if (target == ColorTarget.HIGHLIGHT) c.highlightColor else c.backgroundColor,
            onDismiss = { colorTarget = null },
            onPick = { argb ->
                viewModel.editTheme(theme) {
                    if (target == ColorTarget.HIGHLIGHT) it.copy(highlightColor = argb) else it.copy(backgroundColor = argb)
                }
                colorTarget = null
            },
        )
    }
}

@Composable
private fun InlineSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().selectable(selected = checked, role = Role.Switch) { onChange(!checked) },
    ) {
        Text(label, modifier = Modifier.weight(1f))
        com.appname.onehand.core.ui.components.AppSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
