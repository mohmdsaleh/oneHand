package com.appname.onehand.core.overlay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.Shelf
import com.appname.onehand.core.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the shelf window needs from the overlay that opened it. */
internal object ShelfBridge {
    var pin: ((android.graphics.Bitmap) -> Unit)? = null
    var screenshot: (() -> Unit)? = null
}

private enum class ShelfFilter { ALL, TEXT, PICTURES, PINNED }

/** The shelf: collect texts and pictures, then drag, copy or share them together. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShelfPanel(onScreenshot: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ShelfStore.load(context) } }
    val items by ShelfStore.items.collectAsState()
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var filter by remember { mutableStateOf(ShelfFilter.ALL) }
    var query by remember { mutableStateOf("") }
    val dropping by ShelfDrop.hovering.collectAsState()
    val shown = items.filter { item ->
        when (filter) {
            ShelfFilter.ALL -> true
            ShelfFilter.TEXT -> !item.isImage
            ShelfFilter.PICTURES -> item.isImage
            ShelfFilter.PINNED -> item.pinned
        } && (query.isBlank() || item.text.contains(query.trim(), ignoreCase = true))
    }.sortedByDescending { it.pinned }
    val picked = selected.filterTo(HashSet()) { id -> items.any { it.id == id } }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip(onClick = { pasteInto(context) }, label = { Text(stringResource(R.string.shelf_paste)) })
            AssistChip(onClick = { ShelfBridge.screenshot?.invoke() ?: onScreenshot() }, label = { Text(stringResource(R.string.shelf_shot)) })
            AssistChip(onClick = { receive(context) }, label = { Text(stringResource(R.string.shelf_receive)) })
            if (Shelf.chosen(items, picked).count { it.isImage } >= 2 && picked.isNotEmpty()) {
                AssistChip(onClick = { merge(context, Shelf.chosen(items, picked)); selected = emptySet() }, label = { Text(stringResource(R.string.snip_combine)) })
            }
            if (items.isNotEmpty()) {
                AssistChip(onClick = { share(context, Shelf.chosen(items, picked)); onClose() }, label = {
                    Text(if (picked.isEmpty()) stringResource(R.string.shelf_share_all) else stringResource(R.string.shelf_share_n, picked.size))
                })
                if (Shelf.joinedText(Shelf.chosen(items, picked)).isNotEmpty()) {
                    AssistChip(onClick = { copy(context, Shelf.chosen(items, picked).filterNot { it.isImage }) }, label = { Text(stringResource(R.string.shelf_copy_text)) })
                }
                AssistChip(
                    onClick = {
                        if (picked.isEmpty()) ShelfStore.clearUnpinned(context) else ShelfStore.remove(context, picked)
                        selected = emptySet()
                    },
                    label = { Text(stringResource(if (picked.isEmpty()) R.string.shelf_clear else R.string.shelf_delete)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.weight(1f)) {
                Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    if (query.isEmpty()) Text(stringResource(R.string.shelf_search), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    )
                }
            }
            if (query.isNotBlank()) AssistChip(onClick = { ShelfStore.addText(context, query.trim()); query = "" }, label = { Text(stringResource(R.string.shelf_keep_note)) })
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                ShelfFilter.ALL to R.string.shelf_f_all, ShelfFilter.TEXT to R.string.shelf_f_text,
                ShelfFilter.PICTURES to R.string.shelf_f_pictures, ShelfFilter.PINNED to R.string.shelf_f_pinned,
            ).forEach { (f, label) -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(stringResource(label)) }) }
        }
        Text(
            stringResource(if (dropping) R.string.shelf_drop_release else if (items.isEmpty()) R.string.shelf_empty else R.string.shelf_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (dropping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(shown, key = { it.id }) { item ->
                ShelfRow(
                    item = item,
                    selected = item.id in picked,
                    onToggle = { selected = if (item.id in picked) picked - item.id else picked + item.id },
                    // Holding a selected item drags the whole selection; holding another one drags just it.
                    onDrag = { drag(context, view, if (item.id in picked) Shelf.chosen(items, picked) else listOf(item)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShelfRow(item: ShelfItem, selected: Boolean, onToggle: () -> Unit, onDrag: () -> Unit) {
    val context = LocalContext.current
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onToggle, onLongClick = onDrag),
    ) {
        Row(Modifier.padding(start = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (item.isImage) {
                    val thumb by produceState<ImageBitmap?>(null, item.file) { value = withContext(Dispatchers.IO) { thumbnail(context, item.file) } }
                    thumb?.let { Image(it, stringResource(R.string.shelf_image), Modifier.size(72.dp)) }
                } else {
                    Text(item.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = { ShelfStore.togglePin(context, item.id) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Rounded.PushPin, stringResource(R.string.shelf_pin), Modifier.size(18.dp),
                    tint = if (item.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                )
            }
            val link = if (item.isImage) null else item.text.trim().takeIf { t -> (t.startsWith("http://") || t.startsWith("https://")) && t.none { it.isWhitespace() } }
            if (link != null) IconButton(onClick = { openUrl(context, link) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.OpenInNew, stringResource(R.string.ocr_open), Modifier.size(18.dp))
            }
            if (item.isImage) IconButton(onClick = { pinToScreen(context, item) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.FlipToFront, stringResource(R.string.snip_pin), Modifier.size(18.dp))
            }
            IconButton(onClick = { copy(context, listOf(item)) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.ContentCopy, stringResource(R.string.shelf_copy), Modifier.size(18.dp))
            }
            IconButton(onClick = { ShelfStore.remove(context, setOf(item.id)) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Delete, stringResource(R.string.shelf_delete), Modifier.size(18.dp))
            }
        }
    }
}

private fun receive(context: Context) {
    runCatching { context.startActivity(Intent(context, ShelfDropActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun pinToScreen(context: Context, item: ShelfItem) {
    val bitmap = BitmapFactory.decodeFile(ShelfStore.file(context, item.file).path) ?: return
    ShelfBridge.pin?.invoke(bitmap)
}

/** The selected pictures as one new picture on the shelf. */
private fun merge(context: Context, items: List<ShelfItem>) {
    val app = context.applicationContext
    Thread {
        val pictures = items.filter { it.isImage }.reversed().mapNotNull { BitmapFactory.decodeFile(ShelfStore.file(app, it.file).path) }
        val ok = SnipImages.combine(pictures)?.let { ShelfStore.addBitmap(app, it) } == true
        if (!ok) Handler(Looper.getMainLooper()).post { Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show() }
    }.start()
}

