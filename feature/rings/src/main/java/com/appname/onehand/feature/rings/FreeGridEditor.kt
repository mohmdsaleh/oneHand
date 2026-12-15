package com.appname.onehand.feature.rings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.model.ActionIds
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.GridFree
import com.appname.onehand.core.model.GridLayout
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.ui.pie.rememberPieIconPainter
import com.appname.onehand.core.ui.pie.toPieItem
import com.appname.onehand.core.ui.rememberUiDeps

/** The free grid as a canvas: drag every item where you want it, tap one to change its size. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FreeGridEditor(ring: RingConfig, rings: List<RingConfig>, onSnap: (Int) -> Unit, onItems: (List<ActionRef>) -> Unit) {
    val c = MaterialTheme.colorScheme
    val deps = rememberUiDeps()
    val density = LocalDensity.current.density
    val items = remember(ring.items, rings) { ring.items.map { deps.resolver().resolve(it, rings).toPieItem() } }
    var selected by remember { mutableStateOf<Int?>(null) }
    val drag = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    // History: every change goes through [commit]; changes made elsewhere clear it, so undo never drops them.
    val undo = remember(ring.id) { androidx.compose.runtime.mutableStateListOf<List<ActionRef>>() }
    val redo = remember(ring.id) { androidx.compose.runtime.mutableStateListOf<List<ActionRef>>() }
    var emitted by remember(ring.id) { mutableStateOf<List<ActionRef>?>(null) }
    androidx.compose.runtime.LaunchedEffect(ring.items) {
        if (emitted != null && ring.items != emitted) { undo.clear(); redo.clear() }
    }
    fun commit(list: List<ActionRef>) {
        undo.add(ring.items)
        if (undo.size > 50) undo.removeAt(0)
        redo.clear()
        emitted = list
        onItems(list)
    }
    var guideX by remember { mutableStateOf<Float?>(null) }
    var guideY by remember { mutableStateOf<Float?>(null) }
    val shape = RoundedCornerShape(24.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(ring.gridFreeHeightDp.dp).clip(shape)
                .background(c.surfaceContainerHigh.copy(alpha = ring.gridOpacity / 100f))
                .border(1.dp, c.outlineVariant, shape),
        ) {
            val w = maxWidth.value
            val h = maxHeight.value
            // Where item [i] lands when dropped at [raw]: pulled to the grid or to other items' edges; plus the guide lines to draw.
            fun snapAt(i: Int, raw: Pair<Float, Float>, size: Int): List<Float?> {
                val others = ring.items.indices.filter { it != i && !GridLayout.isFullRow(ring.items[it]) && ring.items[it].id != ActionIds.GRID_DIVIDER && ring.items[it].id != ActionIds.GRID_SPACE }
                    .map { j -> GridFree.xy(ring.items[j], j, ring.gridColumns, ring.gridIconDp, w, h) to GridFree.sizeDp(ring.items[j].span.coerceIn(1, 4), ring.gridIconDp) }
                val sx = GridFree.snap(raw.first, ring.gridSnapDp, others.flatMap { (p, sz) -> listOf(p.first, p.first + sz - size) })
                val sy = GridFree.snap(raw.second, ring.gridSnapDp, others.flatMap { (p, sz) -> listOf(p.second, p.second + sz - size) })
                return listOf(sx.first, sy.first, sx.second, sy.second)
            }
            if (ring.gridSnapDp > 0) androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(ring.gridFreeHeightDp.dp)) {
                val step = ring.gridSnapDp * this.density
                var gx = 0f
                while (gx < size.width) { drawLine(c.outlineVariant.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(gx, 0f), androidx.compose.ui.geometry.Offset(gx, size.height)); gx += step }
                var gy = 0f
                while (gy < size.height) { drawLine(c.outlineVariant.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, gy), androidx.compose.ui.geometry.Offset(size.width, gy)); gy += step }
            }
            guideX?.let { gx -> Box(Modifier.offset(x = gx.dp).width(1.dp).height(ring.gridFreeHeightDp.dp).background(c.primary)) }
            guideY?.let { gy -> Box(Modifier.offset(y = gy.dp).fillMaxWidth().height(1.dp).background(c.primary)) }
            ring.items.forEachIndexed { i, r ->
                if (r.id == ActionIds.GRID_DIVIDER || r.id == ActionIds.GRID_SPACE) return@forEachIndexed
                val full = GridLayout.isFullRow(r)
                val size = if (full) 48 else GridFree.sizeDp(r.span.coerceIn(1, 4), ring.gridIconDp)
                val base = if (full) {
                    0f to (if (r.fy < 0f) GridFree.autoXY(i, ring.gridColumns, ring.gridIconDp).second else r.fy * (h - 48f).coerceAtLeast(0f))
                } else GridFree.xy(r, i, ring.gridColumns, ring.gridIconDp, w, h)
                val raw = drag[i] ?: base
                val (x, y) = if (drag[i] != null && !full) snapAt(i, raw, size).let { it[0]!! to it[1]!! } else raw
                val tileModifier = Modifier
                    .offset(x.dp, y.dp)
                    .then(if (full) Modifier.fillMaxWidth().height(48.dp) else Modifier.size(size.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .then(if (selected == i) Modifier.border(2.dp, c.primary, RoundedCornerShape(14.dp)) else Modifier)
                    .clickable { selected = i }
                    .pointerInput(i, ring.items) {
                        detectDragGestures(
                            onDragStart = { selected = i; drag[i] = base },
                            onDrag = { change, amount ->
                                change.consume()
                                val cur = drag[i] ?: base
                                val now = (cur.first + amount.x / density) to (cur.second + amount.y / density)
                                drag[i] = now
                                if (!full) snapAt(i, now, size).let { guideX = it[2]; guideY = it[3] }
                            },
                            onDragEnd = {
                                val end = drag.remove(i)
                                guideX = null; guideY = null
                                if (end != null) {
                                    val sn = if (full) null else snapAt(i, end, size)
                                    val sx = sn?.get(0) ?: end.first
                                    val sy = sn?.get(1) ?: end.second
                                    val (fx, fy) = if (full) 0f to (if (h - 48f > 0f) end.second / (h - 48f) else 0f)
                                    else GridFree.fraction(sx, sy, size, w, h)
                                    commit(ring.items.mapIndexed { j, it -> if (j == i) it.withPos(fx, fy) else it })
                                }
                            },
                            onDragCancel = { drag.remove(i); guideX = null; guideY = null },
                        )
                    }
                if (full) Box(tileModifier.background(c.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                    Text(items[i].label, style = MaterialTheme.typography.labelLarge)
                } else {
                    val painter = rememberPieIconPainter(items[i].icon)
                    val tile = RoundedCornerShape((size * ring.gridRoundness / 100f).dp)
                    if (items[i].icon is PieIcon.Bitmap && painter != null) Image(painter, items[i].label, tileModifier.clip(tile))
                    else Box(tileModifier.clip(tile).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
                        if (painter != null) Icon(painter, items[i].label, Modifier.size((size / 2).dp), tint = c.onSecondaryContainer)
                        else Text(items[i].label.take(2), color = c.onSecondaryContainer)
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(enabled = undo.isNotEmpty(), onClick = {
                val prev = undo.removeAt(undo.lastIndex)
                redo.add(ring.items)
                emitted = prev
                onItems(prev)
            }) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.free_undo)) }
            IconButton(enabled = redo.isNotEmpty(), onClick = {
                val next = redo.removeAt(redo.lastIndex)
                undo.add(ring.items)
                emitted = next
                onItems(next)
            }) { Icon(Icons.AutoMirrored.Rounded.Redo, stringResource(R.string.free_redo)) }
            Text(stringResource(R.string.free_snap), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
            listOf(0, 8, 16, 24).forEach { g ->
                FilterChip(selected = ring.gridSnapDp == g, onClick = { onSnap(g) }, label = { Text(if (g == 0) stringResource(R.string.free_snap_off) else "$g") })
            }
        }
        val sel = selected?.takeIf { it in ring.items.indices }
        if (sel == null) {
            Text(stringResource(R.string.free_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        } else {
            val r = ring.items[sel]
            Text(items[sel].label, style = MaterialTheme.typography.labelLarge)
            if (!GridLayout.isFullRow(r)) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..4).forEach { n ->
                    FilterChip(
                        selected = r.span == n,
                        onClick = { commit(ring.items.mapIndexed { j, it -> if (j == sel) it.withSpan(n) else it }) },
                        label = { Text("×$n") },
                    )
                }
                TextButton(onClick = { commit(ring.items.mapIndexed { j, it -> if (j == sel) it.copy(fx = -1f, fy = -1f) else it }) }) {
                    Text(stringResource(R.string.free_reset_pos))
                }
            }
        }
    }
}
