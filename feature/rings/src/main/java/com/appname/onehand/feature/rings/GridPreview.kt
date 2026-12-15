package com.appname.onehand.feature.rings

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.model.ActionIds
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.ui.pie.rememberPieIconPainter
import com.appname.onehand.core.ui.pie.toPieItem
import com.appname.onehand.core.ui.rememberUiDeps

/** A small copy of the grid exactly as it will look when opened, updated as the ring's settings change. */
@Composable
fun GridPreview(ring: RingConfig, rings: List<RingConfig>) {
    val c = MaterialTheme.colorScheme
    val deps = rememberUiDeps()
    val items = remember(ring.items, rings) { ring.items.map { deps.resolver().resolve(it, rings).toPieItem() } }
    val gs = ring.gridStyle
    val textColor = if (gs.textColor != 0L) androidx.compose.ui.graphics.Color(gs.textColor) else c.onSurface
    val tileColor = if (gs.tileColor != 0L) androidx.compose.ui.graphics.Color(gs.tileColor) else c.secondaryContainer
    val iconColor = if (gs.iconColor != 0L) androidx.compose.ui.graphics.Color(gs.iconColor) else c.onSecondaryContainer
    val shape = RoundedCornerShape((ring.gridIconDp * ring.gridRoundness / 100f * 1.4f + 14f).dp)
    val size = (ring.gridIconDp * 0.7f).dp
    val rows = remember(ring.items, ring.gridColumns) { com.appname.onehand.core.model.GridLayout.rows(ring.items, ring.items.indices.toList(), ring.gridColumns) }
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background((if (gs.bgColor != 0L) androidx.compose.ui.graphics.Color(gs.bgColor) else c.surfaceContainerHigh).copy(alpha = ring.gridOpacity / 100f))
            .then(if (gs.borderDp > 0) Modifier.border(gs.borderDp.dp, if (gs.borderColor != 0L) androidx.compose.ui.graphics.Color(gs.borderColor) else c.outlineVariant.copy(alpha = 0.6f), shape) else Modifier)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy((gs.gapDp * 0.8f).dp),
    ) {
        if (items.isEmpty()) Text(stringResource(R.string.ring_preview_empty), style = MaterialTheme.typography.bodySmall)
        rows.forEach { row ->
            if (row.size == 1 && ring.items[row[0]].id == ActionIds.GRID_DIVIDER) {
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).height(1.dp).background(c.outlineVariant))
                return@forEach
            }
            if (row.size == 1 && com.appname.onehand.core.model.GridLayout.isFullRow(ring.items[row[0]])) {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHighest).padding(8.dp)) {
                    Text(items[row[0]].label, style = MaterialTheme.typography.labelLarge)
                }
                return@forEach
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                row.forEach { i ->
                    val item = items[i]
                    val span = com.appname.onehand.core.model.GridLayout.spanOf(ring.items[i], ring.gridColumns)
                    val size = size * span + 8.dp * (span - 1)
                    Column(Modifier.width((size + 8.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (ring.items[i].id == ActionIds.GRID_SPACE) Spacer(Modifier.size(size))
                        else {
                            val painter = rememberPieIconPainter(item.icon)
                            val tile = RoundedCornerShape((size.value * ring.gridRoundness / 100f).dp)
                            if (item.icon is PieIcon.Bitmap && painter != null) Image(painter, item.label, Modifier.size(size).clip(tile))
                            else Box(Modifier.size(size).clip(tile).background(tileColor), contentAlignment = Alignment.Center) {
                                if (painter != null) Icon(painter, item.label, Modifier.size(size / 2), tint = iconColor)
                                else Text(item.label.take(2), color = iconColor)
                            }
                            if (ring.gridLabels) Text(item.label, fontSize = (gs.labelSp * 0.9f).sp, color = textColor, maxLines = 1)
                        }
                    }
                }
                repeat(ring.gridColumns - row.sumOf { com.appname.onehand.core.model.GridLayout.spanOf(ring.items[it], ring.gridColumns) }) { Spacer(Modifier.width(size + 8.dp)) }
            }
        }
    }
}