private fun thumbnail(context: Context, name: String): ImageBitmap? = runCatching {
    val path = ShelfStore.file(context, name).path
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val options = BitmapFactory.Options()
    options.inSampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= 240) options.inSampleSize *= 2
    BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}.getOrNull()

private fun pasteInto(context: Context) {
    // The clipboard is read here, while the window has focus; pictures are then copied off the main thread.
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
    val app = context.applicationContext
    Thread {
        var added = false
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                val entry = clip.getItemAt(i)
                val uri = entry.uri
                if (uri != null && uri.scheme == "content" && ShelfStore.addImage(app, uri, null)) added = true
                else entry.text?.toString()?.let { if (ShelfStore.addText(app, it)) added = true }
            }
        }
        if (!added) Handler(Looper.getMainLooper()).post { Toast.makeText(app, R.string.shelf_clipboard_empty, Toast.LENGTH_SHORT).show() }
    }.start()
}

/** Texts and pictures as one clip; null when there is nothing in it. */
private fun clipOf(context: Context, items: List<ShelfItem>): ClipData? {
    val entries = ArrayList<ClipData.Item>()
    val types = LinkedHashSet<String>()
    val text = Shelf.joinedText(items)
    if (text.isNotEmpty()) { entries.add(ClipData.Item(text)); types.add("text/plain") }
    for (i in items.filter { it.isImage }) { entries.add(ClipData.Item(ShelfStore.uri(context, i))); types.add(i.mime) }
    if (entries.isEmpty()) return null
    val clip = ClipData("OneHand", types.toTypedArray(), entries[0])
    for (e in entries.drop(1)) clip.addItem(e)
    return clip
}

private fun copy(context: Context, items: List<ShelfItem>) {
    val clip = clipOf(context, items) ?: return
    val ok = runCatching { context.getSystemService(ClipboardManager::class.java)!!.setPrimaryClip(clip) }.isSuccess
    if (ok) Toast.makeText(context, R.string.shelf_copied, Toast.LENGTH_SHORT).show()
}

private fun share(context: Context, items: List<ShelfItem>) {
    if (items.isEmpty()) return
    val uris = ArrayList<Uri>(items.filter { it.isImage }.map { ShelfStore.uri(context, it) })
    val text = Shelf.joinedText(items)
    val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
    send.type = Shelf.shareMime(items)
    if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text)
    if (uris.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    else if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris[0])
    if (uris.isNotEmpty()) {
        send.clipData = clipOf(context, items.filter { it.isImage })
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(chooser) }
        .onFailure { Toast.makeText(context, R.string.shelf_share_failed, Toast.LENGTH_SHORT).show() }
}

/** A system drag and drop: the other app receives the items where the finger lets go. */
private fun drag(context: Context, view: View, items: List<ShelfItem>) {
    val clip = clipOf(context, items) ?: return
    val label = if (items.size == 1 && !items[0].isImage) items[0].text.take(24) else context.getString(R.string.shelf_drag_n, items.size)
    runCatching {
        view.startDragAndDrop(clip, ChipShadow(view, label), null, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ)
    }
}

/** A small label under the finger; the default shadow would be the whole window. */
private class ChipShadow(view: View, private val label: String) : View.DragShadowBuilder(view) {
    private val density = view.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f * density }
    private val width = (paint.measureText(label) + 28f * density).toInt()
    private val height = (40f * density).toInt()

    override fun onProvideShadowMetrics(size: Point, touch: Point) {
        size.set(width, height)
        touch.set(width / 2, height)
    }

    override fun onDrawShadow(canvas: Canvas) {
        paint.color = 0xFF303034.toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawText(label, 14f * density, height / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}
