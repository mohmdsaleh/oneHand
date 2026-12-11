package com.appname.onehand.core.ui.picker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.Condition
import com.appname.onehand.core.model.ConditionType
import com.appname.onehand.core.model.ConditionalSpec
import com.appname.onehand.core.model.MacroSpec
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.FullScreenDialog
import com.appname.onehand.core.ui.rememberUiDeps
import kotlin.math.roundToInt

/** Builds a macro: a row of actions run one after another. */
@Composable
fun MacroEditorDialog(
    initial: ActionRef?,
    rings: List<RingConfig>,
    onDismiss: () -> Unit,
    onSave: (ActionRef) -> Unit,
) {
    val resolver = rememberUiDeps().resolver()
    val start = remember(initial) { MacroSpec.fromJson(initial?.extra) ?: MacroSpec() }
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var steps by remember { mutableStateOf(start.steps) }
    var delay by remember { mutableStateOf(start.delayMs) }
    var adding by remember { mutableStateOf(false) }

    FullScreenDialog(stringResource(R.string.macro_title), stringResource(R.string.macro_sub), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(label, { label = it.take(24) }, singleLine = true, label = { Text(stringResource(R.string.field_label)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.macro_steps), style = MaterialTheme.typography.titleMedium)
            steps.forEachIndexed { i, ref ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}. ${resolver.resolve(ref).title}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(onClick = { if (i > 0) steps = steps.toMutableList().also { it.add(i - 1, it.removeAt(i)) } }, enabled = i > 0) {
                        Icon(Icons.Rounded.ArrowUpward, stringResource(R.string.move_up))
                    }
                    IconButton(onClick = { if (i < steps.lastIndex) steps = steps.toMutableList().also { it.add(i + 1, it.removeAt(i)) } }, enabled = i < steps.lastIndex) {
                        Icon(Icons.Rounded.ArrowDownward, stringResource(R.string.move_down))
                    }
                    IconButton(onClick = { steps = steps.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                }
            }
            if (steps.isEmpty()) Text(stringResource(R.string.macro_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { adding = true }, enabled = steps.size < MacroSpec.MAX_STEPS) { Text(stringResource(R.string.macro_add_step)) }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.macro_delay, delay), style = MaterialTheme.typography.titleMedium)
            Slider(delay.toFloat(), { delay = (it / 50f).roundToInt() * 50 }, valueRange = 0f..2000f)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    onSave(ActionRef.macro(MacroSpec(steps, delay), label.trim().ifBlank { null }).copy(icon = initial?.icon, iconText = initial?.iconText))
                    onDismiss()
                },
                enabled = steps.isNotEmpty(),
                shape = CircleShape,
            ) { Text(stringResource(R.string.done)) }
        }
    }
    if (adding) {
        ActionPickerSheet(
            title = stringResource(R.string.macro_add_step), subtitle = "", usedKeys = emptySet(), rings = rings,
            onDismiss = { adding = false }, onPick = { steps = steps + it }, allowRings = false,
        )
    }
}

private val conditionLabels = mapOf(
    ConditionType.TIME_RANGE to R.string.cond_time,
    ConditionType.CHARGING to R.string.cond_charging,
    ConditionType.WIFI_CONNECTED to R.string.cond_wifi,
    ConditionType.LANDSCAPE to R.string.cond_landscape,
    ConditionType.HEADPHONES to R.string.cond_headphones,
    ConditionType.APP_IN_FRONT to R.string.cond_app,
)

private fun clock(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

/** Builds an "if … then … otherwise …" action. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConditionalEditorDialog(
    initial: ActionRef?,
    rings: List<RingConfig>,
    onDismiss: () -> Unit,
    onSave: (ActionRef) -> Unit,
) {
    val deps = rememberUiDeps()
    val resolver = deps.resolver()
    val start = remember(initial) { ConditionalSpec.fromJson(initial?.extra) ?: ConditionalSpec() }
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var cond by remember { mutableStateOf(start.condition) }
    var then by remember { mutableStateOf(start.then) }
    var otherwise by remember { mutableStateOf(start.otherwise) }
    var picking by remember { mutableStateOf(0) } // 1 = then, 2 = otherwise

    FullScreenDialog(stringResource(R.string.cond_title), stringResource(R.string.cond_sub), onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(label, { label = it.take(24) }, singleLine = true, label = { Text(stringResource(R.string.field_label)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.cond_if), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConditionType.entries.forEach { t ->
                    FilterChip(selected = cond.type == t, onClick = { cond = cond.copy(type = t) }, label = { Text(stringResource(conditionLabels.getValue(t))) }, shape = CircleShape)
                }
            }
            if (cond.type == ConditionType.TIME_RANGE) {
                Text(stringResource(R.string.cond_from, clock(cond.from)))
                Slider(cond.from.toFloat(), { cond = cond.copy(from = (it / 15f).roundToInt() * 15) }, valueRange = 0f..1425f)
                Text(stringResource(R.string.cond_to, clock(cond.to)))
                Slider(cond.to.toFloat(), { cond = cond.copy(to = (it / 15f).roundToInt() * 15) }, valueRange = 0f..1425f)
            }
            if (cond.type == ConditionType.APP_IN_FRONT) {
                OutlinedTextField(
                    cond.value, { cond = cond.copy(value = it.trim()) }, singleLine = true,
                    label = { Text(stringResource(R.string.cond_package)) }, modifier = Modifier.fillMaxWidth(),
                    supportingText = { deps.apps().label(cond.value)?.let { Text(it) } },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(cond.negate, { cond = cond.copy(negate = it) })
                Spacer(Modifier.padding(4.dp))
                Text(stringResource(R.string.cond_negate))
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.cond_then), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { picking = 1 }) { Text(if (then.isNone) stringResource(R.string.cond_choose) else resolver.resolve(then).title) }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.cond_otherwise), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { picking = 2 }) { Text(if (otherwise.isNone) stringResource(R.string.cond_nothing) else resolver.resolve(otherwise).title) }
            if (!otherwise.isNone) TextButtonClear { otherwise = ActionRef.None }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    onSave(ActionRef.conditional(ConditionalSpec(cond, then, otherwise), label.trim().ifBlank { null }).copy(icon = initial?.icon, iconText = initial?.iconText))
                    onDismiss()
                },
                enabled = !then.isNone && (cond.type != ConditionType.APP_IN_FRONT || cond.value.isNotBlank()),
                shape = CircleShape,
            ) { Text(stringResource(R.string.done)) }
        }
    }
    if (picking != 0) {
        ActionPickerSheet(
            title = stringResource(if (picking == 1) R.string.cond_then else R.string.cond_otherwise), subtitle = "",
            usedKeys = emptySet(), rings = rings, allowRings = false,
            onDismiss = { picking = 0 },
            onPick = { if (picking == 1) then = it else otherwise = it },
        )
    }
}

@Composable
private fun TextButtonClear(onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(stringResource(R.string.cond_clear)) }
}
