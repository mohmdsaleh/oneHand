package com.appname.onehand.core.ui.pie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.HandleShape
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.model.PieThemeId
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.rememberSizeContext

fun themeNameRes(id: PieThemeId): Int = when (id) {
    PieThemeId.EXPRESSIVE -> R.string.theme_expressive
    PieThemeId.GLASS -> R.string.theme_glass
    PieThemeId.RETRO -> R.string.theme_retro
    PieThemeId.MONOLITH -> R.string.theme_monolith
    PieThemeId.NOIR -> R.string.theme_noir
    PieThemeId.BLOOM -> R.string.theme_bloom
    PieThemeId.NEON -> R.string.theme_neon
    PieThemeId.LIST -> R.string.theme_list
    PieThemeId.PAPER -> R.string.theme_paper
    PieThemeId.AURORA -> R.string.theme_aurora
}

fun handleShapeNameRes(shape: HandleShape): Int = when (shape) {
    HandleShape.PILL -> R.string.shape_pill
    HandleShape.THREAD -> R.string.shape_thread
    HandleShape.GLOW -> R.string.shape_glow
    HandleShape.BEADS -> R.string.shape_beads
    HandleShape.DROP -> R.string.shape_drop
    HandleShape.MOON -> R.string.shape_moon
    HandleShape.TAB -> R.string.shape_tab
    HandleShape.AURORA -> R.string.shape_aurora
}

/** Phone-shaped thumbnail of the pie in a given theme. */
@Composable
fun ThemeThumbnail(
    settings: AppSettings,
    theme: PieThemeId,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    width: Dp = 104.dp,
) {
    val (items, ringItems) = rememberPieItems(settings)
    val scheme = MaterialTheme.colorScheme
    val sizes = rememberSizeContext(settings)
    val style = remember(theme, settings.themeCustomizations, scheme, sizes, settings.pieSizeDp) {
        resolvePieStyle(theme, settings.customization(theme), scheme, sizes, settings.pieSizeDp)
    }
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .width(width + 16.dp)
            .clip(shape)
            .background(if (selected) scheme.secondaryContainer else Color.Transparent)
            .border(2.dp, if (selected) scheme.primary else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .size(width, width * 1.7f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0D131B))
                .border(1.dp, scheme.outlineVariant, RoundedCornerShape(18.dp)),
        ) {
            val density = LocalDensity.current.density
            val w = constraints.maxWidth.toFloat()
            val h = constraints.maxHeight.toFloat()
            val geo = remember(settings, style, w, h) {
                PieDimensions.preview(settings, style, w, h, density, ring = settings.outerRingEnabled)
            }
            PieView(
                PieRenderState(
                    geometry = geo,
                    items = items,
                    style = style.copy(showLabels = false, iconSizeDp = style.iconSizeDp * 0.6f),
                    ringItems = if (settings.outerRingEnabled) ringItems else emptyList(),
                    hit = PieHit.Slice(items.size / 2),
                    ringStyle = settings.ringStyle,
                    showChip = false,
                ),
                Modifier.fillMaxSize(),
            )
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

/** Canvas preview of an edge handle. */
@Composable
fun HandlePreview(
    shape: HandleShape,
    color: Color,
    thicknessDp: Float,
    alpha: Float,
    modifier: Modifier = Modifier,
    edge: Edge = Edge.RIGHT,
    contrastOutline: Boolean = false,
) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            drawHandle(shape, color, edge, thicknessDp.dp.toPx(), alpha, contrastOutline)
        }
    }
}
