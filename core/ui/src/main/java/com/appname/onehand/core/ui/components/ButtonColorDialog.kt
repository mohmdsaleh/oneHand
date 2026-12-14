package com.appname.onehand.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.ActionTint
import com.appname.onehand.core.ui.R

/** Picks the color of one button: none, one of the palette, or a custom one. [current] 0 means none. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ButtonColorDialog(current: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    if (custom) {
        ColorPickerDialog(
            initial = if (current != 0L) current else 0xFF4F8DF7,
            onDismiss = { custom = false },
            onPick = { onPick(it); onDismiss() },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.btn_color_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ActionTint.palette.forEach { p ->
                        ColorSwatch(Color(p), current == p, { onPick(p); onDismiss() }, "", size = 40.dp)
                    }
                }
                Row { TextButton(onClick = { custom = true }) { Text(stringResource(R.string.btn_color_dialog_custom)) } }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.btn_color_dialog_close)) } },
        dismissButton = { TextButton(onClick = { onPick(0L); onDismiss() }) { Text(stringResource(R.string.btn_color_dialog_none)) } },
    )
}
