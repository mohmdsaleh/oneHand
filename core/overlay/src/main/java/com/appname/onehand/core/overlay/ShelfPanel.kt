package com.appname.onehand.core.overlay

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import com.appname.onehand.core.model.ShelfFilter
import com.appname.onehand.core.model.ShelfFolder
import com.appname.onehand.core.model.ShelfFolders
import com.appname.onehand.core.model.ShelfKind
import com.appname.onehand.core.model.ShelfSort
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInbox
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ViewSidebar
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

/** How the shelf sits on the screen. */
internal enum class ShelfMode { FLOATING, LEFT, RIGHT }

/** What the shelf needs from the overlay that opened it. */
internal object ShelfBridge {
    var pin: ((android.graphics.Bitmap) -> Unit)? = null
    var screenshot: (() -> Unit)? = null
    var edit: ((android.graphics.Bitmap) -> Unit)? = null
    var openText: ((ShelfItem) -> Unit)? = null
    var mode: ((ShelfMode) -> Unit)? = null
    var close: (() -> Unit)? = null
    var collect: (() -> Unit)? = null
    /** Puts several items together into one new document of the text editor. */
    var merge: ((List<ShelfItem>) -> Unit)? = null
    var hide: ((Boolean) -> Unit)? = null
    /** The floating window makes room for the keyboard while its search field is being typed in. */
    var typing: ((Boolean) -> Unit)? = null
    /** The keyboard shortcuts of the floating shelf. */
    var key: ((android.view.KeyEvent) -> Boolean)? = null
    /** Runs something that needs the shelf window to have focus (reading the clipboard). */
    var withFocus: ((() -> Unit) -> Unit)? = null
}

private class ShelfState {
    var selected by mutableStateOf(emptySet<String>())
    var filter by mutableStateOf(ShelfFilter.ALL)
    var query by mutableStateOf("")
    var sort by mutableStateOf(ShelfSort.NEWEST)
    /** The folder being looked at; null shows everything. */
    var folder by mutableStateOf<String?>(null)
    /** The folder being created or renamed. */
    var editing by mutableStateOf<ShelfFolder?>(null)
    var options by mutableStateOf(false)
    /** Items waiting for a folder to be picked for them. */
    var moving by mutableStateOf(emptySet<String>())
    var grid by mutableStateOf(false)
    /** The item being looked at large. */
    var preview by mutableStateOf<String?>(null)
    /** Where the keyboard or mouse is. */
    var cursor by mutableStateOf<String?>(null)
    var typing = false
    /** A key used on the way down is also used on the way up. */
    var held = 0
}

