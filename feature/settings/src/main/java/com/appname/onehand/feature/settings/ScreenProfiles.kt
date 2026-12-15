package com.appname.onehand.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.ScreenProfile
import com.appname.onehand.core.model.ScreenTweaks
import com.appname.onehand.core.ui.components.LabeledSlider
import java.util.UUID

/** Named setups for screens: which handles show on which screens, with their own sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScreenProfilesCard(settings: AppSettings, screenKeys: List<String>, edit: ((AppSettings) -> AppSettings) -> Unit) {
    fun setProfile(id: String, f: (ScreenProfile) -> ScreenProfile) =
        edit { s -> s.copy(screenProfiles = s.screenProfiles.map { if (it.id == id) f(it) else it }) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sprofiles_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        settings.screenProfiles.forEach { p ->
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    p.name, { v -> setProfile(p.id) { it.copy(name = v.take(30)) } },
                    label = { Text(stringResource(R.string.sprofile_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.sprofile_screens), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (screenKeys + p.screens).distinct().forEach { key ->
                        FilterChip(
                            selected = key in p.screens,
                            onClick = { setProfile(p.id) { it.copy(screens = if (key in it.screens) it.screens - key else it.screens + key) } },
                            label = { Text(key.replace('x', '×')) },
                        )
                    }
                }
                Text(stringResource(R.string.sprofile_handles), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    settings.handles.forEach { h ->
                        FilterChip(
                            selected = h.id in p.handleIds,
                            onClick = { setProfile(p.id) { it.copy(handleIds = if (h.id in it.handleIds) it.handleIds - h.id else it.handleIds + h.id) } },
                            label = { Text(h.name) },
                        )
                    }
                }
                fun tw(f: (ScreenTweaks) -> ScreenTweaks) = setProfile(p.id) { it.copy(tweaks = f(it.tweaks)) }
                LabeledSlider(stringResource(R.string.screens_pie), "${p.tweaks.pieSizePercent}%", p.tweaks.pieSizePercent.toFloat(), { v -> tw { it.copy(pieSizePercent = v.toInt()) } }, 40f..200f)
                LabeledSlider(stringResource(R.string.screens_list), "${p.tweaks.listSizePercent}%", p.tweaks.listSizePercent.toFloat(), { v -> tw { it.copy(listSizePercent = v.toInt()) } }, 40f..200f)
                LabeledSlider(stringResource(R.string.screens_recents), "${p.tweaks.recentsSizePercent}%", p.tweaks.recentsSizePercent.toFloat(), { v -> tw { it.copy(recentsSizePercent = v.toInt()) } }, 40f..200f)
                LabeledSlider(
                    stringResource(R.string.screens_recents_count),
                    if (p.tweaks.recentsCount == 0) stringResource(R.string.screens_same) else "${p.tweaks.recentsCount}",
                    p.tweaks.recentsCount.toFloat(), { v -> tw { it.copy(recentsCount = v.toInt()) } }, 0f..20f,
                )
                TextButton(onClick = { edit { s -> s.copy(screenProfiles = s.screenProfiles.filterNot { it.id == p.id }) } }) { Text(stringResource(R.string.sprofile_delete)) }
            }
        }
        if (settings.screenProfiles.size < 8) TextButton(onClick = {
            edit { s ->
                s.copy(screenProfiles = s.screenProfiles + ScreenProfile("sp_" + UUID.randomUUID().toString().take(8), "Profile ${s.screenProfiles.size + 1}", handleIds = s.handles.map { it.id }))
            }
        }) { Text(stringResource(R.string.sprofile_add)) }
    }
}

/** A small drawing of each screen with the handles that show on it, so you can see the setup without opening the screens. */
@Composable
fun ScreensPreview(settings: AppSettings, screenKeys: List<String>) {
    val line = MaterialTheme.colorScheme.outline
    val handleColor = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
        screenKeys.forEach { key ->
            val w = key.substringBefore('x').toFloatOrNull() ?: return@forEach
            val h = key.substringAfter('x').toFloatOrNull() ?: return@forEach
            val ratio = (w / h).coerceIn(0.3f, 3f)
            val shown = settings.handlesFor(key)
            val boxH = 120.dp
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.height(boxH).width(boxH * ratio)) {
                    drawRoundRect(line, size = size, cornerRadius = CornerRadius(14f), style = Stroke(3f))
                    shown.forEach { hc ->
                        val lay = hc.layoutFor(key)
                        val len = (size.height * (lay.lengthDp / 800f)).coerceIn(6f, size.height * 0.9f)
                        val cy = size.height * lay.positionPercent / 100f
                        val x = if (hc.edge == Edge.LEFT) 4f else size.width - 10f
                        drawRoundRect(handleColor, Offset(x, (cy - len / 2f).coerceIn(2f, size.height - len - 2f)), Size(6f, len), CornerRadius(3f))
                    }
                }
                Text(key.replace('x', '×'), style = MaterialTheme.typography.labelSmall)
                Text(
                    settings.profileFor(key)?.name ?: shown.joinToString { it.name }.ifBlank { "—" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                )
            }
        }
    }
}
