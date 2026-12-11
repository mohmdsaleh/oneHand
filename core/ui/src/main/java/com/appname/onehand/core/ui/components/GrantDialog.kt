package com.appname.onehand.core.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.actions.PermissionChecker
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.rememberUiDeps

/** Explains a missing requirement and starts the matching grant flow. */
@Composable
fun GrantDialog(requirement: Requirement, onDismiss: () -> Unit) {
    val deps = rememberUiDeps()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shell = deps.shell()
    val shizukuRunning = shell.isRunning()
    val adb = PermissionChecker.adbSecureCommand(context.packageName)
    val appName = stringResource(R.string.app_name)
    val bodyRes = when (requirement) {
        Requirement.ACCESSIBILITY -> R.string.grant_accessibility
        Requirement.WRITE_SETTINGS -> R.string.grant_write_settings
        Requirement.NOTIFICATION_ACCESS -> R.string.grant_notification
        Requirement.DND_ACCESS -> R.string.grant_dnd
        Requirement.SHIZUKU -> if (shizukuRunning) R.string.grant_shizuku else R.string.grant_shizuku_missing
        Requirement.USAGE_ACCESS -> R.string.grant_usage
        Requirement.ADVANCED -> if (shizukuRunning) R.string.grant_advanced_shizuku else R.string.grant_advanced_adb
    }
    val body = stringResource(bodyRes, appName)
    val needsAdb = requirement == Requirement.ADVANCED && !shizukuRunning
    val needsInstall = requirement == Requirement.SHIZUKU && !shizukuRunning
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(requirement.badgeRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body)
                if (needsAdb) {
                    Text(adb, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    needsAdb -> clipboard.setText(AnnotatedString(adb))
                    needsInstall -> runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    else -> deps.permissions().request(requirement)
                }
                onDismiss()
            }) {
                Text(
                    stringResource(
                        when {
                            needsAdb -> R.string.copy_command
                            needsInstall -> R.string.get_shizuku
                            else -> R.string.allow
                        },
                    ),
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun TwoFieldDialog(
    title: String,
    firstLabel: String,
    secondLabel: String,
    numericSecond: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var first by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    var second by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    value = first, onValueChange = { first = it }, label = { Text(firstLabel) }, singleLine = true,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = second, onValueChange = { second = it }, label = { Text(secondLabel) },
                    singleLine = numericSecond,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = if (numericSecond) androidx.compose.ui.text.input.KeyboardType.Number
                        else androidx.compose.ui.text.input.KeyboardType.Uri,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = second.isNotBlank(), onClick = { onConfirm(first.trim(), second.trim()) }) {
                Text(stringResource(R.string.done))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
