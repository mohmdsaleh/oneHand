package com.appname.onehand.core.ui.picker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.ui.R

/**
 * The full "how do I trigger MacroDroid (or Tasker) from a slice" tutorial, as list items so it can
 * live in a screen or in a dialog.
 */
fun LazyListScope.intentTutorialItems(appName: String) {
    item { Intro(appName) }
    item {
        TutorialCard(R.string.tut_macrodroid_title) {
            Sub(R.string.tut_macrodroid_in_md)
            Steps(R.array.tut_macrodroid_md_steps)
            Sub(R.string.tut_macrodroid_in_app, appName)
            Steps(R.array.tut_macrodroid_app_steps, appName)
            Code("adb shell am broadcast -a com.onehandpro.RUN_MACRO")
            Note(R.string.tut_macrodroid_adb)
        }
    }
    item {
        TutorialCard(R.string.tut_extras_title) {
            Body(R.string.tut_extras_body)
            Steps(R.array.tut_extras_steps)
        }
    }
    item {
        TutorialCard(R.string.tut_tasker_title) {
            Steps(R.array.tut_tasker_steps)
        }
    }
    item {
        TutorialCard(R.string.tut_examples_title) {
            Example(R.string.tut_ex_link, "Link", "https://example.com")
            Example(R.string.tut_ex_call, "Intent · Activity", "action: android.intent.action.DIAL\ndata: tel:+123456789")
            Example(R.string.tut_ex_mail, "Intent · Activity", "action: android.intent.action.SENDTO\ndata: mailto:me@example.com\nextra (string): android.intent.extra.SUBJECT = Hello")
            Example(R.string.tut_ex_share, "Intent · Activity", "action: android.intent.action.SEND\nmime: text/plain\nextra (string): android.intent.extra.TEXT = Hello")
            Example(R.string.tut_ex_activity, "Intent · Activity", "package: com.android.settings\nclass: com.android.settings.Settings\$WifiSettingsActivity")
            Example(R.string.tut_ex_broadcast, "Intent · Broadcast", "action: com.example.MY_EVENT\nextra (string): name = value")
        }
    }
    item {
        TutorialCard(R.string.tut_fields_title) {
            Steps(R.array.tut_fields)
        }
    }
    item {
        TutorialCard(R.string.tut_trouble_title) {
            Steps(R.array.tut_trouble)
        }
    }
}

@Composable
private fun Intro(appName: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.tut_intro_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.tut_intro_body, appName),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TutorialCard(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Sub(res: Int, vararg args: Any) {
    Text(stringResource(res, *args), style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun Body(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Note(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Code(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(12.dp),
    )
}

@Composable
private fun Example(title: Int, kind: String, code: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        Text(kind, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Code(code)
    }
}

@Composable
private fun Steps(array: Int, vararg args: Any) {
    val items = stringArrayResource(array)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, raw ->
            val text = if (args.isNotEmpty()) runCatching { raw.format(*args) }.getOrDefault(raw) else raw
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(top = 2.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.width(10.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}
