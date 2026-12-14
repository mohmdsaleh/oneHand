package com.appname.onehand.feature.rings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.model.RingStyle
import com.appname.onehand.core.model.SliderLayout
import com.appname.onehand.core.model.SliderStyle
import com.appname.onehand.core.model.SliderTarget
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.components.ChevronIcon
import com.appname.onehand.core.ui.components.ExpandableCard
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.HandleSelector
import com.appname.onehand.core.ui.components.SliderRow
import kotlin.math.roundToInt
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.components.groupPos
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.pie.SliderVisuals
import com.appname.onehand.core.ui.rememberUiDeps
import java.util.UUID

fun ringStyleRes(style: RingStyle): Int = when (style) {
    RingStyle.FILLED -> R.string.ring_style_filled
    RingStyle.OUTLINED -> R.string.ring_style_outlined
    RingStyle.DOTS -> R.string.ring_style_dots
}

@Composable
fun RingsScreen(
    onBack: () -> Unit,
    onEditButtons: () -> Unit,
    onEditRing: (String) -> Unit,
    viewModel: SettingsEditorViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val permissions by deps.permissions().state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { deps.permissions().refresh() }
    val context = LocalContext.current
    val newRingName = stringResource(R.string.new_ring_name)

    ScreenList {
        item { ScreenHeader(stringResource(R.string.rings_title), stringResource(R.string.rings_subtitle), onBack) }
        item { HandleSelector(settings, viewModel::selectHandle) }
        item { LivePiePreview(settings, showRing = true) }

        item { SectionHeader(stringResource(R.string.section_ring)) }
        item {
            SwitchRow(
                title = stringResource(R.string.show_ring),
                checked = settings.outerRingEnabled,
                onCheckedChange = { v -> viewModel.edit { it.copy(outerRingEnabled = v) } },
                pos = GroupPos.FIRST,
            )
        }
        item {
            ExpandableCard(
                title = stringResource(R.string.ring_row),
                subtitle = stringResource(ringStyleRes(settings.ringStyle)),
                pos = GroupPos.MIDDLE,
                icon = Icons.Rounded.Style,
            ) {
                SegmentedPills(
                    options = RingStyle.entries.map { stringResource(ringStyleRes(it)) },
                    selectedIndex = settings.ringStyle.ordinal,
                    onSelect = { i -> viewModel.edit { it.copy(ringStyle = RingStyle.entries[i]) } },
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.buttons_row),
                subtitle = stringResource(R.string.buttons_row_sub),
                icon = Icons.Rounded.Edit,
                pos = GroupPos.LAST,
                onClick = onEditButtons,
                trailing = { ChevronIcon() },
            )
        }

        item { SectionHeader(stringResource(R.string.section_sliders)) }
        item {
            SwitchRow(
                title = stringResource(R.string.show_sliders),
                subtitle = stringResource(R.string.show_sliders_sub),
                checked = settings.slidersEnabled,
                onCheckedChange = { v -> viewModel.edit { it.copy(slidersEnabled = v) } },
                pos = GroupPos.FIRST,
            )
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.slider_shape), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(
                        stringResource(R.string.shape_arc),
                        stringResource(R.string.shape_vertical),
                        stringResource(R.string.shape_horizontal),
                    ),
                    settings.sliderStyle.ordinal,
                    { i -> viewModel.edit { it.copy(sliderStyle = SliderStyle.entries[i]) } },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(
                        when (settings.sliderStyle) {
                            SliderStyle.ARC -> R.string.shape_arc_hint
                            SliderStyle.VERTICAL -> R.string.shape_vertical_hint
                            SliderStyle.HORIZONTAL -> R.string.shape_horizontal_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.slider_layout), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                val labels = when (settings.sliderStyle) {
                    SliderStyle.ARC -> listOf(R.string.layout_split, R.string.layout_both_top, R.string.layout_both_bottom)
                    SliderStyle.HORIZONTAL -> listOf(R.string.layout_split_h, R.string.layout_both_top_h, R.string.layout_both_bottom_h)
                    SliderStyle.VERTICAL -> listOf(R.string.layout_split_v, R.string.layout_both_top_v, R.string.layout_both_bottom_v)
                }
                SegmentedPills(
                    labels.map { stringResource(it) },
                    settings.sliderLayout.ordinal,
                    { i -> viewModel.edit { it.copy(sliderLayout = SliderLayout.entries[i]) } },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(if (settings.sliderStyle == SliderStyle.ARC) R.string.slider_layout_hint else R.string.slider_layout_hint_line),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            if (settings.sliderStyle == SliderStyle.ARC) {
                SliderRow(
                    title = stringResource(R.string.slider_length),
                    valueLabel = "${settings.sliderLengthPercent}%",
                    value = settings.sliderLengthPercent.toFloat(),
                    onValueChange = { v -> viewModel.edit { it.copy(sliderLengthPercent = v.roundToInt()) } },
                    range = 10f..45f,
                    pos = GroupPos.MIDDLE,
                    subtitle = stringResource(R.string.slider_length_hint),
                )
            } else {
                SliderRow(
                    title = stringResource(R.string.slider_line_length),
                    valueLabel = "${settings.sliderLineLengthPercent}%",
                    value = settings.sliderLineLengthPercent.toFloat(),
                    onValueChange = { v -> viewModel.edit { it.copy(sliderLineLengthPercent = (v / 5f).roundToInt() * 5) } },
                    range = 30f..250f,
                    pos = GroupPos.MIDDLE,
                    subtitle = stringResource(R.string.slider_line_length_hint),
                )
            }
        }
        item {
            SwitchRow(
                title = stringResource(R.string.slider_relative), subtitle = stringResource(R.string.slider_relative_sub),
                checked = settings.sliderRelative, onCheckedChange = { v -> viewModel.edit { it.copy(sliderRelative = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.slider_edge_gap),
                valueLabel = if (settings.sliderEdgeGapDp < 0) stringResource(R.string.slider_edge_auto) else "${settings.sliderEdgeGapDp}",
                value = settings.sliderEdgeGapDp.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(sliderEdgeGapDp = (v / 4f).roundToInt() * 4) } },
                range = -1f..160f,
                pos = GroupPos.MIDDLE,
                subtitle = stringResource(R.string.slider_edge_gap_hint),
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.slider_thickness),
                valueLabel = "${settings.sliderThicknessPercent}%",
                value = settings.sliderThicknessPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(sliderThicknessPercent = (v / 5f).roundToInt() * 5) } },
                range = 40f..200f,
                pos = GroupPos.MIDDLE,
                subtitle = stringResource(R.string.slider_thickness_hint),
            )
        }
        item {
            SwitchRow(
                title = stringResource(R.string.slider_buttons),
                subtitle = stringResource(R.string.slider_buttons_sub),
                checked = settings.sliderButtons,
                onCheckedChange = { v -> viewModel.edit { it.copy(sliderButtons = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        if (settings.sliderButtons) {
            item {
                SliderRow(
                    title = stringResource(R.string.slider_step),
                    valueLabel = "${settings.sliderStepPercent}%",
                    value = settings.sliderStepPercent.toFloat(),
                    onValueChange = { v -> viewModel.edit { it.copy(sliderStepPercent = v.roundToInt()) } },
                    range = 5f..25f,
                    pos = GroupPos.MIDDLE,
                    subtitle = stringResource(R.string.slider_step_hint),
                )
            }
        }
        item {
            SliderTargetCard(
                title = stringResource(R.string.top_slider),
                current = settings.topSlider,
                pos = GroupPos.MIDDLE,
                onSelect = { t -> viewModel.edit { it.copy(topSlider = t) } },
            )
        }
        item {
            SliderTargetCard(
                title = stringResource(R.string.bottom_slider),
                current = settings.bottomSlider,
                pos = GroupPos.LAST,
                onSelect = { t -> viewModel.edit { it.copy(bottomSlider = t) } },
            )
        }
        val usesBrightness = settings.topSlider == SliderTarget.BRIGHTNESS || settings.bottomSlider == SliderTarget.BRIGHTNESS
        if (usesBrightness && !permissions.writeSettings) {
            item {
                SettingRow(
                    title = stringResource(R.string.brightness_needs),
                    subtitle = stringResource(R.string.brightness_needs_sub),
                    pos = GroupPos.SINGLE,
                    trailing = {
                        TonalPill(stringResource(com.appname.onehand.core.ui.R.string.allow), onClick = {
                            deps.permissions().request(com.appname.onehand.core.actions.Requirement.WRITE_SETTINGS)
                        })
                    },
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_your_rings), settings.rings.size.toString()) }
        item {
            Text(
                stringResource(R.string.your_rings_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        item { Spacer(Modifier.height(6.dp)) }
        settings.rings.forEachIndexed { i, ring ->
            item(key = ring.id) {
                SettingRow(
                    title = ring.name,
                    subtitle = context.resources.getQuantityString(R.plurals.ring_item_count, ring.items.size, ring.items.size),
                    icon = Icons.Rounded.DonutLarge,
                    pos = groupPos(i, settings.rings.size + 1).let { if (it == GroupPos.SINGLE) GroupPos.FIRST else it },
                    onClick = { onEditRing(ring.id) },
                    trailing = { ChevronIcon() },
                )
            }
        }
        item {
            SettingRow(
                title = stringResource(R.string.new_ring),
                icon = Icons.Rounded.Add,
                pos = if (settings.rings.isEmpty()) GroupPos.SINGLE else GroupPos.LAST,
                onClick = {
                    val id = "ring_" + UUID.randomUUID().toString().take(8)
                    viewModel.edit { it.copy(rings = it.rings + RingConfig(id, newRingName, emptyList())) }
                    onEditRing(id)
                },
            )
        }
    }
}

@Composable
private fun SliderTargetCard(title: String, current: SliderTarget, pos: GroupPos, onSelect: (SliderTarget) -> Unit) {
    ExpandableCard(
        title = title,
        subtitle = stringResource(SliderVisuals.labelRes(current)),
        pos = pos,
        icon = SliderVisuals.icon(current),
    ) {
        SliderTarget.entries.forEach { t ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = t == current, role = Role.RadioButton, onClick = { onSelect(t) }),
            ) {
                RadioButton(selected = t == current, onClick = null)
                Text(stringResource(SliderVisuals.labelRes(t)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
