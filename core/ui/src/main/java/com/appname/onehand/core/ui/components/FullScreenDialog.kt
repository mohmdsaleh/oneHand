package com.appname.onehand.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.appname.onehand.core.ui.R

/**
 * Full-screen pickers are drawn as a layer inside the app window, not in a separate dialog window.
 * A dialog window does not reliably receive the system-bar insets, which made the bottom of the
 * picker (the Done and Cancel buttons) slide under the navigation bar. The app window always has
 * correct insets, so this layer pads itself with them.
 */
@Stable
class OverlayHostState {
    class Entry(val id: Long) {
        var content by mutableStateOf<@Composable () -> Unit>({})
    }

    val entries = mutableStateListOf<Entry>()
    private var next = 0L

    fun open(): Entry = Entry(next++).also { entries.add(it) }
    fun close(entry: Entry) {
        entries.remove(entry)
    }
}

val LocalOverlayHost = staticCompositionLocalOf<OverlayHostState?> { null }

/** Draws every open full-screen layer. Place it last inside the root Box of the app. */
@Composable
fun OverlayLayer(state: OverlayHostState) {
    state.entries.toList().forEach { entry ->
        key(entry.id) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    // Swallow touches so nothing behind the layer reacts.
                    .pointerInput(Unit) { detectTapGestures { } },
                color = MaterialTheme.colorScheme.surface,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)),
                    contentAlignment = Alignment.TopCenter,
                ) { entry.content() }
            }
        }
    }
}

/** A full-screen picker with a close button and a title. [content] fills the space under the header. */
@Composable
fun FullScreenDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalOverlayHost.current
    val body: @Composable () -> Unit = {
        BackHandler(onBack = onDismiss)
        FullScreenBody(title, subtitle, onDismiss, content)
    }
    if (host == null) {
        // No host (previews, tests): fall back to a dialog window.
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { body() }
        }
        return
    }
    val entry = remember(host) { host.open() }
    DisposableEffect(entry) { onDispose { host.close(entry) } }
    SideEffect { entry.content = body }
}

@Composable
private fun FullScreenBody(title: String, subtitle: String?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.cd_close)) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        content()
    }
}
