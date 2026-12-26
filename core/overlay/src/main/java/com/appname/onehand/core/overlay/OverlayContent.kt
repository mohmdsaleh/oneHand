package com.appname.onehand.core.overlay

import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.app.AlarmManager
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.AppEntry
import com.appname.onehand.core.actions.InstalledApps
import com.appname.onehand.core.actions.NowPlayingBridge
import com.appname.onehand.core.actions.RecentApps
import com.appname.onehand.core.actions.SystemControls
import com.appname.onehand.core.model.ActionRef
import androidx.compose.ui.layout.layout
import com.appname.onehand.core.model.Edge
import com.appname.onehand.core.model.ModuleIds
import com.appname.onehand.core.model.PieGeometry
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.ui.pie.PieItemUi
import com.appname.onehand.core.ui.pie.PieRenderState
import com.appname.onehand.core.ui.pie.PieStyle
import com.appname.onehand.core.ui.pie.PieView
import com.appname.onehand.core.ui.pie.SliderVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Observable state of the gesture pie window. */
class PieOverlayHolder {
    var render by mutableStateOf<PieRenderState?>(null)
    var visible by mutableStateOf(false)
    var openToken by mutableIntStateOf(0)
    var animSpeed by mutableFloatStateOf(1f)
}

@Composable
fun PieOverlayContent(holder: PieOverlayHolder) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(holder.openToken, holder.visible) {
        if (holder.visible) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween((240f / holder.animSpeed).roundToInt(), easing = FastOutSlowInEasing))
        } else {
            progress.animateTo(0f, tween(100))
            holder.render = null
        }
    }
    holder.render?.let { PieView(it, Modifier.fillMaxSize(), progress.value) }
}

sealed interface PanelContent {
    data class Module(val id: String) : PanelContent
    data class SubRing(
        val title: String,
        val side: Edge,
        val rawCenterX: Float,
        val rawCenterY: Float,
        val radius: Float,
        val holeFraction: Float,
        val items: List<PieItemUi>,
        val refs: List<ActionRef>,
        val style: PieStyle,
    ) : PanelContent

    /** A ring shown as a rounded card with a grid of icons, like an app folder. */
    data class Grid(
        val title: String, val items: List<PieItemUi>, val refs: List<ActionRef>, val columns: Int, val labels: Boolean,
        val opacity: Float = 0.86f, val iconDp: Int = 62, val roundness: Int = 35,
        val place: com.appname.onehand.core.model.GridPlace = com.appname.onehand.core.model.GridPlace.AT_RING,
        val side: Edge = Edge.RIGHT, val anchorY: Float = -1f, val ringId: String = "",
        val free: Boolean = false, val freeHeightDp: Int = 320,
        val style: com.appname.onehand.core.model.GridStyle = com.appname.onehand.core.model.GridStyle(),
    ) : PanelContent

    /** A ring shown as a short scrolling list beside the screen edge. */
    data class RingList(val ui: List<PieItemUi>, val title: String, val refs: List<ActionRef>, val side: Edge, val anchorY: Float, val recents: Boolean = false) : PanelContent

    data object AppDrawer : PanelContent

    /** The screen picture to draw a box on before reading its text. */
    data class Snip(val shot: android.graphics.Bitmap, val mode: SnipMode, val elements: List<com.appname.onehand.core.model.SelBox>, val showElements: Boolean = false) : PanelContent
}

class PanelHolder {
    var content by mutableStateOf<PanelContent?>(null)
}

/** Root of the touchable panel window: scrim + the current panel. Tapping outside closes it. */
@Composable
fun PanelRoot(
    holder: PanelHolder,
    controls: SystemControls,
    apps: InstalledApps,
    recents: RecentApps,
    foreground: String?,
    onCloseApp: suspend (String) -> Boolean,
    onGrantUsage: () -> Unit,
    onClose: () -> Unit,
    onRun: (ActionRef) -> Unit,
    onGrantNotifications: () -> Unit,
    onSnip: (SnipResult) -> Unit = {},
) {
    val content = holder.content ?: return
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .pointerInput(content) { detectTapGestures { onClose() } },
        contentAlignment = (content as? PanelContent.Grid)?.let { g ->
            val end = g.side == Edge.RIGHT
            when (g.place) {
                com.appname.onehand.core.model.GridPlace.TOP -> Alignment.TopCenter
                com.appname.onehand.core.model.GridPlace.BOTTOM -> Alignment.BottomCenter
                com.appname.onehand.core.model.GridPlace.SIDE -> if (end) Alignment.CenterEnd else Alignment.CenterStart
                else -> Alignment.Center
            }
        } ?: Alignment.Center,
    ) {
        when (content) {
            is PanelContent.Module -> PanelCard(wide = content.id == ModuleIds.NOTIFICATION_LIST || content.id == ModuleIds.NOTES, maxWidthDp = if (content.id == ModuleIds.NOTIFICATION_LIST) NotificationPrefsBridge.prefs.value.panelWidth.maxDp else null) {
                ModulePanelBody(content.id, controls, apps, recents, foreground, onCloseApp, onGrantUsage, onClose, onRun, onGrantNotifications)
            }

            is PanelContent.SubRing -> SubRingPanel(content, onClose, onRun)
            is PanelContent.Grid -> GridRingPanel(content, controls, onClose, onRun)
            is PanelContent.RingList -> RingListPanel(content, onClose, onRun, onCloseApp)
            is PanelContent.Snip -> SnipPanel(content.shot, content.mode, content.elements, content.showElements, onSnip, onClose)
            PanelContent.AppDrawer -> PanelCard(wide = true) { AppDrawerPanel(apps) { onRun(it); onClose() } }
        }
    }
}

