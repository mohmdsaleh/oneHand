package com.appname.onehand.core.ui.picker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.IconLibrary
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.SegmentedPills

/**
 * Pick an icon from the library or type a short text to use as the icon. [onPick] gets the icon name
 * and the text; both null means "use the default icon".
 */
@Composable
fun IconPickerDialog(
    currentIcon: String?,
    currentText: String?,
    onDismiss: () -> Unit,
    onPick: (icon: String?, text: String?) -> Unit,
) {
    var tab by remember { mutableStateOf(if (!currentText.isNullOrBlank()) 1 else 0) }
    var query by remember { mutableStateOf("") }
    var text by remember { mutableStateOf(currentText.orEmpty()) }
    var selected by remember { mutableStateOf(currentIcon) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.icon_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SegmentedPills(listOf(stringResource(R.string.icon_tab_icons), stringResource(R.string.icon_tab_text)), tab, { tab = it })
                if (tab == 0) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.icon_search)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        singleLine = true, shape = CircleShape, modifier = Modifier.fillMaxWidth(),
                    )
                    val q = query.trim().lowercase()
                    val list = IconLibrary.all.filter { q.isEmpty() || it.first.contains(q) }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(52.dp),
                        modifier = Modifier.fillMaxWidth().height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(list, key = { it.first }) { (name, vector) ->
                            val isSel = selected == name
                            Box(
                                Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(2.dp, if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
                                    .clickable(role = Role.Button) { selected = name; text = "" }
                                    .semantics { contentDescription = name },
                                contentAlignment = Alignment.Center,
                            ) { Icon(vector, null) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.icon_text_hint), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(24); selected = null },
                        label = { Text(stringResource(R.string.icon_text_label)) },
                        singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text.ifBlank { "Aa" }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(selected.takeIf { tab == 0 }, text.takeIf { tab == 1 && it.isNotBlank() }); onDismiss() }) {
                Text(stringResource(R.string.done))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onPick(null, null); onDismiss() }) { Text(stringResource(R.string.icon_default)) }
                Spacer(Modifier.padding(2.dp))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
