package com.appname.onehand.feature.rings

import android.content.ComponentName
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppWidgetRefs
import com.appname.onehand.core.ui.AppWidgetsHost

/**
 * Lists the app widgets installed on the phone. Picking one reserves a widget id, asks Android to bind it
 * (the system may show its own "allow" screen the first time) and hands back the grid item that shows it.
 */
@Composable
fun WidgetPickerDialog(onDismiss: () -> Unit, onPick: (ActionRef) -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    val providers = remember {
        AppWidgetsHost.providers(context).map { info ->
            val label = runCatching { info.loadLabel(pm) }.getOrNull().orEmpty().ifBlank { info.provider.shortClassName }
            val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }.getOrDefault(info.provider.packageName)
            Triple(info, label, app)
        }.sortedWith(compareBy({ it.third.lowercase() }, { it.second.lowercase() }))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wp_title)) },
        text = {
            Column {
                Text(stringResource(R.string.wp_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (providers.isEmpty()) Text(stringResource(R.string.wp_empty), modifier = Modifier.padding(top = 8.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(providers) { (info, label, app) ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                val provider: ComponentName = info.provider
                                val id = AppWidgetsHost.allocate(context)
                                if (AppWidgetsHost.bind(context, id, provider)) {
                                    AppWidgetsHost.configureIntent(info, id)?.let { runCatching { context.startActivity(it) } }
                                } else {
                                    runCatching { context.startActivity(AppWidgetsHost.bindIntent(id, provider)) }
                                }
                                onPick(AppWidgetRefs.make(id, provider.flattenToString(), label))
                                onDismiss()
                            }.padding(vertical = 8.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.titleSmall)
                            Text(app, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(com.appname.onehand.core.ui.R.string.cancel)) } },
    )
}
