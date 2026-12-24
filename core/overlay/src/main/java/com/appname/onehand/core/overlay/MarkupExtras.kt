package com.appname.onehand.core.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appname.onehand.core.model.MarkStyle
import com.appname.onehand.core.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun Strip(content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** A round button that also answers a long press. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dot(selected: Boolean, onClick: () -> Unit, onLong: () -> Unit = {}, content: @Composable () -> Unit) {
    Box(
        Modifier.size(38.dp)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLong),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Favourite pens: tap to use one, hold to forget it, "+" keeps the current one. */
@Composable
internal fun StyleStrip(context: Context, view: MarkupView, icons: (MarkStyle) -> androidx.compose.ui.graphics.vector.ImageVector, onUsed: () -> Unit) {
    var styles by remember { mutableStateOf(MarkStore.styles(context)) }
    fun keep(next: List<MarkStyle>) {
        styles = next
        MarkStore.saveStyles(context, next)
    }
    Strip {
        Text(stringResource(R.string.markup_styles), style = MaterialTheme.typography.labelMedium)
        styles.forEach { s ->
            Dot(
                selected = false,
                onClick = {
                    // The tool first: choosing one lets go of the selection, so no drawing gets restyled.
                    view.tool = s.tool
                    view.color = s.color
                    view.weight = s.weight
                    view.filled = s.filled
                    view.dashed = s.dashed
                    view.opacity = s.opacity
                    onUsed()
                },
                onLong = { keep(styles - s) },
            ) {
                androidx.compose.material3.Icon(icons(s), null, Modifier.size((14 + s.weight.coerceAtMost(30f) * 0.4f).dp), tint = Color(s.color))
            }
        }
        IconAct(Icons.Rounded.Add, R.string.markup_style_add, size = 36) {
            keep(MarkStyle.add(styles, MarkStyle(view.tool, view.color, view.weight, view.filled, view.dashed, view.opacity)))
        }
    }
}

/** Symbols and saved pictures for the stamp tool. */
@Composable
internal fun StampStrip(context: Context, view: MarkupView, version: Int, onChanged: () -> Unit) {
    var names by remember(version) { mutableStateOf(MarkStore.stamps(context)) }
    var fromShelf by remember { mutableStateOf(false) }
    Strip {
        SYMBOLS.forEach { s ->
            Dot(view.stamp == s, onClick = { view.stamp = s; onChanged() }) {
                Text(s, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        names.forEach { name ->
            val key = "img:$name"
            val picture = remember(name) { MarkStore.stamp(context, name)?.asImageBitmap() }
            Dot(view.stamp == key, onClick = { view.stamp = key; onChanged() }, onLong = {
                MarkStore.removeStamp(context, name)
                names = MarkStore.stamps(context)
                if (view.stamp == key) view.stamp = SYMBOLS[0]
                onChanged()
            }) {
                if (picture != null) Image(picture, null, Modifier.size(30.dp), contentScale = ContentScale.Fit)
            }
        }
        IconAct(Icons.Rounded.Add, R.string.markup_stamp_add, selected = fromShelf, size = 36) { fromShelf = !fromShelf }
    }
    if (fromShelf) {
        ShelfPictures(context, R.string.markup_stamp_from_shelf) { picture ->
            MarkStore.addStamp(context, picture)?.let { view.stamp = "img:$it" }
            names = MarkStore.stamps(context)
            fromShelf = false
            onChanged()
        }
    }
}

private val SYMBOLS = listOf("✓", "✗", "★", "!", "?", "♥", "➜", "✔✔")

/** Font, rim, shadow and background for words. */
@Composable
internal fun TextStyleStrip(view: MarkupView, onChanged: () -> Unit) {
    val samples = listOf(FontFamily.SansSerif, FontFamily.Serif, FontFamily.Monospace, FontFamily.Cursive, FontFamily.SansSerif)
    Strip {
        samples.forEachIndexed { i, family ->
            FilterChip(
                selected = view.font == i,
                onClick = { view.font = i; onChanged() },
                label = { Text(if (i == 4) "Aa أ ▏" else "Aa أب", fontFamily = family) },
                shape = CircleShape,
            )
        }
        IconAct(Icons.Rounded.BorderOuter, R.string.markup_outline, selected = view.outline, size = 36) { view.outline = !view.outline; onChanged() }
        IconAct(Icons.Rounded.Layers, R.string.markup_shadow, selected = view.shadow, size = 36) { view.shadow = !view.shadow; onChanged() }
        IconAct(Icons.Rounded.FormatColorFill, R.string.markup_background, selected = view.filled, size = 36) { view.filled = !view.filled; onChanged() }
    }
}

/** The pictures on the shelf, newest first; tapping one hands it over. */
@Composable
private fun ShelfPictures(context: Context, empty: Int, onPick: (Bitmap) -> Unit) {
    val items by produceState<List<ShelfItem>?>(null) {
        value = withContext(Dispatchers.IO) {
            ShelfStore.load(context)
            ShelfStore.items.value.filter { it.isImage }.take(20)
        }
    }
    val list = items ?: return
    Strip {
        if (list.isEmpty()) Text(stringResource(empty), style = MaterialTheme.typography.bodySmall)
        list.forEach { item ->
            val small = remember(item.file) {
                BitmapFactory.decodeFile(ShelfStore.file(context, item.file).path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
            }
            if (small != null) {
                Thumb(small, onClick = { BitmapFactory.decodeFile(ShelfStore.file(context, item.file).path)?.let(onPick) })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Thumb(picture: androidx.compose.ui.graphics.ImageBitmap, onClick: () -> Unit, onLong: () -> Unit = {}) {
    Image(
        picture, null,
        Modifier.size(62.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong).padding(2.dp),
        contentScale = ContentScale.Crop,
    )
}

/** Choosing the second picture to join, and on which side. */
@Composable
internal fun JoinPanel(context: Context, onFromPhone: (Boolean) -> Unit, onPick: (Bitmap, Boolean) -> Unit) {
    var beside by remember { mutableStateOf(true) }
    PanelSurface {
        Strip {
            IconAct(Icons.Rounded.ViewColumn, R.string.markup_beside, selected = beside, size = 36) { beside = true }
            IconAct(Icons.Rounded.TableRows, R.string.markup_below, selected = !beside, size = 36) { beside = false }
            Text(stringResource(if (beside) R.string.markup_beside else R.string.markup_below), style = MaterialTheme.typography.labelMedium)
            IconAct(Icons.Rounded.PhoneAndroid, R.string.markup_from_phone, size = 36) { onFromPhone(beside) }
        }
        ShelfPictures(context, R.string.markup_join_empty) { onPick(it, beside) }
    }
}

/** Choosing one more picture to draw on. */
@Composable
internal fun NewPagePanel(context: Context, onFromPhone: () -> Unit, title: Int = R.string.pages_add, onPick: (Bitmap) -> Unit) {
    PanelSurface {
        Strip {
            Text(stringResource(title), style = MaterialTheme.typography.labelMedium)
            IconAct(Icons.Rounded.PhoneAndroid, R.string.markup_from_phone, size = 36, onClick = onFromPhone)
        }
        ShelfPictures(context, R.string.markup_join_empty, onPick)
    }
}

/** Saved drawings: tap to open and keep editing, hold to delete. */
@Composable
internal fun DrawingsPanel(context: Context, onOpen: (String) -> Unit) {
    var ids by remember { mutableStateOf(MarkStore.drawings(context)) }
    PanelSurface {
        Text(
            stringResource(if (ids.isEmpty()) R.string.markup_drawings_empty else R.string.markup_drawings_hint),
            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall,
        )
        Strip {
            ids.forEach { id ->
                val small = remember(id) { MarkStore.preview(context, id)?.asImageBitmap() }
                if (small != null) {
                    Thumb(small, onClick = { onOpen(id) }, onLong = { MarkStore.removeDrawing(context, id); ids = MarkStore.drawings(context) })
                }
            }
        }
    }
}

@Composable
private fun PanelSurface(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp, modifier = Modifier.padding(top = 6.dp)) {
        Column(Modifier.padding(vertical = 6.dp)) { content() }
    }
}
