package com.appname.onehand.core.ui.pie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.NowPlayingBridge
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.model.PieThemeId
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.rememberSizeContext
import com.appname.onehand.core.ui.rememberUiDeps
import kotlinx.coroutines.delay

/** Resolves the slices and ring buttons of [settings] into drawable items. */
@Composable
fun rememberPieItems(settings: AppSettings): Pair<List<PieItemUi>, List<PieItemUi>> {
    val deps = rememberUiDeps()
    return remember(settings.slices, settings.rings, settings.ringButtons, settings.customization().autoButtonColors) {
        val resolver = deps.resolver()
        val auto = settings.customization().autoButtonColors
        val slices = settings.slices.map { s ->
            resolver.resolve(s.tap, settings.rings).toPieItem().withTint(s.color, s.tap, auto).copy(header = s.header)
        }
        val ring = settings.ringButtons.map { b ->
            resolver.resolve(b, settings.rings).toPieItem().withTint(0L, b, auto)
        }
        slices to ring
    }
}

/**
 * The live preview panel: the real pie anchored to the right edge exactly as configured.
 * Highlights cycle automatically unless [fixedHighlight] is given.
 */
@Composable
fun LivePiePreview(
    settings: AppSettings,
    modifier: Modifier = Modifier,
    height: Dp = 280.dp,
    fixedHighlight: PieHit? = null,
    themeOverride: PieThemeId? = null,
    showRing: Boolean = settings.outerRingEnabled,
    showChip: Boolean = true,
    animateCycle: Boolean = true,
) {
    val context = LocalContext.current
    val deps = rememberUiDeps()
    val (items, ringItems) = rememberPieItems(settings)
    val theme = themeOverride ?: settings.pieTheme
    val scheme = MaterialTheme.colorScheme
    val sizes = rememberSizeContext(settings)
    val style = remember(theme, settings.themeCustomizations, scheme, sizes, settings.pieSizeDp) {
        resolvePieStyle(theme, settings.customization(theme), scheme, sizes, settings.pieSizeDp)
    }
    var cycleHit by remember { mutableStateOf<PieHit>(PieHit.Slice(0)) }
    val ringCount = if (showRing) ringItems.size else 0
    LaunchedEffect(items.size, ringCount, animateCycle, fixedHighlight) {
        if (!animateCycle || fixedHighlight != null) return@LaunchedEffect
        var i = 0
        while (true) {
            val total = items.size + ringCount
            if (total == 0) break
            cycleHit = if (i < items.size) PieHit.Slice(i) else PieHit.RingButton(i - items.size)
            delay(1100)
            i = (i + 1) % total
        }
    }
    val nowPlaying by NowPlayingBridge.state.collectAsStateWithLifecycle()
    val clockTick by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    val center = remember(settings.centerContent, settings.centerCustomText, nowPlaying, clockTick) {
        CenterText.compute(context, settings, nowPlaying, clockTick)
    }
    val sliders = remember(settings.topSlider, settings.bottomSlider, settings.slidersEnabled, showRing) {
        if (!showRing || !PieDimensions.slidersVisible(settings, style)) null to null
        else {
            val c = deps.controls()
            fun ui(t: com.appname.onehand.core.model.SliderTarget) =
                if (t == com.appname.onehand.core.model.SliderTarget.NONE) null
                else SliderUi(context.getString(SliderVisuals.labelRes(t)), SliderVisuals.icon(t), c.readSlider(t))
            ui(settings.topSlider) to ui(settings.bottomSlider)
        }
    }
    val hit = fixedHighlight ?: cycleHit
    val previewDescription = stringResource(R.string.preview_description)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF0D131B))
            .semantics { contentDescription = previewDescription },
    ) {
        val density = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val geo = remember(settings, style, w, h, showRing) {
            PieDimensions.preview(settings, style, w, h, density, ring = showRing)
        }
        PieView(
            state = PieRenderState(
                geometry = geo,
                items = items,
                style = style,
                ringItems = if (showRing && PieDimensions.ringButtonsVisible(settings, style)) ringItems else emptyList(),
                hit = hit,
                topSlider = sliders.first,
                bottomSlider = sliders.second,
                centerTitle = center.first,
                centerSubtitle = center.second,
                ringStyle = settings.ringStyle,
                showChip = showChip,
                chipAnchor = ChipAnchor.TOP_END,
            ),
            modifier = Modifier.fillMaxSize(),
        )
    }
}
