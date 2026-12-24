package com.appname.onehand.core.overlay

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.Guide
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.items
import android.widget.Toast

internal enum class GuideFormat { PDF, IMAGE, GIF }

/**
 * The steps of the guide: words for each, their order, and the PDF. Tapping a picture opens it for drawing.
 */
@Composable
internal fun GuidePanel(
    context: Context,
    onTyping: (Boolean) -> Unit,
    onDraw: (String) -> Unit,
    onExport: (format: GuideFormat, save: Boolean) -> Unit,
    onRecord: () -> Unit,
    onClose: () -> Unit,
) {
    var guide by remember { mutableStateOf(GuideStore.load(context)) }
    var clearing by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf(GuideFormat.PDF) }
    /** The pages being looked at; null when not previewing, empty while they are made. */
    var preview by remember { mutableStateOf<List<ImageBitmap>?>(null) }
    var making by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val host = LocalView.current
    var typing by remember { mutableStateOf(false) }
    fun keep(next: Guide) {
        guide = next
        GuideStore.save(context, next)
    }

    @Composable
    fun Field(value: String, hint: Int, modifier: Modifier, onChange: (String) -> Unit) {
        var words by remember { mutableStateOf(value) }
        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier) {
            Box(Modifier.padding(10.dp)) {
                if (words.isEmpty()) Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    words, { words = it; onChange(it) },
                    Modifier.fillMaxWidth().onFocusEvent {
                        if (it.isFocused) context.getSystemService(InputMethodManager::class.java)?.showSoftInput(host, 0)
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
        }
    }

    val shown = preview
    if (shown != null || making) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = 32.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (making) stringResource(R.string.markup_working) else stringResource(R.string.guide_preview_count, shown?.size ?: 0),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    )
                    IconAct(Icons.Rounded.Close, R.string.snip_close) { preview = null; making = false }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (format == GuideFormat.IMAGE) 0.dp else 12.dp)) {
                    items(shown.orEmpty()) { page -> Image(page, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onExport(format, false) }, enabled = !making) { Text(stringResource(R.string.snip_share) + " ↗") }
                    Button(onClick = { onExport(format, true) }, enabled = !making) { Text(stringResource(R.string.snip_save) + " ⤓") }
                }
            }
        }
        return
    }

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp).padding(top = if (typing) 4.dp else 32.dp, bottom = if (typing) 4.dp else 24.dp)
                .onFocusEvent {
                    if (it.hasFocus != typing) {
                        typing = it.hasFocus
                        onTyping(it.hasFocus)
                    }
                },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.guide_title_steps, guide.steps.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(
                    onClick = {
                        making = true
                        val wanted = format
                        val now = guide
                        scope.launch {
                            val pages = withContext(Dispatchers.Default) { Exporter.guidePreview(context, now, wanted).map { it.asImageBitmap() } }
                            // Closed while it was being made.
                            if (!making) return@launch
                            making = false
                            if (pages.isEmpty()) Toast.makeText(context, R.string.snip_failed, Toast.LENGTH_SHORT).show() else preview = pages
                        }
                    },
                    enabled = guide.steps.isNotEmpty(),
                ) { Text(stringResource(R.string.guide_preview)) }
                IconAct(Icons.Rounded.Close, R.string.snip_close, onClick = onClose)
            }
            Field(guide.title, R.string.guide_name, Modifier.fillMaxWidth()) { keep(guide.copy(title = it)) }
            if (guide.steps.isEmpty()) Text(stringResource(R.string.guide_empty), style = MaterialTheme.typography.bodyMedium)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(guide.steps, key = { _, s -> s.file }) { i, step ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
                        }
                        val small = remember(step.file) { GuideStore.image(context, step.file, 240)?.asImageBitmap() }
                        if (small != null) Image(small, stringResource(R.string.guide_draw), Modifier.size(64.dp).clickable { onDraw(step.file) }, contentScale = ContentScale.Fit)
                        Field(step.caption, R.string.guide_caption, Modifier.weight(1f)) { keep(guide.caption(step.file, it)) }
                        Column {
                            IconAct(Icons.Rounded.KeyboardArrowUp, R.string.pages_previous, enabled = i > 0, size = 28) { keep(guide.move(step.file, -1)) }
                            IconAct(Icons.Rounded.KeyboardArrowDown, R.string.pages_next, enabled = i < guide.steps.lastIndex, size = 28) { keep(guide.move(step.file, 1)) }
                        }
                        IconAct(Icons.Rounded.Delete, R.string.shelf_delete, size = 30) {
                            GuideStore.remove(context, step.file)
                            guide = GuideStore.load(context)
                        }
                    }
                }
            }
            if (!typing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onRecord) { Text(stringResource(R.string.record_start)) }
                GuideFormat.entries.forEach { f ->
                    FilterChip(format == f, { format = f }, { Text(if (f == GuideFormat.IMAGE) stringResource(R.string.guide_long_image) else f.name) })
                }
            }
            if (!typing) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { onExport(format, false) }, enabled = guide.steps.isNotEmpty()) { Text(stringResource(R.string.snip_share) + " ↗") }
                Button(onClick = { onExport(format, true) }, enabled = guide.steps.isNotEmpty()) { Text(stringResource(R.string.snip_save) + " ⤓") }
                Box(Modifier.weight(1f))
                if (guide.steps.isNotEmpty()) TextButton(onClick = {
                    if (!clearing) clearing = true else {
                        GuideStore.clear(context)
                        guide = Guide()
                        clearing = false
                        onClose()
                    }
                }) { Text(stringResource(if (clearing) R.string.guide_clear_sure else R.string.guide_clear)) }
            }
        }
    }
}
