package com.appname.onehand.core.overlay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.ClipboardHistory
import com.appname.onehand.core.actions.NotificationBridge
import com.appname.onehand.core.actions.QuickNotes
import com.appname.onehand.core.actions.QuickTimer
import com.appname.onehand.core.model.Calc
import com.appname.onehand.core.model.TimerFormat
import kotlinx.coroutines.delay

@Composable
private fun PanelTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

@Composable
internal fun ClipboardPanel(onClose: () -> Unit) {
    val context = LocalContext.current
    val items by ClipboardHistory.items.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        // The panel needs a moment to get focus before Android lets us read the clipboard.
        delay(200)
        ClipboardHistory.capture(context)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTitle(stringResource(R.string.panel_clipboard))
        if (items.isEmpty()) {
            Text(stringResource(R.string.panel_clipboard_empty), style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(items, key = { it }) { text ->
                    Row(Modifier.fillMaxWidth().clickable { ClipboardHistory.copy(context, text); onClose() }, verticalAlignment = Alignment.CenterVertically) {
                        Text(text, Modifier.weight(1f).padding(vertical = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { ClipboardHistory.remove(text) }) { Icon(Icons.Rounded.Close, stringResource(R.string.panel_remove)) }
                    }
                }
            }
            TextButton(onClick = { ClipboardHistory.clear() }) { Text(stringResource(R.string.panel_clear_all)) }
        }
        Text(stringResource(R.string.panel_clipboard_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun TimerPanel() {
    val context = LocalContext.current
    val endsAt by QuickTimer.endsAt.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null) {
            now = android.os.SystemClock.elapsedRealtime()
            delay(250)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelTitle(stringResource(R.string.panel_timer))
        val end = endsAt
        if (end != null) {
            Text(TimerFormat.remaining(end - now), style = MaterialTheme.typography.displayMedium)
            FilledTonalButton(onClick = { QuickTimer.cancel() }, shape = CircleShape) { Text(stringResource(R.string.panel_cancel)) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 5, 10, 15).forEach { m ->
                    FilledTonalButton(onClick = { QuickTimer.start(context, m * 60_000L) }, shape = CircleShape) { Text("$m") }
                }
            }
            Text(stringResource(R.string.panel_timer_minutes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun CalculatorPanel() {
    var expr by remember { mutableStateOf("") }
    val result = Calc.eval(expr)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(expr.ifEmpty { "0" }, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            if (expr.isNotEmpty() && result != null) "= " + Calc.format(result) else " ",
            style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary,
        )
        val rows = listOf(
            listOf("(", ")", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "+"),
            listOf("C", "0", ".", "="),
        )
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { key ->
                    FilledTonalButton(
                        onClick = {
                            when (key) {
                                "C" -> expr = if (expr.isEmpty()) "" else expr.dropLast(1)
                                "=" -> result?.let { expr = Calc.format(it) }
                                else -> expr += key
                            }
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = CircleShape,
                    ) { Text(key, style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
        TextButton(onClick = { expr = "" }) { Text(stringResource(R.string.panel_clear_all)) }
    }
}