/** The inside of a module panel. Shared by the centred dialog and the floating windows. */
@Composable
fun ModulePanelBody(
    id: String,
    controls: SystemControls,
    apps: InstalledApps,
    recents: RecentApps,
    foreground: String?,
    onCloseApp: suspend (String) -> Boolean,
    onGrantUsage: () -> Unit,
    onClose: () -> Unit,
    onRun: (ActionRef) -> Unit,
    onGrantNotifications: () -> Unit,
) {
        when (id) {
            ModuleIds.NOW_PLAYING -> NowPlayingPanel(onGrantNotifications)
            ModuleIds.RECENT_APPS -> RecentAppsPanel(recents, apps, foreground, onCloseApp, onGrantUsage) { onRun(it); onClose() }
            ModuleIds.CLIPBOARD -> ClipboardPanel(onClose)
            ModuleIds.NOTIFICATION_LIST -> NotificationsPanel(apps, onGrantNotifications, onClose)
            ModuleIds.NOTES -> NoteEditorPanel()
            ModuleIds.TIMER -> TimerPanel()
            ModuleIds.CALCULATOR -> CalculatorPanel()
            ModuleIds.CLOCK -> ClockPanel()
            ModuleIds.OCR_RESULT -> OcrResultPanel()
            ModuleIds.SHELF -> ShelfPanel({ onRun(ActionRef.action(com.appname.onehand.core.model.ActionIds.SHELF_SCREENSHOT)) }, onClose)
            ModuleIds.BATTERY -> BatteryPanel()
            ModuleIds.BRIGHTNESS -> SliderPanel(controls, listOf(com.appname.onehand.core.model.SliderTarget.BRIGHTNESS))
            ModuleIds.VOLUMES -> SliderPanel(
                controls,
                listOf(
                    com.appname.onehand.core.model.SliderTarget.MEDIA_VOLUME,
                    com.appname.onehand.core.model.SliderTarget.RING_VOLUME,
                    com.appname.onehand.core.model.SliderTarget.NOTIFICATION_VOLUME,
                    com.appname.onehand.core.model.SliderTarget.ALARM_VOLUME,
                    com.appname.onehand.core.model.SliderTarget.CALL_VOLUME,
                ),
            )
        }
}

@Composable
private fun PanelCard(wide: Boolean = false, maxWidthDp: Int? = null, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 6.dp,
        modifier = Modifier
            .padding(20.dp)
            .widthIn(max = (maxWidthDp ?: if (wide) 560 else 400).dp)
            .fillMaxWidth()
            // Swallow taps so they don't close the panel.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Box(Modifier.padding(20.dp)) { content() }
    }
}

private fun formatMs(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun NowPlayingPanel(onGrant: () -> Unit) {
    val state by NowPlayingBridge.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            now = android.os.SystemClock.elapsedRealtime()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringRes(R.string.panel_now_playing), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (!NowPlayingBridge.connected) {
            Text(stringRes(R.string.panel_needs_notifications))
            TextButton(onClick = onGrant) { Text(stringRes(R.string.panel_allow)) }
        } else if (!state.active) {
            Text(stringRes(R.string.panel_nothing_playing), style = MaterialTheme.typography.bodyLarge)
        } else {
            NowPlayingBody(state, now)
        }
    }
}

