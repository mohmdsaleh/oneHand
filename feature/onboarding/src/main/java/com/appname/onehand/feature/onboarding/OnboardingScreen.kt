package com.appname.onehand.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.model.PieHit
import com.appname.onehand.core.ui.SettingsEditorViewModel
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.IconCircle
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.pie.LivePiePreview
import com.appname.onehand.core.ui.rememberUiDeps
import com.appname.onehand.core.ui.R as UiR

private const val STEPS = 4

/** First launch: what the gesture is, the accessibility service, then optional permissions. */
@Composable
fun OnboardingScreen(onFinished: () -> Unit, viewModel: SettingsEditorViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deps = rememberUiDeps()
    val perms by deps.permissions().state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { deps.permissions().refresh() }
    var step by rememberSaveable { mutableIntStateOf(0) }
    val appName = stringResource(UiR.string.app_name)
    val context = LocalContext.current

    fun finish() {
        viewModel.edit { it.copy(onboardingDone = true) }
        onFinished()
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                repeat(STEPS) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
                    )
                }
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "onboarding",
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (s) {
                        0 -> {
                            Title(appName)
                            Body(stringResource(UiR.string.tagline))
                            LivePiePreview(settings, height = 300.dp)
                            Body(stringResource(R.string.welcome_body, appName))
                        }

                        1 -> {
                            Title(stringResource(R.string.how_title))
                            LivePiePreview(settings, height = 240.dp, fixedHighlight = PieHit.Slice(3))
                            Bullet(Icons.Rounded.Gesture, stringResource(R.string.how_1))
                            Bullet(Icons.Rounded.TouchApp, stringResource(R.string.how_2))
                            Bullet(Icons.Rounded.CheckCircle, stringResource(R.string.how_3))
                        }

                        2 -> {
                            Title(stringResource(R.string.a11y_title))
                            Body(stringResource(R.string.a11y_body, appName))
                            Bullet(Icons.Rounded.Lock, stringResource(R.string.a11y_privacy))
                            SettingRow(
                                title = stringResource(R.string.a11y_row),
                                subtitle = stringResource(if (perms.accessibility) R.string.status_on else R.string.status_off),
                                icon = Icons.Rounded.AccessibilityNew,
                                trailing = {
                                    if (perms.accessibility) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                                    else TonalPill(stringResource(R.string.turn_on), onClick = { deps.permissions().request(Requirement.ACCESSIBILITY) })
                                },
                            )
                            Body(stringResource(R.string.a11y_steps, appName))
                        }

                        else -> {
                            Title(stringResource(R.string.optional_title))
                            Body(stringResource(R.string.optional_body))
                            OptionalRow(Icons.Rounded.Brightness6, stringResource(R.string.opt_write), stringResource(R.string.opt_write_sub), perms.writeSettings, GroupPos.FIRST) {
                                deps.permissions().request(Requirement.WRITE_SETTINGS)
                            }
                            OptionalRow(Icons.Rounded.BatteryAlert, stringResource(R.string.opt_battery), stringResource(R.string.opt_battery_sub, appName), perms.batteryUnrestricted, GroupPos.MIDDLE) {
                                runCatching { context.startActivity(deps.permissions().batteryIntent()) }
                            }
                            OptionalRow(Icons.Rounded.Notifications, stringResource(R.string.opt_notif), stringResource(R.string.opt_notif_sub), perms.notificationAccess, GroupPos.MIDDLE) {
                                deps.permissions().request(Requirement.NOTIFICATION_ACCESS)
                            }
                            OptionalRow(Icons.Rounded.DoNotDisturbOn, stringResource(R.string.opt_dnd), stringResource(R.string.opt_dnd_sub), perms.dndAccess, GroupPos.LAST) {
                                deps.permissions().request(Requirement.DND_ACCESS)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text(stringResource(R.string.back)) }
                else TextButton(onClick = { finish() }) { Text(stringResource(R.string.skip)) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { if (step < STEPS - 1) step++ else finish() },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 52.dp),
                ) {
                    Text(stringResource(if (step < STEPS - 1) R.string.next else R.string.start))
                }
            }
        }
    }
}

@Composable
private fun Title(text: String) {
    Text(text, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconCircle(icon, size = 36.dp)
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun OptionalRow(icon: ImageVector, title: String, subtitle: String, granted: Boolean, pos: GroupPos, onAllow: () -> Unit) {
    SettingRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        pos = pos,
        trailing = {
            if (granted) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            else TonalPill(stringResource(UiR.string.allow), onClick = onAllow)
        },
    )
}

