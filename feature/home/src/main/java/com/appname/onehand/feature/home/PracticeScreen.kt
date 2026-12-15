package com.appname.onehand.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.data.ServiceStatus
import com.appname.onehand.core.model.ActionKind
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.RingSource
import com.appname.onehand.core.model.GestureEngine
import com.appname.onehand.core.model.GestureListener
import com.appname.onehand.core.model.GestureResult
import com.appname.onehand.core.model.PieLayout
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.pie.ExtensionUi
import com.appname.onehand.core.ui.pie.HandlePreview
import com.appname.onehand.core.ui.pie.PieItemUi
import com.appname.onehand.core.ui.pie.toPieItem
import com.appname.onehand.core.ui.pie.PieDimensions
import com.appname.onehand.core.ui.pie.PieRenderState
import com.appname.onehand.core.ui.pie.PieView
import com.appname.onehand.core.ui.pie.SliderUi
import com.appname.onehand.core.ui.pie.SliderVisuals
import com.appname.onehand.core.ui.pie.handleColor
import com.appname.onehand.core.ui.pie.rememberPieItems
import com.appname.onehand.core.ui.pie.resolvePieStyle
import com.appname.onehand.core.ui.rememberSizeContext
import com.appname.onehand.core.ui.rememberUiDeps
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Full-screen sandbox: real handles and pie, real feel, but actions never run. */
@Composable
fun PracticeScreen(onBack: () -> Unit, viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scheme = MaterialTheme.colorScheme
    val sizes = rememberSizeContext(settings)
    val style = remember(settings, scheme, sizes) {
        resolvePieStyle(settings.pieTheme, settings.customization(), scheme, sizes, settings.pieSizeDp)
    }
    val (items, ringItems) = rememberPieItems(settings)

    DisposableEffect(Unit) {
        ServiceStatus.setSuppressed(true)
        onDispose { ServiceStatus.setSuppressed(false) }
    }

    var geometry by remember { mutableStateOf<PieLayout?>(null) }
    var hit by remember { mutableStateOf<PieHit>(PieHit.None) }
    var hold by remember { mutableStateOf(false) }
    var extOwner by remember { mutableStateOf<Int?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf(false) }
    val screen = remember { floatArrayOf(1f, 1f) }
    var topValue by remember { mutableStateOf(0.5f) }
    var bottomValue by remember { mutableStateOf(0.5f) }

    val labelPicked = stringResource(R.string.practice_picked)
    val labelCancelled = stringResource(R.string.practice_cancelled)
    val labelRing = stringResource(R.string.practice_ring)
    val labelSlider = stringResource(R.string.practice_slider)

    /** What the extension of slice [i] would show; recent apps use whatever was last seen. */
    fun extRefs(i: Int): List<ActionRef> {
        val slice = settings.slices.getOrNull(i) ?: return emptyList()
        val ring = if (slice.tap.kind == ActionKind.RING) settings.ring(slice.tap.id) else null
        if (ring == null || !ring.fans) return emptyList()
        return if (ring.source == RingSource.RECENT_APPS) {
            deps.recents().cached.map { ActionRef.app(it.packageName, it.activity, it.label) }
        } else ring.items.take(10)
    }

    val engine = remember(settings, style) {
        GestureEngine(
            activationPx = 14f * density,
            geometryFactory = { edge, y ->
                PieDimensions.anchored(settings, style, edge, y, screen[0], screen[1], density, 16f * density)
            },
            hasHoldAction = { i -> settings.slices.getOrNull(i)?.hold?.isNone == false },
            holdDelayMs = { settings.holdDelayMs.toLong() },
            extensionCount = { i -> extRefs(i).size },
            releaseGuardMs = { if (style.listMode) style.listReleaseGuardMs.toLong() else 0L },
            openLockMs = { (settings.selectedHandle?.openLockMs ?: 0).toLong() },
            listener = object : GestureListener {
                override fun onHitChanged(hit: PieHit, previous: PieHit) {
                    if (hit != PieHit.None) deps.feedback().tick()
                }

                override fun onHoldEngaged(sliceIndex: Int) = deps.feedback().hold()
                override fun onSliderChanged(top: Boolean, value: Float) {
                    if (top) topValue = value else bottomValue = value
                }
            },
        )
    }

    fun sync() {
        geometry = engine.geometry
        hit = engine.hit
        hold = engine.holdActive
        extOwner = engine.extOwner
    }

    // Hold ticks while the finger rests.
    LaunchedEffect(engine) {
        while (true) {
            delay(40)
            val now = android.os.SystemClock.uptimeMillis()
            val wasLocked = locked
            locked = engine.isLocked(now)
            if (wasLocked && !locked && engine.refresh(now)) sync()
            if (engine.onTick(now)) sync()
        }
    }

    fun onResult(r: GestureResult) {
        message = when (r) {
            is GestureResult.Slice -> {
                val s = settings.slices.getOrNull(r.index)
                val ref = if (r.hold && s != null && !s.hold.isNone) s.hold else s?.tap
                val name = ref?.let { deps.resolver().resolve(it, settings.rings).title } ?: ""
                labelPicked.format(name)
            }
            is GestureResult.RingButton -> labelRing.format(ringItems.getOrNull(r.index)?.label.orEmpty())
            is GestureResult.SliderReleased -> {
                val target = if (r.top) settings.topSlider else settings.bottomSlider
                labelSlider.format(context.getString(SliderVisuals.labelRes(target)), (r.value * 100).roundToInt())
            }
            is GestureResult.Extension -> labelPicked.format(extRefs(r.owner).getOrNull(r.index)?.let { deps.resolver().resolve(it, settings.rings).title }.orEmpty())
            is GestureResult.ExtensionClose -> labelPicked.format(extRefs(r.owner).getOrNull(r.index)?.let { deps.resolver().resolve(it, settings.rings).title }.orEmpty())
            GestureResult.Cancelled -> labelCancelled
            GestureResult.None -> message
        }
    }

    val coaching = when {
        geometry == null -> stringResource(R.string.practice_step1)
        hit is PieHit.Slice && hold -> stringResource(R.string.practice_hold, items.getOrNull((hit as PieHit.Slice).index)?.label.orEmpty())
        hit is PieHit.Slice -> stringResource(R.string.practice_step3, items.getOrNull((hit as PieHit.Slice).index)?.label.orEmpty())
        else -> stringResource(R.string.practice_step2)
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1118))
            .pointerInput(engine) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val zone = 32.dp.toPx()
                    val edge = when {
                        // Practice uses the pie of the handle being edited, so it starts from that handle's edge.
                        down.position.x <= zone && settings.selectedHandle?.edge == Edge.LEFT -> Edge.LEFT
                        down.position.x >= size.width - zone && settings.selectedHandle?.edge == Edge.RIGHT -> Edge.RIGHT
                        else -> null
                    } ?: return@awaitEachGesture
                    engine.onDown(edge, down.position.x, down.position.y, down.uptimeMillis)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUp()) {
                            onResult(engine.onUp(change.position.x, change.position.y, change.uptimeMillis))
                            sync()
                            break
                        }
                        if (engine.onMove(change.position.x, change.position.y, change.uptimeMillis)) sync()
                        change.consume()
                    }
                }
            },
    ) {
        screen[0] = constraints.maxWidth.toFloat()
        screen[1] = constraints.maxHeight.toFloat()
        // Pseudo handles at the configured positions; the one being practised is drawn fully, the others dimmed.
        settings.handles.filter { it.enabled }.forEach { h ->
            val length = sizes.edgeLengthDp(h.lengthDp).dp
            val top = (maxHeight * (h.positionPercent / 100f)) - length / 2
            val selected = h.id == settings.selectedHandle?.id
            HandlePreview(
                shape = h.shape,
                color = handleColor(h, scheme),
                thicknessDp = sizes.dp(h.thicknessDp),
                alpha = if (selected) h.opacity / 100f else h.opacity / 100f * 0.4f,
                edge = h.edge,
                modifier = Modifier
                    .align(if (h.edge == Edge.LEFT) Alignment.TopStart else Alignment.TopEnd)
                    .offset(y = top)
                    .size(width = 28.dp, height = length),
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp, start = 8.dp, end = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(com.appname.onehand.core.ui.R.string.cd_back), tint = Color.White)
                }
                Text(
                    stringResource(R.string.practice_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            Text(
                coaching,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 40.dp, vertical = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (locked) Text(
                stringResource(R.string.practice_locked),
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFFFB74D),
                textAlign = TextAlign.Center,
            )
            message?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp),
                )
            }
            Text(
                stringResource(R.string.practice_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        val g = geometry
        if (g != null) {
            val slidersOn = PieDimensions.slidersVisible(settings, style)
            PieView(
                PieRenderState(
                    geometry = g,
                    items = items,
                    style = style,
                    ringItems = if (PieDimensions.ringButtonsVisible(settings, style)) ringItems else emptyList(),
                    hit = hit,
                    holdActive = hold,
                    holdLabel = (hit as? PieHit.Slice)?.let { h ->
                        settings.slices.getOrNull(h.index)?.hold?.takeIf { !it.isNone }?.let { deps.resolver().resolve(it, settings.rings).title }
                    },
                    topSlider = if (slidersOn && settings.topSlider != com.appname.onehand.core.model.SliderTarget.NONE) SliderUi(context.getString(SliderVisuals.labelRes(settings.topSlider)), SliderVisuals.icon(settings.topSlider), topValue) else null,
                    bottomSlider = if (slidersOn && settings.bottomSlider != com.appname.onehand.core.model.SliderTarget.NONE) SliderUi(context.getString(SliderVisuals.labelRes(settings.bottomSlider)), SliderVisuals.icon(settings.bottomSlider), bottomValue) else null,
                    ringStyle = settings.ringStyle,
                    drawScrim = true,
                    ext = extOwner?.let { o ->
                        val refs = extRefs(o)
                        if (refs.isEmpty()) null
                        else ExtensionUi(o, refs.map { r -> deps.resolver().resolve(r, settings.rings).toPieItem() })
                    },
                ),
                Modifier.fillMaxSize(),
            )
        }
    }
}