@Composable
private fun NowPlayingBody(state: com.appname.onehand.core.actions.NowPlayingState, now: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val art = state.art
            if (art != null) {
                Image(art.asImageBitmap(), null, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(state.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (state.artist.isNotBlank()) Text(state.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (state.durationMs > 0) {
            val pos = state.currentPosition(now)
            Slider(
                value = pos.toFloat().coerceIn(0f, state.durationMs.toFloat()),
                onValueChange = { NowPlayingBridge.seekTo(it.toLong()) },
                valueRange = 0f..state.durationMs.toFloat(),
            )
            Row {
                Text(formatMs(pos), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text(formatMs(state.durationMs), style = MaterialTheme.typography.labelMedium)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { NowPlayingBridge.previous() }) { Icon(Icons.Rounded.SkipPrevious, stringRes(R.string.cd_previous)) }
            FilledIconButton(onClick = { NowPlayingBridge.playPause() }, modifier = Modifier.size(64.dp)) {
                Icon(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringRes(R.string.cd_play_pause), Modifier.size(32.dp))
            }
            IconButton(onClick = { NowPlayingBridge.next() }) { Icon(Icons.Rounded.SkipNext, stringRes(R.string.cd_next)) }
        }
    }
}

@Composable
private fun RecentAppsPanel(
    recents: RecentApps,
    apps: InstalledApps,
    foreground: String?,
    onCloseApp: suspend (String) -> Boolean,
    onGrantUsage: () -> Unit,
    onOpen: (ActionRef) -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var list by remember { mutableStateOf(recents.view(recents.hiddenFromList(foreground), RecentsBridge.prefs.value.count)) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        list = recents.refresh(recents.hiddenFromList(foreground), RecentsBridge.prefs.value.count)
        loaded = true
    }
    val look by RecentsBridge.prefs.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringRes(R.string.panel_recent_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (list.isEmpty()) {
            Text(stringRes(if (loaded) R.string.panel_recent_empty else R.string.panel_recent_loading))
            if (loaded) TextButton(onClick = onGrantUsage) { Text(stringRes(R.string.panel_allow)) }
        }
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(look.gapDp.dp),
        ) {
            items(list.size, key = { list[it].packageName }) { i ->
                val app = list[i]
                val icon = remember(app.packageName) { apps.icon(app.packageName) }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = look.rowDp.dp)
                        .clip(RoundedCornerShape(look.cornerDp.dp))
                        .clickable { onOpen(ActionRef.app(app.packageName, app.activity, app.label)) }
                        .peekTarget(app.packageName)
                        .padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) Image(icon, null, Modifier.size(look.iconDp.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, fontSize = look.textSp.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (look.closeButton) IconButton(onClick = {
                        scope.launch { if (onCloseApp(app.packageName)) list = list.filterNot { it.packageName == app.packageName } }
                    }) { Icon(Icons.Rounded.Close, stringRes(R.string.cd_close_app, app.label)) }
                }
            }
        }
    }
}

@Composable
private fun ClockPanel() {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1000)
            value = System.currentTimeMillis()
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val time = java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now))
    val date = java.text.SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))
    val next = remember { context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(time, fontSize = 72.sp, fontWeight = FontWeight.Bold)
        Text(date, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (next != null) {
            Spacer(Modifier.height(12.dp))
            val alarm = java.text.SimpleDateFormat("EEE $pattern", Locale.getDefault()).format(Date(next))
            Text(stringRes(R.string.panel_next_alarm, alarm), color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BatteryPanel() {
    val context = LocalContext.current
    val info by produceState(0 to false) {
        while (true) {
            val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            value = (if (scale > 0) level * 100 / scale else 0) to
                (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
            delay(5000)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(progress = { info.first / 100f }, modifier = Modifier.size(140.dp), strokeWidth = 12.dp)
            Text("${info.first}%", fontSize = 36.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(stringRes(if (info.second) R.string.panel_charging else R.string.panel_on_battery), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SliderPanel(controls: SystemControls, targets: List<com.appname.onehand.core.model.SliderTarget>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        targets.forEach { target ->
            var value by remember { mutableFloatStateOf(controls.readSlider(target)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(SliderVisuals.icon(target), null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(stringRes(SliderVisuals.labelRes(target)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                    }
                    Slider(value = value, onValueChange = { value = it; controls.writeSlider(target, it) })
                }
            }
        }
        if (targets.size > 1) {
            TextButton(onClick = { controls.adjustVolume(AudioManager.ADJUST_SAME) }) { Text(stringRes(R.string.panel_system_volume)) }
        }
    }
}

@Composable
private fun SubRingPanel(content: PanelContent.SubRing, onClose: () -> Unit, onRun: (ActionRef) -> Unit) {
    val view = LocalView.current
    val loc = remember { IntArray(2) }
    view.getLocationOnScreen(loc)
    var hit by remember { mutableStateOf<PieHit>(PieHit.None) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val density = LocalDensity.current.density
        val radius = content.radius
        val cy = (content.rawCenterY - loc[1]).coerceIn(radius + 24f * density, h - radius - 24f * density)
        val geo = PieGeometry(
            side = content.side,
            centerX = if (content.side == Edge.RIGHT) w else 0f,
            centerY = cy,
            radius = radius,
            holeFraction = content.holeFraction,
            sliceCount = content.items.size,
            fillEdge = true,
            flick = false,
        )
        PieView(
            PieRenderState(
                geometry = geo,
                items = content.items,
                style = content.style,
                hit = hit,
                centerTitle = content.title,
                showChip = true,
            ),
            Modifier
                .fillMaxSize()
                .pointerInput(geo) {
                    detectTapGestures(
                        onPress = { o ->
                            hit = geo.hitTest(o.x, o.y)
                            tryAwaitRelease()
                            hit = PieHit.None
                        },
                        onTap = { o ->
                            val target = geo.hitTest(o.x, o.y)
                            if (target is PieHit.Slice) content.refs.getOrNull(target.index)?.let(onRun)
                            onClose()
                        },
                    )
                },
        )
    }
}

/** The folder look: a translucent rounded card, icons in rows, pages to swipe between, a search for long lists. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun GridRingPanel(content: PanelContent.Grid, controls: SystemControls, onClose: () -> Unit, onRun: (ActionRef) -> Unit) {
    val c = MaterialTheme.colorScheme
    val gs = content.style
    val shape = RoundedCornerShape((content.iconDp * content.roundness / 100f * 1.4f + 14f).dp)
    val textColor = if (gs.textColor != 0L) Color(gs.textColor) else c.onSurface
    val tileColor = if (gs.tileColor != 0L) Color(gs.tileColor) else null
    val iconTint = if (gs.iconColor != 0L) Color(gs.iconColor) else null
    var query by remember { mutableStateOf("") }
    val searchable = content.items.size > 20
    // Local order so icons can be dragged into place; saved to the ring when dropped.
    val order = remember(content) { mutableStateListOf<Int>().apply { addAll(content.items.indices) } }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragOff by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val bounds = remember { mutableMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val canReorder = content.ringId.isNotBlank() && query.isBlank()
    val shown = order.filter { query.isBlank() || content.items[it].label.contains(query.trim(), ignoreCase = true) }
    val rowsPerPage = 5
    val perPage = content.columns * rowsPerPage
    val pages = shown.chunked(perPage).ifEmpty { listOf(emptyList()) }
    val pager = androidx.compose.foundation.pager.rememberPagerState { pages.size }
    // Next to the pie: the card sits on the handle's side, centred on the height where the pie opened.
    val atRing = content.place == com.appname.onehand.core.model.GridPlace.AT_RING && content.anchorY >= 0f
    val place = if (!atRing) Modifier else Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val x = if (content.side == Edge.RIGHT) constraints.maxWidth - p.width else 0
        val y = (content.anchorY - p.height / 2f).toInt().coerceIn(0, (constraints.maxHeight - p.height).coerceAtLeast(0))
        layout(constraints.maxWidth, constraints.maxHeight) { p.place(x, y) }
    }
    Column(
        place
            .padding(20.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .then(if (gs.shadow) Modifier.shadow(14.dp, shape) else Modifier)
            .clip(shape)
            .background((if (gs.bgColor != 0L) Color(gs.bgColor) else c.surfaceContainerHigh).copy(alpha = content.opacity))
            .then(if (gs.borderDp > 0) Modifier.border(gs.borderDp.dp, if (gs.borderColor != 0L) Color(gs.borderColor) else c.outlineVariant.copy(alpha = 0.6f), shape) else Modifier)
            // Swallow taps so they don't close the panel.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (gs.showTitle && content.title.isNotBlank()) Text(content.title, style = MaterialTheme.typography.titleMedium, color = textColor, fontWeight = FontWeight.Bold)
        if (searchable) OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
            placeholder = { Text(stringRes(R.string.panel_search_apps)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        )
        if (content.free) FreeGridBox(content, controls, onClose, onRun) else androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxWidth()) { page ->
            val idx = pages.getOrElse(page) { emptyList() }
            Column(verticalArrangement = Arrangement.spacedBy(gs.gapDp.dp)) {
                com.appname.onehand.core.model.GridLayout.rows(content.refs, idx, content.columns).forEach { row ->
                    val first = content.refs.getOrNull(row[0])
                    if (row.size == 1 && first?.id == com.appname.onehand.core.model.ActionIds.GRID_DIVIDER) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(c.outlineVariant))
                        return@forEach
                    }
                    if (row.size == 1 && com.appname.onehand.core.model.GridLayout.isFullRow(first)) {
                        GridWidget(first!!.id, controls, onRun)
                        return@forEach
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { i ->
                            val item = content.items[i]
                            val isDragged = dragging == i
                            val span = com.appname.onehand.core.model.GridLayout.spanOf(content.refs.getOrNull(i), content.columns)
                            val iconSize = content.iconDp * span + 8 * (span - 1)
                            Column(
                                Modifier.width(((content.iconDp + 8) * span).dp)
                                    .onGloballyPositioned { bounds[i] = it.boundsInRoot() }
                                    .hoverTarget(i, content.refs.getOrNull(i))
                                    .graphicsLayer {
                                        if (isDragged) { translationX = dragOff.x; translationY = dragOff.y; scaleX = 1.12f; scaleY = 1.12f; alpha = 0.9f }
                                    }
                                    .zIndex(if (isDragged) 1f else 0f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .then(if (content.refs.getOrNull(i)?.id == com.appname.onehand.core.model.ActionIds.GRID_SPACE) Modifier else Modifier.clickable { content.refs.getOrNull(i)?.let(onRun); onClose() })
                                    .pointerInput(i, canReorder, idx) {
                                        if (!canReorder) return@pointerInput
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { dragging = i; dragOff = androidx.compose.ui.geometry.Offset.Zero },
                                            onDrag = { change, amount -> change.consume(); dragOff += amount },
                                            onDragEnd = {
                                                val from = bounds[i]
                                                val centre = from?.center?.plus(dragOff)
                                                val target = if (centre == null) null else idx.firstOrNull { it != i && bounds[it]?.contains(centre) == true }
                                                if (target != null) {
                                                    val a = order.indexOf(i)
                                                    val b = order.indexOf(target)
                                                    order.add(b, order.removeAt(a))
                                                    RingReorderBridge.handler?.invoke(content.ringId, order.map { content.refs[it] })
                                                }
                                                dragging = null; dragOff = androidx.compose.ui.geometry.Offset.Zero
                                            },
                                            onDragCancel = { dragging = null; dragOff = androidx.compose.ui.geometry.Offset.Zero },
                                        )
                                    }
                                    .padding(2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (content.refs.getOrNull(i)?.id == com.appname.onehand.core.model.ActionIds.GRID_SPACE) Spacer(Modifier.size(iconSize.dp))
                                else GridIcon(item, iconSize, content.roundness, tileColor, iconTint)
                                if (content.labels && content.refs.getOrNull(i)?.id != com.appname.onehand.core.model.ActionIds.GRID_SPACE) Text(item.label, fontSize = gs.labelSp.sp, color = textColor, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                        // Keep the last row's icons on the same columns as the rows above.
                        val usedCols = row.sumOf { com.appname.onehand.core.model.GridLayout.spanOf(content.refs.getOrNull(it), content.columns) }
                        repeat(content.columns - usedCols) { Spacer(Modifier.width((content.iconDp + 8).dp)) }
                    }
                }
            }
        }
        if (pages.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages.size) { p ->
                Box(Modifier.size(if (p == pager.currentPage) 8.dp else 6.dp).clip(CircleShape).background(if (p == pager.currentPage) c.onSurface else c.onSurface.copy(alpha = 0.35f)))
            }
        }
    }
}

/** One icon of the grid: app pictures as they are, other icons on a soft rounded tile. */
@Composable
private fun GridIcon(item: PieItemUi, size: Int, roundness: Int, tileColor: Color? = null, iconTint: Color? = null) {
    val c = MaterialTheme.colorScheme
    val painter = com.appname.onehand.core.ui.pie.rememberPieIconPainter(item.icon)
    val tile = RoundedCornerShape((size * roundness / 100f).dp)
    when (item.icon) {
        is com.appname.onehand.core.actions.PieIcon.Bitmap -> Image(painter!!, item.label, Modifier.size(size.dp).clip(tile), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        else -> Box(Modifier.size(size.dp).clip(tile).background(tileColor ?: c.secondaryContainer), contentAlignment = Alignment.Center) {
            if (painter != null) Icon(painter, item.label, Modifier.size((size / 2).dp), tint = iconTint ?: c.onSecondaryContainer)
            else Text((item.icon as? com.appname.onehand.core.actions.PieIcon.Text)?.text ?: item.label.take(2), style = MaterialTheme.typography.titleMedium, color = iconTint ?: c.onSecondaryContainer)
        }
    }
}

@Composable
private fun AppDrawerPanel(apps: InstalledApps, onLaunch: (ActionRef) -> Unit) {
    var query by remember { mutableStateOf("") }
    val all by produceState(emptyList<AppEntry>()) { value = apps.launchable() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringRes(R.string.panel_search_apps)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true, shape = CircleShape,
        )
        val q = query.trim().lowercase()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(76.dp),
            modifier = Modifier.heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(all.filter { q.isEmpty() || it.label.lowercase().contains(q) }, key = { it.packageName + it.activity }) { app ->
                val icon = remember(app.packageName) { apps.icon(app.packageName) }
                Column(
                    Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onLaunch(ActionRef.app(app.packageName, app.activity, app.label)) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (icon != null) Image(icon, null, Modifier.size(48.dp))
                    Text(app.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun stringRes(id: Int, vararg args: Any): String = androidx.compose.ui.res.stringResource(id, *args)

/**
 * Lets a finger that is still down on a handle point at items of the panel that its swipe opened:
 * panels register where their items are, the controller feeds the finger position, and lifting the finger runs the item under it.
 */
object HoverBridge {
    val pointer = kotlinx.coroutines.flow.MutableStateFlow<androidx.compose.ui.geometry.Offset?>(null)
    private val targets = java.util.concurrent.ConcurrentHashMap<Any, Pair<androidx.compose.ui.geometry.Rect, ActionRef>>()

    fun set(key: Any, rect: androidx.compose.ui.geometry.Rect, ref: ActionRef) { targets[key] = rect to ref }
    fun remove(key: Any) { targets.remove(key) }
    fun rect(key: Any) = targets[key]?.first
    fun clear() { targets.clear(); pointer.value = null }

    /** The item under the finger, if any. */
    fun hit(): ActionRef? {
        val p = pointer.value ?: return null
        return targets.values.firstOrNull { it.first.contains(p) }?.second
    }
}

/** Marks an item of a panel as something a finger can point at (see [HoverBridge]); it lights up while pointed at. */
@Composable
internal fun Modifier.hoverTarget(key: Any, ref: ActionRef?, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(18.dp)): Modifier {
    if (ref == null || ref.id == com.appname.onehand.core.model.ActionIds.GRID_SPACE) return this
    val view = LocalView.current
    val pointer by HoverBridge.pointer.collectAsState()
    androidx.compose.runtime.DisposableEffect(key) { onDispose { HoverBridge.remove(key) } }
    val on = pointer?.let { HoverBridge.rect(key)?.contains(it) } == true
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
    return this
        .onGloballyPositioned {
            val loc = IntArray(2)
            view.getLocationOnScreen(loc)
            HoverBridge.set(key, it.boundsInWindow().translate(loc[0].toFloat(), loc[1].toFloat()), ref)
        }
        .then(if (on) Modifier.background(tint, shape) else Modifier)
}

/** Lets the grid panel save a new icon order without knowing about settings storage. */
object RingReorderBridge {
    var handler: ((ringId: String, refs: List<ActionRef>) -> Unit)? = null
}

/** Recent-apps look for the current screen, set by the controller. */
object RecentsBridge {
    val prefs = kotlinx.coroutines.flow.MutableStateFlow(com.appname.onehand.core.model.RecentsPrefs())
}

/** A ring as a list of rows by the screen edge, level with where it was opened; scrolls when there are many. */
@Composable
private fun RingListPanel(content: PanelContent.RingList, onClose: () -> Unit, onRun: (ActionRef) -> Unit, onCloseApp: suspend (String) -> Boolean) {
    val c = MaterialTheme.colorScheme
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closed by remember(content) { mutableStateOf(setOf<Int>()) }
    val look by RecentsBridge.prefs.collectAsState()
    // Recent apps follow their own look settings; other rings use a plain default.
    val p = if (content.recents) look else com.appname.onehand.core.model.RecentsPrefs()
    val shape = RoundedCornerShape((p.cornerDp + 6).dp)
    val iconsOnly = content.recents && p.shape == com.appname.onehand.core.model.RecentsShape.ICONS
    val pills = content.recents && p.shape == com.appname.onehand.core.model.RecentsShape.PILLS
    val rowBg = if (p.bgColor != 0L) Color(p.bgColor) else null
    val rowText = if (p.textColor != 0L) Color(p.textColor) else c.onSurface
    val rowBorder = if (p.borderDp > 0) Modifier.border(p.borderDp.dp, if (p.borderColor != 0L) Color(p.borderColor) else c.outlineVariant, if (pills) CircleShape else shape) else Modifier
    val weight = if (p.boldText) FontWeight.Bold else FontWeight.Normal
    val place = if (content.anchorY < 0f) Modifier else Modifier.layout { measurable, constraints ->
        val pl = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val x = if (content.side == Edge.RIGHT) constraints.maxWidth - pl.width else 0
        val y = (content.anchorY - pl.height / 2f).toInt().coerceIn(0, (constraints.maxHeight - pl.height).coerceAtLeast(0))
        layout(constraints.maxWidth, constraints.maxHeight) { pl.place(x, y) }
    }
    Column(
        place
            .padding(12.dp)
            .then(if (iconsOnly) Modifier.width((p.iconDp + 20).dp) else Modifier.width(p.widthDp.dp))
            .heightIn(max = 520.dp)
            .then(if (pills) Modifier else Modifier.clip(shape).background((rowBg ?: c.surfaceContainerHigh).copy(alpha = p.opacity / 100f)).border(1.dp, c.outlineVariant.copy(alpha = 0.6f), shape))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .verticalScroll(rememberScrollState())
            .padding(if (pills) 0.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(p.gapDp.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content.ui.forEachIndexed { i, item ->
            if (i in closed) return@forEachIndexed
            if (pills) {
                // The look of the list that opens from the pie: a rounded pill per app with a round close button.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = p.rowDp.dp).hoverTarget(i, content.refs.getOrNull(i), CircleShape).clip(CircleShape)
                        .background((rowBg ?: c.surfaceContainerHighest).copy(alpha = p.opacity / 100f))
                        .then(rowBorder)
                        .clickable { content.refs.getOrNull(i)?.let(onRun); onClose() }
                        .peekTarget(content.refs.getOrNull(i)?.id?.takeIf { content.recents })
                        .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GridIcon(item, p.iconDp, 35)
                    if (p.showText) Text(item.label, fontSize = p.textSp.sp, fontWeight = weight, color = rowText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                    if (p.closeButton) {
                        val pkg = content.refs.getOrNull(i)?.id
                        Box(
                            Modifier.size((p.iconDp * 0.85f).dp).clip(CircleShape).background(c.onSurface.copy(alpha = 0.12f))
                                .clickable { if (pkg != null) scope.launch { if (onCloseApp(pkg)) closed = closed + i } },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Close, null, Modifier.size((p.iconDp * 0.5f).dp)) }
                    }
                }
                return@forEachIndexed
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = p.rowDp.dp).hoverTarget(i, content.refs.getOrNull(i), RoundedCornerShape(p.cornerDp.dp)).clip(RoundedCornerShape(p.cornerDp.dp))
                    .clickable { content.refs.getOrNull(i)?.let(onRun); onClose() }
                    .peekTarget(content.refs.getOrNull(i)?.id?.takeIf { content.recents })
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (iconsOnly) Arrangement.Center else Arrangement.spacedBy(12.dp),
            ) {
                GridIcon(item, p.iconDp, 35)
                if (!iconsOnly && p.showText) Text(item.label, fontSize = p.textSp.sp, fontWeight = weight, color = rowText, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (content.recents && p.closeButton && !iconsOnly) {
                    val pkg = content.refs.getOrNull(i)?.id
                    Box(
                        Modifier.size((p.iconDp * 0.85f).dp).clip(CircleShape).background(c.onSurface.copy(alpha = 0.12f))
                            .clickable { if (pkg != null) scope.launch { if (onCloseApp(pkg)) closed = closed + i } },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, null, Modifier.size((p.iconDp * 0.5f).dp), tint = c.onSurface) }
                }
            }
        }
        if (content.ui.isEmpty()) Text(stringRes(R.string.panel_recent_empty), modifier = Modifier.padding(12.dp))
    }
}

/** A live widget inside a grid: a brightness or volume bar, the clock, or the battery. */
@Composable
private fun GridWidget(id: String, controls: SystemControls, onRun: (ActionRef) -> Unit) {
    val c = MaterialTheme.colorScheme
    val box = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceContainerHighest).padding(horizontal = 14.dp, vertical = 8.dp)
    if (id.startsWith(com.appname.onehand.core.model.AppWidgetRefs.PREFIX)) { AppWidgetBox(id, box); return }
    when (id) {
        com.appname.onehand.core.model.ActionIds.GRID_W_BRIGHTNESS, com.appname.onehand.core.model.ActionIds.GRID_W_VOLUME -> {
            val target = if (id == com.appname.onehand.core.model.ActionIds.GRID_W_BRIGHTNESS) com.appname.onehand.core.model.SliderTarget.BRIGHTNESS else com.appname.onehand.core.model.SliderTarget.MEDIA_VOLUME
            var value by remember { mutableStateOf(controls.readSlider(target)) }
            Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringRes(if (target == com.appname.onehand.core.model.SliderTarget.BRIGHTNESS) R.string.grid_w_brightness else R.string.grid_w_volume), style = MaterialTheme.typography.labelLarge)
                androidx.compose.material3.Slider(value, { value = it; controls.writeSlider(target, it) }, Modifier.weight(1f))
            }
        }
        com.appname.onehand.core.model.ActionIds.GRID_W_MEDIA -> {
            val np by com.appname.onehand.core.actions.NowPlayingBridge.state.collectAsState()
            Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (np.active) np.title.ifBlank { stringRes(R.string.grid_w_media) } else stringRes(R.string.grid_w_nothing_playing), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (np.artist.isNotBlank()) Text(np.artist, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = { com.appname.onehand.core.actions.NowPlayingBridge.previous() }) { Icon(Icons.Rounded.SkipPrevious, null) }
                IconButton(onClick = { com.appname.onehand.core.actions.NowPlayingBridge.playPause() }) { Icon(if (np.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null) }
                IconButton(onClick = { com.appname.onehand.core.actions.NowPlayingBridge.next() }) { Icon(Icons.Rounded.SkipNext, null) }
            }
        }
        com.appname.onehand.core.model.ActionIds.GRID_W_WIFI, com.appname.onehand.core.model.ActionIds.GRID_W_BLUETOOTH -> {
            val context = LocalContext.current
            val wifi = id == com.appname.onehand.core.model.ActionIds.GRID_W_WIFI
            val on by produceState<Boolean?>(null) {
                while (true) {
                    value = runCatching {
                        if (wifi) context.getSystemService(android.net.wifi.WifiManager::class.java)?.isWifiEnabled
                        else context.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.isEnabled
                    }.getOrNull()
                    delay(2000)
                }
            }
            Row(
                box.clickable { onRun(ActionRef.action(if (wifi) com.appname.onehand.core.model.ActionIds.WIFI_SETTINGS else com.appname.onehand.core.model.ActionIds.BLUETOOTH_SETTINGS)) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringRes(if (wifi) R.string.grid_w_wifi else R.string.grid_w_bluetooth), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(stringRes(when (on) { true -> R.string.grid_w_on; false -> R.string.grid_w_off; null -> R.string.grid_w_unknown }), color = if (on == true) c.primary else c.onSurfaceVariant)
            }
        }
        com.appname.onehand.core.model.ActionIds.GRID_W_TIMER -> {
            val context = LocalContext.current
            Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringRes(R.string.grid_w_timer), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                listOf(1, 5, 10, 15).forEach { min ->
                    androidx.compose.material3.FilledTonalButton(
                        onClick = {
                            val i = Intent(android.provider.AlarmClock.ACTION_SET_TIMER)
                                .putExtra(android.provider.AlarmClock.EXTRA_LENGTH, min * 60)
                                .putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(i) }
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
                    ) { Text("$min") }
                }
            }
        }
        com.appname.onehand.core.model.ActionIds.GRID_W_CLOCK -> {
            val context = LocalContext.current
            val now by produceState(System.currentTimeMillis()) { while (true) { delay(1000); value = System.currentTimeMillis() } }
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
            Column(box, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(java.text.SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now)), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(java.text.SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            }
        }
        else -> {
            val context = LocalContext.current
            val info by produceState(0 to false) {
                while (true) {
                    val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
                    val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                    val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
                    value = (if (scale > 0) level * 100 / scale else 0) to (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)
                    delay(5000)
                }
            }
            Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringRes(R.string.grid_w_battery), style = MaterialTheme.typography.labelLarge)
                androidx.compose.material3.LinearProgressIndicator(progress = { info.first / 100f }, modifier = Modifier.weight(1f))
                Text("${info.first}%" + if (info.second) " ⚡" else "", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Free layout: every item sits where it was put, at its own size. */
@Composable
private fun FreeGridBox(content: PanelContent.Grid, controls: SystemControls, onClose: () -> Unit, onRun: (ActionRef) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(content.freeHeightDp.dp)) {
        val w = maxWidth.value
        val h = maxHeight.value
        content.refs.forEachIndexed { i, r ->
            if (r.id == com.appname.onehand.core.model.ActionIds.GRID_DIVIDER || r.id == com.appname.onehand.core.model.ActionIds.GRID_SPACE) return@forEachIndexed
            if (com.appname.onehand.core.model.GridLayout.isFullRow(r)) {
                val y = if (r.fy < 0f) com.appname.onehand.core.model.GridFree.autoXY(i, content.columns, content.iconDp).second else r.fy * (h - 64f).coerceAtLeast(0f)
                Box(Modifier.offset(y = y.dp).fillMaxWidth()) { GridWidget(r.id, controls, onRun) }
                return@forEachIndexed
            }
            val size = com.appname.onehand.core.model.GridFree.sizeDp(r.span.coerceIn(1, 4), content.iconDp)
            val (x, y) = com.appname.onehand.core.model.GridFree.xy(r, i, content.columns, content.iconDp, w, h)
            Column(
                Modifier.offset(x.dp, y.dp).width(size.dp).hoverTarget(i, r).clip(RoundedCornerShape(18.dp)).clickable { onRun(r); onClose() },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GridIcon(content.items[i], size, content.roundness, if (content.style.tileColor != 0L) Color(content.style.tileColor) else null, if (content.style.iconColor != 0L) Color(content.style.iconColor) else null)
                if (content.labels) Text(content.items[i].label, fontSize = content.style.labelSp.sp, color = if (content.style.textColor != 0L) Color(content.style.textColor) else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** An Android app widget inside a grid. If it was never allowed (or its app is gone) a small card explains it. */
@Composable
private fun AppWidgetBox(id: String, box: Modifier) {
    val context = LocalContext.current
    val widgetId = com.appname.onehand.core.model.AppWidgetRefs.widgetId(id) ?: return
    androidx.compose.runtime.DisposableEffect(Unit) {
        com.appname.onehand.core.ui.AppWidgetsHost.acquire(context)
        onDispose { com.appname.onehand.core.ui.AppWidgetsHost.release() }
    }
    val info = remember(widgetId) { android.appwidget.AppWidgetManager.getInstance(context).getAppWidgetInfo(widgetId) }
    if (info == null) {
        val provider = com.appname.onehand.core.model.AppWidgetRefs.provider(id)?.let { android.content.ComponentName.unflattenFromString(it) }
        Row(box, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringRes(R.string.appwidget_missing), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            if (provider != null) androidx.compose.material3.FilledTonalButton(
                onClick = { runCatching { context.startActivity(com.appname.onehand.core.ui.AppWidgetsHost.bindFlow(context, widgetId, provider)) } },
            ) { Text(stringRes(R.string.appwidget_allow)) }
        }
        return
    }
    val density = LocalDensity.current.density
    val h = (info.minHeight / density).coerceIn(56f, 380f).dp
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx -> com.appname.onehand.core.ui.AppWidgetsHost.host(ctx).createView(ctx, widgetId, info) },
        modifier = Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(18.dp)),
    )
}
