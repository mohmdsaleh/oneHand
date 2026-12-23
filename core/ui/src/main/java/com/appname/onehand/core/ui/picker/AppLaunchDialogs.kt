package com.appname.onehand.core.ui.picker

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.AppEntry
import com.appname.onehand.core.actions.AppLaunchers
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppPairSpec
import com.appname.onehand.core.model.AppTarget
import com.appname.onehand.core.model.AppWindowSpec
import com.appname.onehand.core.model.WindowPlace
import com.appname.onehand.core.model.WindowSize
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.FullScreenDialog
import com.appname.onehand.core.ui.rememberUiDeps
import kotlinx.coroutines.launch

private fun AppEntry.target() = AppTarget(packageName, activity, label)

/** Picks the app, size and place of an app window. */
@Composable
fun AppWindowDialog(apps: List<AppEntry>, onDismiss: () -> Unit, onSave: (ActionRef) -> Unit) {
    val deps = rememberUiDeps()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var app by remember { mutableStateOf<AppEntry?>(null) }
    var size by remember { mutableStateOf(WindowSize.MEDIUM) }
    var place by remember { mutableStateOf(WindowPlace.BOTTOM) }
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<Int?>(null) }
    val supported = remember { AppLaunchers.freeformSupported(context) }
    val shizuku = remember { deps.shell().isGranted() }

    FullScreenDialog(stringResource(R.string.window_title), stringResource(R.string.window_desc), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(
                stringResource(note ?: if (supported) R.string.window_ready else R.string.window_not_ready),
                style = MaterialTheme.typography.bodySmall,
                color = if (supported) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
            if (!supported && shizuku) {
                TextButton(onClick = {
                    scope.launch {
                        note = if (AppLaunchers.allowFreeform(deps.shell())) R.string.window_allowed else R.string.window_allow_failed
                    }
                }) { Text(stringResource(R.string.window_allow)) }
            }
            Choices(
                R.string.window_size, WindowSize.entries, size,
                { if (it == WindowSize.SMALL) R.string.window_small else if (it == WindowSize.MEDIUM) R.string.window_medium else R.string.window_large },
            ) { size = it }
            Choices(
                R.string.window_place, WindowPlace.entries, place,
                { if (it == WindowPlace.TOP) R.string.window_top else if (it == WindowPlace.CENTER) R.string.window_center else R.string.window_bottom },
            ) { place = it }
            Text(stringResource(R.string.window_choose_app), style = MaterialTheme.typography.titleSmall)
            AppList(apps, app, query, { query = it }, Modifier.weight(1f)) { app = it }
        }
        SaveBar(app != null) {
            val chosen = app ?: return@SaveBar
            onSave(ActionRef.appWindow(AppWindowSpec(chosen.target(), size, place), null))
            onDismiss()
        }
    }
}

/** Picks the two apps of a pair. */
@Composable
fun AppPairDialog(apps: List<AppEntry>, onDismiss: () -> Unit, onSave: (ActionRef) -> Unit) {
    var first by remember { mutableStateOf<AppEntry?>(null) }
    var second by remember { mutableStateOf<AppEntry?>(null) }
    var picking by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }

    FullScreenDialog(stringResource(R.string.pair_title), stringResource(R.string.pair_desc), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.pair_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            listOf(first to R.string.pair_first, second to R.string.pair_second).forEachIndexed { i, (app, title) ->
                val name = app?.label ?: "…"
                val modifier = Modifier.fillMaxWidth()
                if (picking == i) {
                    Button(onClick = { picking = i }, modifier = modifier, shape = CircleShape) { Text("${stringResource(title)}: $name") }
                } else {
                    OutlinedButton(onClick = { picking = i }, modifier = modifier, shape = CircleShape) { Text("${stringResource(title)}: $name") }
                }
            }
            TextButton(onClick = { val a = first; first = second; second = a }) { Text(stringResource(R.string.pair_swap)) }
            AppList(apps, if (picking == 0) first else second, query, { query = it }, Modifier.weight(1f)) { chosen ->
                if (picking == 0) {
                    first = chosen
                    picking = 1
                } else {
                    second = chosen
                }
                query = ""
            }
        }
        val ready = first != null && second != null && first?.packageName != second?.packageName
        SaveBar(ready) {
            val a = first ?: return@SaveBar
            val b = second ?: return@SaveBar
            onSave(ActionRef.appPair(AppPairSpec(a.target(), b.target()), null))
            onDismiss()
        }
    }
}

@Composable
private fun <T> Choices(title: Int, all: List<T>, chosen: T, label: (T) -> Int, onPick: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        all.forEach { v -> FilterChip(selected = v == chosen, onClick = { onPick(v) }, label = { Text(stringResource(label(v))) }, shape = CircleShape) }
    }
}

@Composable
private fun AppList(
    apps: List<AppEntry>,
    chosen: AppEntry?,
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier,
    onPick: (AppEntry) -> Unit,
) {
    val deps = rememberUiDeps()
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(
            query, onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = CircleShape,
            placeholder = { Text(stringResource(R.string.search_actions)) },
        )
        val q = query.trim().lowercase()
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(apps.filter { q.isEmpty() || it.label.lowercase().contains(q) }, key = { it.packageName + "/" + it.activity }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(app) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icon = remember(app.packageName) { deps.apps().icon(app.packageName) }
                    if (icon != null) Image(icon, null, Modifier.size(34.dp)) else Spacer(Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (app == chosen) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SaveBar(enabled: Boolean, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
        Button(onClick = onSave, enabled = enabled, shape = CircleShape) { Text(stringResource(R.string.done)) }
    }
}