/** The floating shelf: collect texts, pictures and files, then drag, copy, export or share them together. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfPanel(onScreenshot: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val items = shelfItems()
    val folders by ShelfStore.folders.collectAsState()
    val collecting by CollectMode.active.collectAsState()
    val ui = remember { ShelfState().also { it.grid = context.getSharedPreferences("shelf", Context.MODE_PRIVATE).getBoolean("grid", false) } }
    val dropping by ShelfDrop.hovering.collectAsState()
    val picked = ui.selected.filterTo(HashSet()) { id -> items.any { it.id == id } }
    var menu by remember { mutableStateOf("") }
    val folder = ui.folder?.takeIf { id -> folders.any { it.id == id } }
    val shown = Shelf.view(items, ui.filter, folder, ui.query, ui.sort)
    // With nothing selected the buttons act on what is on screen.
    val scope = if (picked.isEmpty()) shown else items
    val preview = items.firstOrNull { it.id == ui.preview }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val typing: (Boolean) -> Unit = { ui.typing = it; ShelfBridge.typing?.invoke(it) }
    val keys by rememberUpdatedState(newValue = keys@{ e: android.view.KeyEvent ->
        val ctrl = e.isCtrlPressed
        val current = items.firstOrNull { it.id == ui.cursor }
        val acting = if (picked.isNotEmpty()) Shelf.chosen(items, picked) else listOfNotNull(preview ?: current)
        fun step(by: Int) {
            if (shown.isEmpty()) return
            val at = shown.indexOfFirst { it.id == (ui.preview ?: ui.cursor) }
            val next = shown[if (at < 0) 0 else (at + by).coerceIn(0, shown.lastIndex)].id
            ui.cursor = next
            if (ui.preview != null) ui.preview = next
        }
        val columns = if (ui.grid) gridState.layoutInfo.visibleItemsInfo.let { info -> info.count { it.offset.y == info.firstOrNull()?.offset?.y } }.coerceAtLeast(1) else 1
        // While words are typed, the field keeps its own keys.
        val known: (() -> Unit)? = if (ui.typing || ui.editing != null) null else when (e.keyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_UP -> ({ step(-columns) })
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> ({ step(columns) })
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> ({ step(-1) })
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> ({ step(1) })
            android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> current?.let { c -> { open(context, c) } }
            android.view.KeyEvent.KEYCODE_SPACE -> if (preview != null) ({ ui.preview = null }) else current?.let { c -> { ui.preview = c.id } }
            android.view.KeyEvent.KEYCODE_F2 -> current?.let { c -> { ui.preview = c.id } }
            android.view.KeyEvent.KEYCODE_FORWARD_DEL, android.view.KeyEvent.KEYCODE_DEL -> if (acting.isEmpty()) null else ({
                ShelfStore.remove(context, acting.mapTo(HashSet()) { it.id })
                ui.selected = emptySet()
                ui.preview = null
            })
            android.view.KeyEvent.KEYCODE_A -> if (ctrl) ({ ui.selected = shown.mapTo(HashSet()) { it.id } }) else null
            android.view.KeyEvent.KEYCODE_C -> if (ctrl && acting.isNotEmpty()) ({ copy(context, acting) }) else null
            android.view.KeyEvent.KEYCODE_V -> if (ctrl) ({ pasteInto(context, folder.orEmpty()) }) else null
            android.view.KeyEvent.KEYCODE_Z -> if (ctrl) ({ ShelfStore.undo(context) }) else null
            android.view.KeyEvent.KEYCODE_ESCAPE -> when {
                preview != null -> ({ ui.preview = null })
                picked.isNotEmpty() -> ({ ui.selected = emptySet() })
                else -> null
            }
            else -> null
        }
        if (e.action != android.view.KeyEvent.ACTION_DOWN) {
            // Otherwise the window would still close on the Escape that only closed the preview.
            (ui.held == e.keyCode).also { if (it) ui.held = 0 }
        } else {
            if (known != null) { known(); ui.held = e.keyCode }
            known != null
        }
    })
    DisposableEffect(Unit) {
        ShelfBridge.key = { e -> keys(e) }
        onDispose { ShelfBridge.key = null }
    }
    LaunchedEffect(ui.cursor) {
        val at = shown.indexOfFirst { it.id == ui.cursor }
        if (at >= 0) {
            if (ui.grid) { if (gridState.layoutInfo.visibleItemsInfo.none { it.key == ui.cursor }) gridState.animateScrollToItem(at) }
            else if (listState.layoutInfo.visibleItemsInfo.none { it.key == ui.cursor }) listState.animateScrollToItem(at)
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            IconAct(Icons.Rounded.ContentPaste, R.string.shelf_paste, size = 34) { pasteInto(context, folder.orEmpty()) }
            IconAct(Icons.Rounded.NoteAdd, R.string.shelf_new_note, size = 34) { ShelfNoteActivity.open(context) }
            IconAct(Icons.Rounded.Screenshot, R.string.shelf_shot, size = 34) { ShelfBridge.screenshot?.invoke() ?: onScreenshot() }
            IconAct(Icons.Rounded.Download, R.string.shelf_receive, size = 34) { receive(context) }
            IconAct(Icons.Rounded.AllInbox, R.string.collect_mode, selected = collecting, size = 34) { ShelfBridge.collect?.invoke() }
            SelectionActions(scope, picked, size = 34, onDone = { ui.selected = emptySet() }, onShared = onClose) { ui.moving = it }
            DeleteAll(items, 34) { ui.selected = emptySet() }
            IconAct(if (ui.grid) Icons.Rounded.ViewList else Icons.Rounded.GridView, if (ui.grid) R.string.shelf_as_list else R.string.shelf_as_grid, size = 34) {
                ui.grid = !ui.grid
                context.getSharedPreferences("shelf", Context.MODE_PRIVATE).edit().putBoolean("grid", ui.grid).apply()
            }
            IconAct(Icons.Rounded.ViewSidebar, R.string.shelf_dock, size = 34) { ShelfBridge.mode?.invoke(ShelfMode.RIGHT) }
            IconAct(Icons.Rounded.Timer, R.string.shelf_auto_delete, selected = ui.options, size = 34) { ui.options = !ui.options }
        }
        if (ui.options) AutoDeleteRow()
        if (preview != null) {
            Preview(preview, typing, onBack = { ui.preview = null }, onStep = { by ->
                val at = shown.indexOfFirst { it.id == preview.id }
                shown.getOrNull(at + by)?.let { ui.preview = it.id; ui.cursor = it.id }
            }, onMove = { ui.moving = it })
            if (ui.moving.isNotEmpty()) MoveRow(ui.moving, folders) { ui.moving = emptySet() }
            UndoBar()
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SmallField(ui.query, R.string.shelf_search, Modifier.weight(1f), typing) { ui.query = it }
            IconAct(Icons.Rounded.Sort, R.string.shelf_sort, selected = ui.sort != ShelfSort.NEWEST, size = 30) {
                ui.sort = ShelfSort.entries[(ui.sort.ordinal + 1) % ShelfSort.entries.size]
                val name = when (ui.sort) {
                    ShelfSort.NEWEST -> R.string.sort_newest
                    ShelfSort.OLDEST -> R.string.sort_oldest
                    ShelfSort.NAME -> R.string.sort_name
                    ShelfSort.TYPE -> R.string.sort_type
                    ShelfSort.SOURCE -> R.string.sort_source
                }
                Toast.makeText(context, name, Toast.LENGTH_SHORT).show()
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Triple(ShelfFilter.ALL, Icons.Rounded.Layers, R.string.shelf_f_all),
                Triple(ShelfFilter.TEXT, Icons.Rounded.TextFields, R.string.shelf_f_text),
                Triple(ShelfFilter.PICTURES, Icons.Rounded.Image, R.string.shelf_f_pictures),
                Triple(ShelfFilter.FILES, Icons.Rounded.InsertDriveFile, R.string.shelf_f_files),
                Triple(ShelfFilter.PINNED, Icons.Rounded.PushPin, R.string.shelf_f_pinned),
            ).forEach { (f, icon, label) -> IconAct(icon, label, selected = ui.filter == f, size = 30) { ui.filter = f } }
            // Tapping the open folder again shows everything.
            folders.forEach { f ->
                // Holding a folder renames, recolours or removes it.
                Chip(f.name, f.color, folder == f.id, onHold = { ui.editing = f }) { ui.folder = if (folder == f.id) null else f.id }
            }
            Chip("+", null, false) {
                ui.editing = if (ui.editing != null) null else ShelfFolder(java.util.UUID.randomUUID().toString(), "", ShelfFolders.COLORS[folders.size % ShelfFolders.COLORS.size])
            }
        }
        ui.editing?.let { FolderEditor(it, exists = folders.any { f -> f.id == it.id }, ui) }
        if (ui.moving.isNotEmpty()) MoveRow(ui.moving, folders) { ui.moving = emptySet(); ui.selected = emptySet() }
        UndoBar()
        if (dropping || items.isEmpty()) Text(
            stringResource(if (dropping) R.string.shelf_drop_release else R.string.shelf_empty),
            style = MaterialTheme.typography.bodySmall,
            color = if (dropping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (items.isNotEmpty()) {
            val size = remember(items) { items.sumOf { if (it.isText) it.text.length.toLong() else ShelfStore.file(context, it.file).length() } }
            Text(
                if (picked.isEmpty()) stringResource(R.string.shelf_count, shown.size, android.text.format.Formatter.formatShortFileSize(context, size))
                else stringResource(R.string.shelf_selected, picked.size),
                style = MaterialTheme.typography.labelSmall,
                color = if (picked.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
        // The mouse and the finger pick the same way everywhere.
        @Composable
        fun entry(item: ShelfItem): Modifier {
            val toggle = { ui.cursor = item.id; ui.selected = if (item.id in picked) picked - item.id else picked + item.id }
            return Modifier.mouse(
                onMenu = { ui.cursor = item.id; menu = if (menu == item.id) "" else item.id },
                onCtrl = toggle,
                onShift = { ui.selected = picked + Shelf.range(shown, ui.cursor, item.id) },
            )
        }
        // Holding a selected item drags the whole selection; holding another one drags just it.
        fun dragged(item: ShelfItem) = if (item.id in picked) Shelf.chosen(items, picked) else listOf(item)
        if (ui.grid) {
            LazyVerticalGrid(
                GridCells.Adaptive(96.dp), Modifier.weight(1f).fillMaxWidth(), state = gridState,
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                gridItems(shown, key = { it.id }) { item ->
                    GridTile(
                        item, selected = item.id in picked, cursor = ui.cursor == item.id, color = folders.firstOrNull { it.id == item.group }?.color,
                        modifier = entry(item),
                        onToggle = { ui.selected = if (item.id in picked) picked - item.id else picked + item.id },
                        onOpen = { ui.cursor = item.id; open(context, item) },
                        onDrag = { drag(context, view, dragged(item)) },
                        onMore = { ui.cursor = item.id; menu = if (menu == item.id) "" else item.id },
                    )
                }
            }
            items.firstOrNull { it.id == menu }?.let { item ->
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    IconAct(Icons.Rounded.Visibility, R.string.shelf_preview, size = 32) { ui.preview = item.id; menu = "" }
                    ItemActions(item, 32, { ui.moving = it }) { menu = "" }
                }
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(shown, key = { it.id }) { item ->
                val selected = item.id in picked
                Box(entry(item).then(if (ui.cursor == item.id) Modifier.border(1.5f.dp, MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) else Modifier)) {
                    ItemTile(
                        item = item, selected = selected, color = folders.firstOrNull { it.id == item.group }?.color,
                        onToggle = { ui.selected = if (selected) picked - item.id else picked + item.id },
                        onOpen = { ui.cursor = item.id; open(context, item) },
                        onDrag = { drag(context, view, dragged(item)) },
                        more = {
                            IconAct(Icons.Rounded.Visibility, R.string.shelf_preview, size = 28) { ui.cursor = item.id; ui.preview = item.id }
                            IconAct(Icons.Rounded.MoreVert, R.string.shelf_more, size = 28) { menu = if (menu == item.id) "" else item.id }
                        },
                        below = { if (menu == item.id) Row(Modifier.horizontalScroll(rememberScrollState())) { ItemActions(item, 32, { ui.moving = it }) { menu = "" } } },
                    )
                }
            }
        }
    }
}

/** A right click opens the menu; Ctrl and Shift with a click choose, as on a computer. */
@Composable
private fun Modifier.mouse(onMenu: () -> Unit, onCtrl: () -> Unit, onShift: () -> Unit): Modifier {
    val menu by rememberUpdatedState(onMenu)
    val ctrl by rememberUpdatedState(onCtrl)
    val shift by rememberUpdatedState(onShift)
    return pointerInput(Unit) {
        awaitPointerEventScope {
            var taken = false
            while (true) {
                // Seen before the tile's own click, which would open the item.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!taken && event.type == PointerEventType.Press) {
                    val act = when {
                        event.buttons.isSecondaryPressed -> menu
                        event.keyboardModifiers.isCtrlPressed -> ctrl
                        event.keyboardModifiers.isShiftPressed -> shift
                        else -> null
                    }
                    if (act != null) { taken = true; act() }
                }
                if (taken) {
                    event.changes.forEach { it.consume() }
                    if (event.changes.none { it.pressed }) taken = false
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridTile(
    item: ShelfItem, selected: Boolean, cursor: Boolean, color: Long?, modifier: Modifier,
    onToggle: () -> Unit, onOpen: () -> Unit, onDrag: () -> Unit, onMore: () -> Unit,
) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Surface(
        color = if (selected) c.secondaryContainer else c.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth().height(112.dp)
            .then(if (cursor) Modifier.border(1.5f.dp, c.primary, androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) else Modifier)
            .combinedClickable(onClick = onOpen, onLongClick = onDrag),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(bottom = 18.dp), contentAlignment = Alignment.Center) {
                when {
                    item.isImage -> {
                        val thumb by produceState<ImageBitmap?>(null, item.file) { value = withContext(Dispatchers.IO) { thumbnail(context, item.file) } }
                        thumb?.let { Image(it, stringResource(R.string.shelf_image), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    item.isText -> Text(item.text, Modifier.fillMaxSize().padding(start = 6.dp, end = 6.dp, top = 30.dp), style = MaterialTheme.typography.labelSmall, color = c.onSurface, overflow = TextOverflow.Ellipsis)
                    else -> Icon(kindIcon(item), null, Modifier.size(38.dp), tint = c.primary)
                }
            }
            Text(
                item.title, Modifier.align(Alignment.BottomStart).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(c.surface.copy(alpha = 0.8f), CircleShape)) {
                    IconAct(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, R.string.shelf_select, size = 26, onClick = onToggle)
                }
                Spacer(Modifier.weight(1f))
                if (item.pinned) Icon(Icons.Rounded.PushPin, null, Modifier.size(14.dp), tint = c.primary)
                if (color != null) Box(Modifier.padding(start = 3.dp).size(9.dp).background(Color(color), CircleShape))
                Box(Modifier.padding(start = 3.dp).background(c.surface.copy(alpha = 0.8f), CircleShape)) {
                    IconAct(Icons.Rounded.MoreVert, R.string.shelf_more, size = 26, onClick = onMore)
                }
            }
        }
    }
}

private fun kindIcon(item: ShelfItem) = when (item.kind) {
    ShelfKind.PDF -> Icons.Rounded.PictureAsPdf
    ShelfKind.AUDIO -> Icons.Rounded.AudioFile
    ShelfKind.VIDEO -> Icons.Rounded.Movie
    else -> Icons.Rounded.InsertDriveFile
}

/** One item large, with its name, where it came from, and everything that can be done with it. */
@Composable
private fun Preview(item: ShelfItem, typing: (Boolean) -> Unit, onBack: () -> Unit, onStep: (Int) -> Unit, onMove: (Set<String>) -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    var name by remember(item.id) { mutableStateOf(item.title) }
    DisposableEffect(item.id) { onDispose { typing(false) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconAct(Icons.Rounded.Close, R.string.shelf_back, size = 30, onClick = onBack)
            SmallField(name, R.string.shelf_name, Modifier.weight(1f), typing) { name = it.take(100) }
            if (name != item.title) IconAct(Icons.Rounded.CheckCircle, R.string.shelf_rename, size = 30) { ShelfStore.rename(context, item.id, name); typing(false) }
            IconAct(Icons.Rounded.ChevronLeft, R.string.shelf_previous, size = 30) { onStep(-1) }
            IconAct(Icons.Rounded.ChevronRight, R.string.shelf_next, size = 30) { onStep(1) }
        }
        val details = remember(item) {
            val parts = mutableListOf(android.text.format.DateUtils.formatDateTime(context, item.created, android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME))
            if (item.isText) parts.add(context.getString(R.string.shelf_chars, item.text.length)) else {
                val file = ShelfStore.file(context, item.file)
                parts.add(android.text.format.Formatter.formatShortFileSize(context, file.length()))
                if (item.isImage) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, bounds)
                    parts.add("${bounds.outWidth}×${bounds.outHeight}")
                }
            }
            if (item.source.isNotEmpty()) parts.add(item.source)
            parts.joinToString("  ·  ")
        }
        Text(details, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                item.isImage -> {
                    val picture by produceState<ImageBitmap?>(null, item.file) { value = withContext(Dispatchers.IO) { thumbnail(context, item.file, 1400) } }
                    picture?.let { Image(it, stringResource(R.string.shelf_image), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                }
                // Part of a text can be marked and copied.
                item.isText -> SelectionContainer(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Text(item.text, style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
                }
                else -> Icon(kindIcon(item), null, Modifier.size(72.dp), tint = c.primary)
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) { ItemActions(item, 36, onMove) {} }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, color: Long?, on: Boolean, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = if (on) c.primaryContainer else c.surfaceContainerHighest,
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onHold),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (color != null) Box(Modifier.size(9.dp).background(Color(color), CircleShape))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) c.onPrimaryContainer else c.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun FolderEditor(folder: ShelfFolder, exists: Boolean, ui: ShelfState) {
    val context = LocalContext.current
    var name by remember(folder.id) { mutableStateOf(folder.name) }
    var color by remember(folder.id) { mutableStateOf(folder.color) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SmallField(name, R.string.shelf_folder_name, Modifier.weight(1f), { ShelfBridge.typing?.invoke(it) }) { name = it.take(24) }
        IconAct(Icons.Rounded.CheckCircle, R.string.snip_done, enabled = name.isNotBlank(), size = 30) {
            ShelfStore.saveFolder(context, folder.copy(name = name.trim(), color = color))
            ui.editing = null
            ShelfBridge.typing?.invoke(false)
        }
        if (exists) IconAct(Icons.Rounded.Delete, R.string.shelf_folder_delete, size = 30) {
            ShelfStore.deleteFolder(context, folder.id)
            ui.editing = null
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ShelfFolders.COLORS.forEach { value ->
            Box(
                Modifier.size(24.dp).background(Color(value), CircleShape)
                    .border(if (value == color) 3.dp else 0.dp, if (value == color) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { color = value },
            )
        }
    }
}

@Composable
private fun MoveRow(ids: Set<String>, folders: List<ShelfFolder>, onDone: () -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.shelf_move_to), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Chip(stringResource(R.string.shelf_no_folder), null, false) { ShelfStore.move(context, ids, ""); onDone() }
        folders.forEach { f -> Chip(f.name, f.color, false) { ShelfStore.move(context, ids, f.id); onDone() } }
        Chip("✕", null, false, onClick = onDone)
    }
}

@Composable
private fun AutoDeleteRow() {
    val context = LocalContext.current
    var days by remember { mutableStateOf(ShelfStore.autoDays(context)) }
    Text(stringResource(R.string.shelf_auto_delete_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0, 1, 7, 30).forEach { d ->
            val label = if (d == 0) stringResource(R.string.shelf_keep) else stringResource(R.string.shelf_days, d)
            Chip(label, null, days == d) { days = d; ShelfStore.setAutoDays(context, d) }
        }
    }
}

/** Shown for a while after deleting. */
@Composable
private fun UndoBar() {
    val context = LocalContext.current
    val deleted by ShelfStore.deleted.collectAsState()
    if (deleted.isEmpty()) return
    LaunchedEffect(deleted) {
        kotlinx.coroutines.delay(15_000)
        ShelfStore.purge(context)
    }
    Chip(stringResource(R.string.shelf_undo_delete, deleted.size), null, true) { ShelfStore.undo(context) }
}

/** The shelf as a narrow strip on an edge of the screen. */
@Composable
internal fun ShelfStrip(side: ShelfMode, onCollapse: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val items = shelfItems()
    val ui = remember { ShelfState() }
    val dropping by ShelfDrop.hovering.collectAsState()
    val picked = ui.selected.filterTo(HashSet()) { id -> items.any { it.id == id } }
    val left = side == ShelfMode.LEFT
    Column(Modifier.fillMaxSize().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row {
            IconAct(if (left) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, R.string.shelf_collapse, size = 30, onClick = onCollapse)
            IconAct(Icons.Rounded.SwapHoriz, R.string.shelf_swap, size = 30) { ShelfBridge.mode?.invoke(if (left) ShelfMode.RIGHT else ShelfMode.LEFT) }
            IconAct(Icons.Rounded.PictureInPicture, R.string.shelf_float, size = 30) { ShelfBridge.mode?.invoke(ShelfMode.FLOATING) }
            IconAct(Icons.Rounded.Close, R.string.snip_close, size = 30) { ShelfBridge.close?.invoke() }
        }
        Row {
            IconAct(Icons.Rounded.ContentPaste, R.string.shelf_paste, size = 30) { ShelfBridge.withFocus?.invoke { pasteInto(context) } }
            IconAct(Icons.Rounded.NoteAdd, R.string.shelf_new_note, size = 30) { ShelfNoteActivity.open(context) }
            IconAct(Icons.Rounded.Screenshot, R.string.shelf_shot, size = 30) { ShelfBridge.screenshot?.invoke() }
            IconAct(Icons.Rounded.Download, R.string.shelf_receive, size = 30) { receive(context) }
        }
        val collecting by CollectMode.active.collectAsState()
        IconAct(Icons.Rounded.AllInbox, R.string.collect_mode, selected = collecting, size = 30) { ShelfBridge.collect?.invoke() }
        UndoBar()
        if (items.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
            SelectionActions(items, picked, size = 30, onDone = { ui.selected = emptySet() }, onShared = {}) { ui.moving = it }
            DeleteAll(items, 30) { ui.selected = emptySet() }
            val one = items.firstOrNull { picked.size == 1 && it.id in picked }
            if (one != null) ItemActions(one, 30, { ui.moving = it }) { ui.selected = emptySet() }
        }
        val folders by ShelfStore.folders.collectAsState()
        if (ui.moving.isNotEmpty()) MoveRow(ui.moving, folders) { ui.moving = emptySet(); ui.selected = emptySet() }
        if (dropping || items.isEmpty()) Text(
            stringResource(if (dropping) R.string.shelf_drop_release else R.string.shelf_drop_here),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            items(items.sortedByDescending { it.pinned }, key = { it.id }) { item ->
                val selected = item.id in picked
                ItemTile(
                    item = item, selected = selected, color = folders.firstOrNull { it.id == item.group }?.color,
                    onToggle = { ui.selected = if (selected) picked - item.id else picked + item.id },
                    onOpen = { open(context, item) },
                    onDrag = { drag(context, view, if (selected) Shelf.chosen(items, picked) else listOf(item)) },
                )
            }
        }
    }
}

@Composable
private fun shelfItems(): List<ShelfItem> {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { ShelfStore.load(context) } }
    val items by ShelfStore.items.collectAsState()
    return items
}

/** Share, copy, join, export, file away and delete: for the selection, or for everything shown. */
@Composable
private fun SelectionActions(items: List<ShelfItem>, picked: Set<String>, size: Int, onDone: () -> Unit, onShared: () -> Unit, onMove: (Set<String>) -> Unit) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    val chosen = Shelf.chosen(items, picked)
    IconAct(Icons.Rounded.Share, if (picked.isEmpty()) R.string.shelf_share_all else R.string.snip_share, size = size) { share(context, chosen); onShared() }
    if (chosen.any { it.isText }) {
        IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy_text, size = size) { copy(context, chosen.filter { it.isText }) }
    }
    if (picked.isNotEmpty() && chosen.count { it.isImage } >= 2) {
        IconAct(Icons.Rounded.Layers, R.string.snip_combine, size = size) { merge(context, chosen); onDone() }
    }
    IconAct(Icons.Rounded.FolderZip, R.string.shelf_zip, size = size) { export(context, chosen, zip = true); onShared() }
    IconAct(Icons.Rounded.PictureAsPdf, R.string.shelf_pdf, size = size) { export(context, chosen, zip = false); onShared() }
    IconAct(Icons.Rounded.MergeType, R.string.shelf_to_doc, size = size) { ShelfBridge.merge?.invoke(chosen.reversed()); onDone() }
    if (picked.isNotEmpty()) IconAct(Icons.Rounded.DriveFileMove, R.string.shelf_move_to, size = size) { onMove(picked) }
    IconAct(Icons.Rounded.Delete, if (picked.isEmpty()) R.string.shelf_clear else R.string.shelf_delete, size = size) {
        ShelfStore.remove(context, if (picked.isEmpty()) items.filterNot { it.pinned }.mapTo(HashSet()) { it.id } else picked)
        onDone()
    }
}

/** What can be done with one item. */
@Composable
private fun ItemActions(item: ShelfItem, size: Int, onMove: (Set<String>) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    IconAct(Icons.Rounded.PushPin, R.string.shelf_pin, selected = item.pinned, size = size) { ShelfStore.togglePin(context, item.id) }
    IconAct(Icons.Rounded.ContentCopy, R.string.shelf_copy, size = size) { copy(context, listOf(item)); onDone() }
    IconAct(Icons.Rounded.DriveFileMove, R.string.shelf_move_to, size = size) { onMove(setOf(item.id)); onDone() }
    when {
        item.isImage -> {
            IconAct(Icons.Rounded.Edit, R.string.snip_draw, size = size) { bitmapOf(context, item)?.let { ShelfBridge.edit?.invoke(it) }; onDone() }
            IconAct(Icons.Rounded.FlipToFront, R.string.snip_pin, size = size) { bitmapOf(context, item)?.let { ShelfBridge.pin?.invoke(it) }; onDone() }
        }
        item.isText -> {
            IconAct(Icons.Rounded.Edit, R.string.shelf_edit, size = size) { ShelfNoteActivity.open(context, item.id); onDone() }
            val link = item.text.trim().takeIf { t -> (t.startsWith("http://") || t.startsWith("https://")) && t.none { it.isWhitespace() } }
            if (link != null) IconAct(Icons.Rounded.OpenInNew, R.string.ocr_open, size = size) { openUrl(context, link); onDone() }
        }
        else -> IconAct(Icons.Rounded.OpenInNew, R.string.ocr_open, size = size) { openFile(context, item); onDone() }
    }
    IconAct(Icons.Rounded.Delete, R.string.shelf_delete, size = size) { ShelfStore.remove(context, setOf(item.id)); onDone() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemTile(
    item: ShelfItem,
    selected: Boolean,
    color: Long?,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDrag: () -> Unit,
    more: @Composable () -> Unit = {},
    below: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    Surface(
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onDrag),
    ) {
        Column {
            Row(Modifier.padding(start = 2.dp).heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) {
                // The circle picks the item; the rest of the row opens it.
                IconAct(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, R.string.shelf_select, size = 28, onClick = onToggle)
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    when {
                        item.isImage -> {
                            val thumb by produceState<ImageBitmap?>(null, item.file) { value = withContext(Dispatchers.IO) { thumbnail(context, item.file) } }
                            thumb?.let { Image(it, stringResource(R.string.shelf_image), Modifier.size(52.dp)) }
                        }
                        item.isText -> Text(item.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val icon = when (item.kind) {
                                ShelfKind.PDF -> Icons.Rounded.PictureAsPdf
                                ShelfKind.AUDIO -> Icons.Rounded.AudioFile
                                ShelfKind.VIDEO -> Icons.Rounded.Movie
                                else -> Icons.Rounded.InsertDriveFile
                            }
                            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            val size = remember(item.file) { android.text.format.Formatter.formatShortFileSize(context, ShelfStore.file(context, item.file).length()) }
                            Text("${item.title}  ·  $size", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (item.source.isNotEmpty() || color != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (color != null) Box(Modifier.size(7.dp).background(Color(color), CircleShape))
                        Text(item.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                more()
            }
            below()
        }
    }
}

/** A picture opens as a floating window on the screen, a text in the text window. */
private fun open(context: Context, item: ShelfItem) {
    when {
        item.isImage -> bitmapOf(context, item)?.let { ShelfBridge.pin?.invoke(it) }
        item.isText -> ShelfBridge.openText?.invoke(item)
        else -> openFile(context, item)
    }
}

private fun openFile(context: Context, item: ShelfItem) {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(ShelfStore.uri(context, item), item.mime)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(view, sameScreen(context)) }
        .onFailure { Toast.makeText(context, R.string.shelf_no_viewer, Toast.LENGTH_SHORT).show() }
}

/** Everything chosen as one ZIP or PDF, then the share sheet. */
private fun export(context: Context, items: List<ShelfItem>, zip: Boolean) {
    if (items.isEmpty()) return
    val app = context.applicationContext
    Thread {
        val name = "OneHand-" + java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US).format(java.util.Date())
        val file = if (zip) Exporter.zip(app, items, name) else Exporter.pdf(app, items.reversed(), name)
        Handler(Looper.getMainLooper()).post {
            if (file == null) Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show()
            else Exporter.share(app, file, if (zip) "application/zip" else "application/pdf")
        }
    }.start()
}

/** Everything, pinned items too. The first tap asks, the second within three seconds does it. */
@Composable
private fun DeleteAll(items: List<ShelfItem>, size: Int, onDone: () -> Unit) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            kotlinx.coroutines.delay(3000)
            armed = false
        }
    }
    IconAct(Icons.Rounded.DeleteForever, R.string.shelf_delete_all, selected = armed, size = size) {
        if (armed) {
            ShelfStore.clearAll(context)
            armed = false
            onDone()
        } else {
            armed = true
            Toast.makeText(context, R.string.shelf_delete_all_confirm, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun bitmapOf(context: Context, item: ShelfItem) = BitmapFactory.decodeFile(ShelfStore.file(context, item.file).path)

private fun receive(context: Context) {
    runCatching { context.startActivity(Intent(context, ShelfDropActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), sameScreen(context)) }
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), sameScreen(context)) }
}

/** The selected pictures as one new picture on the shelf. */
private fun merge(context: Context, items: List<ShelfItem>) {
    val app = context.applicationContext
    Thread {
        val pictures = items.filter { it.isImage }.reversed().mapNotNull { bitmapOf(app, it) }
        val ok = SnipImages.combine(pictures)?.let { ShelfStore.addBitmap(app, it) } == true
        if (!ok) Handler(Looper.getMainLooper()).post { Toast.makeText(app, R.string.snip_failed, Toast.LENGTH_SHORT).show() }
    }.start()
}

private fun thumbnail(context: Context, name: String, side: Int = 240): ImageBitmap? = runCatching {
    val path = ShelfStore.file(context, name).path
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val options = BitmapFactory.Options()
    options.inSampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (options.inSampleSize * 2) >= side) options.inSampleSize *= 2
    BitmapFactory.decodeFile(path, options)?.asImageBitmap()
}.getOrNull()

private fun pasteInto(context: Context, folder: String = "") {
    // The clipboard is read here, while the window has focus; pictures are then copied off the main thread.
    val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
    val app = context.applicationContext
    Thread {
        var added = false
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                val entry = clip.getItemAt(i)
                val uri = entry.uri
                if (uri != null && uri.scheme == "content" && ShelfStore.addUri(app, uri, null, group = folder)) added = true
                else entry.text?.toString()?.let { if (ShelfStore.addText(app, it, group = folder)) added = true }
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
    for (i in items.filterNot { it.isText }) { entries.add(ClipData.Item(ShelfStore.uri(context, i))); types.add(i.mime) }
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
    val uris = ArrayList<Uri>(items.filterNot { it.isText }.map { ShelfStore.uri(context, it) })
    val text = Shelf.joinedText(items)
    val send = Intent(if (uris.size > 1) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND)
    send.type = Shelf.shareMime(items)
    if (text.isNotEmpty()) send.putExtra(Intent.EXTRA_TEXT, text)
    if (uris.size > 1) send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    else if (uris.size == 1) send.putExtra(Intent.EXTRA_STREAM, uris[0])
    if (uris.isNotEmpty()) {
        send.clipData = clipOf(context, items.filterNot { it.isText })
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(chooser, sameScreen(context)) }
        .onFailure { Toast.makeText(context, R.string.shelf_share_failed, Toast.LENGTH_SHORT).show() }
}

/** A system drag and drop: the other app receives the items where the finger lets go. */
private fun drag(context: Context, view: View, items: List<ShelfItem>) {
    val clip = clipOf(context, items) ?: return
    val label = if (items.size == 1) items[0].title.take(24).ifBlank { context.getString(R.string.shelf_drag_n, 1) } else context.getString(R.string.shelf_drag_n, items.size)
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
