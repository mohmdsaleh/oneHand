package com.appname.onehand.core.overlay

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.Corner
import com.appname.onehand.core.model.FrameStyle
import com.appname.onehand.core.model.Mark

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp, modifier = Modifier.padding(top = 6.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

@Composable
private fun Line(content: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { content() }
}

@Composable
private fun Choice(label: Int, on: Boolean, onClick: () -> Unit) =
    FilterChip(selected = on, onClick = onClick, label = { Text(stringResource(label)) })

/** Background, margin, corners, shadow and phone body; applied as one step that can be undone. */
@Composable
internal fun FramePanel(onApply: (FrameStyle) -> Unit) {
    var style by remember { mutableStateOf(FrameStyle()) }
    Panel {
        Line {
            FrameStyle.backgrounds.forEachIndexed { i, (from, to) ->
                Box(
                    Modifier.size(34.dp)
                        .background(if (from == 0) SolidColor(Color.Transparent) else Brush.linearGradient(listOf(Color(from), Color(to))), CircleShape)
                        .border(if (style.background == i) 3.dp else 1.dp, if (style.background == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { style = style.copy(background = i) },
                    contentAlignment = Alignment.Center,
                ) { if (from == 0) Text("∅") }
            }
        }
        Line {
            listOf(R.string.frame_small, R.string.frame_medium, R.string.frame_large).forEachIndexed { i, label ->
                Choice(label, style.padding == i) { style = style.copy(padding = i) }
            }
        }
        Line {
            Choice(R.string.frame_round, style.round) { style = style.copy(round = !style.round) }
            Choice(R.string.markup_shadow, style.shadow) { style = style.copy(shadow = !style.shadow) }
            Choice(R.string.frame_phone, style.phone) { style = style.copy(phone = !style.phone) }
            Button(onClick = { onApply(style) }) { Text(stringResource(R.string.frame_apply)) }
        }
    }
}

/** Every mark, the top one first. Tap to select it; hide, lock, move or delete it. */
@Composable
internal fun LayersPanel(view: MarkupView, version: Int, name: @Composable (Mark) -> String, onChanged: () -> Unit) {
    Panel {
        val marks = if (version >= 0) view.marks else emptyList()
        if (marks.isEmpty()) Text(stringResource(R.string.layers_empty), style = MaterialTheme.typography.bodySmall)
        Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            marks.indices.reversed().forEach { i ->
                val mark = marks[i]
                Row(
                    Modifier.fillMaxWidth()
                        .background(if (i in view.selection) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, RoundedCornerShape(10.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.padding(horizontal = 6.dp).size(12.dp).background(Color(mark.color or (0xFF shl 24)), CircleShape))
                    Text(
                        name(mark) + if (mark.text.isNotEmpty() && !mark.text.startsWith("img:")) "  ${mark.text}" else "",
                        Modifier.weight(1f).clickable { view.selectOnly(i); onChanged() }.padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (mark.hidden) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                    )
                    IconAct(if (mark.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, R.string.layers_show, size = 30) { view.toggleHidden(i); onChanged() }
                    IconAct(Icons.Rounded.KeyboardArrowUp, R.string.snip_front, enabled = i < marks.lastIndex, size = 30) { view.stepLayer(i, 1); onChanged() }
                    IconAct(Icons.Rounded.KeyboardArrowDown, R.string.snip_back, enabled = i > 0, size = 30) { view.stepLayer(i, -1); onChanged() }
                    IconAct(if (mark.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, R.string.snip_lock, selected = mark.locked, size = 30) { view.toggleLockAt(i); onChanged() }
                    IconAct(Icons.Rounded.Delete, R.string.shelf_delete, enabled = !mark.locked, size = 30) { view.removeAt(i); onChanged() }
                }
            }
        }
    }
}

/** The watermark and signature put on every picture that leaves the editor. */
@Composable
internal fun BrandPanel(context: Context) {
    var brand by remember { mutableStateOf(MarkStore.brand(context)) }
    fun keep(next: MarkStore.Brand) {
        brand = next
        MarkStore.saveBrand(context, next)
    }
    val corners = listOf(Corner.TOP_LEFT to "↖", Corner.TOP_RIGHT to "↗", Corner.CENTER to "•", Corner.BOTTOM_LEFT to "↙", Corner.BOTTOM_RIGHT to "↘")
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(brand.auto, { keep(brand.copy(auto = it)) })
            Text(stringResource(R.string.brand_auto), style = MaterialTheme.typography.bodyMedium)
        }
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(10.dp)) {
                if (brand.text.isEmpty()) Text(stringResource(R.string.brand_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    brand.text, { keep(brand.copy(text = it.take(60))) }, Modifier.fillMaxWidth(), singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Line { corners.forEach { (c, label) -> FilterChip(brand.textCorner == c, { keep(brand.copy(textCorner = c)) }, { Text(label) }) } }
        Text(stringResource(R.string.brand_signature), style = MaterialTheme.typography.labelMedium)
        val names = remember { MarkStore.stamps(context) }
        if (names.isEmpty()) Text(stringResource(R.string.brand_signature_none), style = MaterialTheme.typography.bodySmall)
        Line {
            names.forEach { name ->
                val picture = remember(name) { MarkStore.stamp(context, name)?.asImageBitmap() }
                if (picture != null) Image(
                    picture, null,
                    Modifier.size(46.dp)
                        .border(if (brand.signature == name) 3.dp else 1.dp, if (brand.signature == name) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                        .clickable { keep(brand.copy(signature = if (brand.signature == name) "" else name)) }.padding(3.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        if (brand.signature.isNotEmpty()) Line {
            corners.forEach { (c, label) -> FilterChip(brand.signatureCorner == c, { keep(brand.copy(signatureCorner = c)) }, { Text(label) }) }
        }
    }
}

/** Moving between the pictures being worked on, and what to do with all of them. */
@Composable
internal fun PageBar(page: Int, count: Int, onPage: (Int) -> Unit, onRemove: () -> Unit, onPdfShare: () -> Unit, onPdfSave: () -> Unit, onShare: () -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, shadowElevation = 4.dp, modifier = Modifier.padding(top = 4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAct(Icons.Rounded.KeyboardArrowUp, R.string.pages_previous, enabled = page > 0, size = 34) { onPage(page - 1) }
            Text("${page + 1} / $count", style = MaterialTheme.typography.labelLarge)
            IconAct(Icons.Rounded.KeyboardArrowDown, R.string.pages_next, enabled = page < count - 1, size = 34) { onPage(page + 1) }
            IconAct(Icons.Rounded.Delete, R.string.pages_remove, size = 34, onClick = onRemove)
            Text("PDF ↗", Modifier.clickable(onClick = onPdfShare).padding(8.dp), style = MaterialTheme.typography.labelLarge)
            Text("PDF ⤓", Modifier.clickable(onClick = onPdfSave).padding(8.dp), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.pages_share_all), Modifier.clickable(onClick = onShare).padding(8.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}
