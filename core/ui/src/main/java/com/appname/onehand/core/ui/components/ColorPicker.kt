package com.appname.onehand.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.ui.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val presetColors = listOf(
    0xFFA8D1FF, 0xFF7FB2FF, 0xFFC9B6FF, 0xFF8EE3C8, 0xFFFFB38A, 0xFFFF8FAB,
    0xFFFFE08A, 0xFFFFFFFF, 0xFF1E2733, 0xFF3B2A22, 0xFF000000, 0xFF39FFB0,
)

private fun toHsl(c: Color): Triple<Float, Float, Float> {
    val r = c.red
    val g = c.green
    val b = c.blue
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val l = (mx + mn) / 2f
    val d = mx - mn
    if (d < 1e-5f) return Triple(0f, 0f, l)
    val s = d / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when (mx) {
        r -> ((g - b) / d).let { if (it < 0) it + 6f else it }
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    return Triple(h % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

/** HSL color picker with presets. Returns ARGB as Long. */
@Composable
fun ColorPickerDialog(initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val (h0, s0, l0) = remember(initial) { toHsl(Color(initial)) }
    var hue by remember { mutableFloatStateOf(h0) }
    var sat by remember { mutableFloatStateOf(s0) }
    var light by remember { mutableFloatStateOf(l0) }
    val color = Color.hsl(hue.coerceIn(0f, 360f), sat, light)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_color)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(16.dp)).background(color))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    presetColors.take(6).forEach { p ->
                        ColorSwatch(Color(p), false, { val t = toHsl(Color(p)); hue = t.first; sat = t.second; light = t.third }, "", size = 26.dp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    presetColors.drop(6).forEach { p ->
                        ColorSwatch(Color(p), false, { val t = toHsl(Color(p)); hue = t.first; sat = t.second; light = t.third }, "", size = 26.dp)
                    }
                }
                LabeledSlider(stringResource(R.string.color_hue), "${hue.roundToInt()}°", hue, { hue = it }, 0f..360f)
                LabeledSlider(stringResource(R.string.color_saturation), "${(sat * 100).roundToInt()}%", sat, { sat = it }, 0f..1f)
                LabeledSlider(stringResource(R.string.color_lightness), "${(light * 100).roundToInt()}%", light, { light = it }, 0f..1f)
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(color.toArgb().toLong() and 0xFFFFFFFFL) }) { Text(stringResource(R.string.done)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
