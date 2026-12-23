package com.appname.onehand.core.ui.picker

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.actions.ActionCategory
import com.appname.onehand.core.actions.AppEntry
import com.appname.onehand.core.actions.Modules
import com.appname.onehand.core.actions.PieIcon
import com.appname.onehand.core.actions.Requirement
import com.appname.onehand.core.actions.ResolvedAction
import com.appname.onehand.core.actions.androidVersionName
import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.BuiltinRings
import com.appname.onehand.core.model.ModuleIds
import com.appname.onehand.core.model.RingConfig
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.FullScreenDialog
import com.appname.onehand.core.ui.components.GrantDialog
import com.appname.onehand.core.ui.components.PieIconCircle
import com.appname.onehand.core.ui.components.RequirementBadge
import com.appname.onehand.core.ui.components.TwoFieldDialog
import com.appname.onehand.core.ui.rememberUiDeps

enum class PickerTab(val labelRes: Int, val icon: ImageVector) {
    ACTIONS(R.string.tab_actions, Icons.Rounded.FlashOn),
    MODULES(R.string.tab_modules, Icons.Rounded.Extension),
    RINGS(R.string.tab_rings, Icons.Rounded.DonutLarge),
    APPS(R.string.tab_apps, Icons.Rounded.Apps),
    SHORTCUTS(R.string.tab_shortcuts, Icons.Rounded.Link),
}

private class CustomEntry(val dialog: DevDialog, val icon: ImageVector, val title: String, val desc: String, val words: String)

private enum class DevDialog { NONE, INTENT, LINK, SHELL, KEYCODE, MACRO, CONDITIONAL, TEXT, PANEL, APP_WINDOW, APP_PAIR }

/**
 * "Replace <slice>" sheet: search, filter chips and every action, module, ring, app and shortcut.
 * Items already in the pie are dimmed; items with missing permissions show a red badge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActionPickerSheet(
    title: String,
    subtitle: String,
    usedKeys: Set<String>,
    rings: List<RingConfig>,
    onDismiss: () -> Unit,
    onPick: (ActionRef) -> Unit,
    current: ActionRef? = null,
    allowRings: Boolean = true,
    excludeRingId: String? = null,
) {
    val deps = rememberUiDeps()
    val resolver = deps.resolver()
    val registry = deps.registry()
    @Suppress("NAME_SHADOWING")
    val rings = remember(rings) { rings + BuiltinRings.all.filter { b -> rings.none { it.id == b.id } } }
    val permissions by deps.permissions().state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { deps.permissions().refresh() }

    var tab by rememberSaveable { mutableStateOf(PickerTab.ACTIONS) }
    var query by rememberSaveable { mutableStateOf("") }
    val customEntries = listOf(
        CustomEntry(DevDialog.APP_WINDOW, Icons.Rounded.PictureInPicture, stringResource(R.string.window_title), stringResource(R.string.window_desc), "app window floating freeform popup تطبيق نافذة حرة عائمة صغير"),
        CustomEntry(DevDialog.APP_PAIR, Icons.Rounded.VerticalSplit, stringResource(R.string.pair_title), stringResource(R.string.pair_desc), "app pair split screen two زوج تطبيقين تقسيم الشاشة"),
        CustomEntry(DevDialog.TEXT, Icons.Rounded.TextFields, stringResource(R.string.text_title), stringResource(R.string.text_desc), "text insert type write snippet نص كتابة إدخال"),
        CustomEntry(DevDialog.PANEL, Icons.Rounded.Dashboard, stringResource(R.string.panel_title), stringResource(R.string.panel_desc), "window floating buttons panel نافذة عائمة أزرار"),
        CustomEntry(DevDialog.INTENT, Icons.Rounded.Link, stringResource(R.string.dev_intent_title), stringResource(R.string.dev_intent_desc), "intent broadcast url link"),
        CustomEntry(DevDialog.SHELL, Icons.Rounded.Code, stringResource(R.string.dev_shell_title), stringResource(R.string.dev_shell_desc), "shell command adb"),
        CustomEntry(DevDialog.MACRO, Icons.Rounded.FlashOn, stringResource(R.string.macro_title), stringResource(R.string.macro_desc), "macro steps sequence"),
        CustomEntry(DevDialog.CONDITIONAL, Icons.Rounded.Extension, stringResource(R.string.cond_title), stringResource(R.string.cond_desc), "condition if else"),
        CustomEntry(DevDialog.KEYCODE, Icons.Rounded.Keyboard, stringResource(R.string.dev_key_title), stringResource(R.string.dev_key_desc), "key keycode button"),
    )
    var selected by remember { mutableStateOf<ActionRef?>(null) }
    var grant by remember { mutableStateOf<Requirement?>(null) }
    var devDialog by remember { mutableStateOf(DevDialog.NONE) }

    val allActions: List<ResolvedAction> = remember { registry.all.map { resolver.resolve(ActionRef.action(it.id)) } }
    val categoryOf = remember { registry.all.associate { it.id to it.category } }

    val apps by produceState(emptyList<AppEntry>()) { value = deps.apps().launchable() }
    val shortcutApps by produceState(emptyList<AppEntry>()) { value = deps.apps().shortcutProviders() }

    val shortcutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val intent = IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_INTENT, Intent::class.java)
            ?: return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val name = data.getStringExtra(Intent.EXTRA_SHORTCUT_NAME)
        selected = ActionRef.shortcut(intent.toUri(Intent.URI_INTENT_SCHEME), name)
    }

    fun tap(item: ResolvedAction) {
        if (usedKeys.contains(item.ref.key) && item.ref.key != current?.key) return
        if (!item.supported) return
        val missing = permissions.missing(item.requirements.filter { it != Requirement.ACCESSIBILITY })
        if (missing.isNotEmpty()) {
            grant = missing.first()
            return
        }
        selected = item.ref
    }

    FullScreenDialog(title = title, subtitle = subtitle, onDismiss = onDismiss) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_actions)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = CircleShape,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PickerTab.entries.filter { allowRings || it != PickerTab.RINGS }) { t ->
                    FilterChip(
                        selected = tab == t,
                        onClick = { tab = t },
                        label = { Text(stringResource(t.labelRes)) },
                        leadingIcon = { Icon(t.icon, null, Modifier.size(18.dp)) },
                        shape = CircleShape,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            val q = query.trim().lowercase()
            fun matches(vararg text: String) = q.isEmpty() || text.any { it.lowercase().contains(q) }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                when (tab) {
                    PickerTab.ACTIONS -> {
                        if (q.isEmpty()) {
                            item { PickerHeader(stringResource(R.string.suggested)) }
                            val suggested = listOf(resolver.resolve(ActionRef.module(ModuleIds.NOW_PLAYING))) +
                                registry.suggestedIds.map { resolver.resolve(ActionRef.action(it)) }
                            item {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    maxItemsInEachRow = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    suggested.forEach { s ->
                                        SuggestedCard(
                                            item = s,
                                            used = usedKeys.contains(s.ref.key) && s.ref.key != current?.key,
                                            selected = selected?.key == s.ref.key,
                                            missing = permissions.missing(s.requirements.filter { it != Requirement.ACCESSIBILITY }),
                                            onClick = { tap(s) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            ActionCategory.entries.filter { it != ActionCategory.DEVELOPER }.forEach { cat ->
                                item(key = "h_$cat") { PickerHeader(stringResource(cat.labelRes)) }
                                val list = allActions.filter { categoryOf[it.ref.id] == cat }
                                items(list, key = { it.ref.key }) { a ->
                                    PickerRow(a, usedKeys, current, selected, permissions.missing(a.requirements.filter { it != Requirement.ACCESSIBILITY })) { tap(a) }
                                }
                            }
                            item(key = "h_mine") { PickerHeader(stringResource(R.string.cat_yours_header)) }
                            item(key = "dev_text") {
                                SimpleRow(Icons.Rounded.TextFields, stringResource(R.string.text_title), stringResource(R.string.text_desc)) { devDialog = DevDialog.TEXT }
                            }
                            item(key = "dev_panel") {
                                SimpleRow(Icons.Rounded.Dashboard, stringResource(R.string.panel_title), stringResource(R.string.panel_desc)) { devDialog = DevDialog.PANEL }
                            }
                            item(key = "dev_window") {
                                SimpleRow(Icons.Rounded.PictureInPicture, stringResource(R.string.window_title), stringResource(R.string.window_desc)) { devDialog = DevDialog.APP_WINDOW }
                            }
                            item(key = "dev_pair") {
                                SimpleRow(Icons.Rounded.VerticalSplit, stringResource(R.string.pair_title), stringResource(R.string.pair_desc)) { devDialog = DevDialog.APP_PAIR }
                            }
                            item(key = "h_dev") { PickerHeader(stringResource(R.string.cat_developer_header)) }
                            item(key = "dev_intent") {
                                SimpleRow(Icons.Rounded.Link, stringResource(R.string.dev_intent_title), stringResource(R.string.dev_intent_desc)) { devDialog = DevDialog.INTENT }
                            }
                            item(key = "dev_shell") {
                                SimpleRow(Icons.Rounded.Code, stringResource(R.string.dev_shell_title), stringResource(R.string.dev_shell_desc)) {
                                    if (permissions.shizukuGranted) devDialog = DevDialog.SHELL else grant = Requirement.SHIZUKU
                                }
                            }
                            item(key = "dev_macro") {
                                SimpleRow(Icons.Rounded.FlashOn, stringResource(R.string.macro_title), stringResource(R.string.macro_desc)) { devDialog = DevDialog.MACRO }
                            }
                            item(key = "dev_cond") {
                                SimpleRow(Icons.Rounded.Extension, stringResource(R.string.cond_title), stringResource(R.string.cond_desc)) { devDialog = DevDialog.CONDITIONAL }
                            }
                            item(key = "dev_key") {
                                SimpleRow(Icons.Rounded.Keyboard, stringResource(R.string.dev_key_title), stringResource(R.string.dev_key_desc)) { devDialog = DevDialog.KEYCODE }
                            }
                        } else {
                            val list = allActions.filter { matches(it.title, it.subtitle, it.category) } +
                                Modules.all.map { resolver.resolve(ActionRef.module(it.id)) }.filter { matches(it.title, it.subtitle) }
                            items(list, key = { it.ref.key }) { a ->
                                PickerRow(a, usedKeys, current, selected, permissions.missing(a.requirements.filter { it != Requirement.ACCESSIBILITY })) { tap(a) }
                            }
                            // Actions you build yourself (text, button window, intent, macro …) are found by search too.
                            items(customEntries.filter { matches(it.title, it.desc, it.words) }, key = { "c_" + it.dialog.name }) { e ->
                                SimpleRow(e.icon, e.title, e.desc) {
                                    if (e.dialog == DevDialog.SHELL && !permissions.shizukuGranted) grant = Requirement.SHIZUKU else devDialog = e.dialog
                                }
                            }
                            val ringMatches = rings.filter { it.id != excludeRingId && matches(it.name) }
                            if (allowRings) {
                                items(ringMatches, key = { "r_" + it.id }) { r ->
                                    val ra = resolver.resolve(ActionRef.ring(r.id, r.name), rings)
                                    PickerRow(ra, usedKeys, current, selected, emptyList()) { tap(ra) }
                                }
                            }
                            items(apps.filter { matches(it.label) }.take(30), key = { "a_" + it.packageName + it.activity }) { app ->
                                AppRow(app, selected) { selected = ActionRef.app(app.packageName, app.activity, app.label) }
                            }
                        }
                    }

                    PickerTab.MODULES -> {
                        val list = Modules.all.map { resolver.resolve(ActionRef.module(it.id)) }.filter { matches(it.title, it.subtitle) }
                        items(list, key = { it.ref.key }) { a ->
                            PickerRow(a, usedKeys, current, selected, permissions.missing(a.requirements)) { tap(a) }
                        }
                    }

                    PickerTab.RINGS -> {
                        val list = rings.filter { it.id != excludeRingId && matches(it.name) }
                        if (list.isEmpty()) item { EmptyHint(stringResource(R.string.no_rings)) }
                        items(list, key = { it.id }) { r ->
                            val ra = resolver.resolve(ActionRef.ring(r.id, r.name), rings)
                            PickerRow(ra, usedKeys, current, selected, emptyList()) { tap(ra) }
                        }
                    }

                    PickerTab.APPS -> {
                        val list = apps.filter { matches(it.label, it.packageName) }
                        if (apps.isEmpty()) item { EmptyHint(stringResource(R.string.loading_apps)) }
                        if (q.isEmpty()) {
                            item(key = "app_window") {
                                SimpleRow(Icons.Rounded.PictureInPicture, stringResource(R.string.window_title), stringResource(R.string.window_desc)) { devDialog = DevDialog.APP_WINDOW }
                            }
                            item(key = "app_pair") {
                                SimpleRow(Icons.Rounded.VerticalSplit, stringResource(R.string.pair_title), stringResource(R.string.pair_desc)) { devDialog = DevDialog.APP_PAIR }
                            }
                        }
                        items(list, key = { it.packageName + "/" + it.activity }) { app ->
                            AppRow(app, selected) { selected = ActionRef.app(app.packageName, app.activity, app.label) }
                        }
                    }

                    PickerTab.SHORTCUTS -> {
                        item {
                            SimpleRow(Icons.Rounded.Public, stringResource(R.string.open_link_title), stringResource(R.string.open_link_desc)) { devDialog = DevDialog.LINK }
                        }
                        item {
                            SimpleRow(Icons.Rounded.Link, stringResource(R.string.dev_intent_title), stringResource(R.string.dev_intent_desc)) { devDialog = DevDialog.INTENT }
                        }
                        val sel = selected
                        if (sel != null && (sel.kind == com.appname.onehand.core.model.ActionKind.SHORTCUT)) {
                            item {
                                val r = resolver.resolve(sel)
                                PickerRow(r, emptySet(), null, selected, emptyList()) { }
                            }
                        }
                        item { PickerHeader(stringResource(R.string.app_shortcuts)) }
                        items(shortcutApps.filter { matches(it.label) }, key = { "s_" + it.packageName + it.activity }) { app ->
                            AppRow(app, null) {
                                runCatching {
                                    shortcutLauncher.launch(Intent(Intent.ACTION_CREATE_SHORTCUT).setClassName(app.packageName, app.activity))
                                }
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = {
                        selected?.let(onPick)
                        onDismiss()
                    },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.done), fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    grant?.let { GrantDialog(it) { grant = null } }
    when (devDialog) {
        DevDialog.NONE -> Unit
        DevDialog.INTENT -> IntentEditorDialog(
            initial = null, startAsLink = false,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.LINK -> IntentEditorDialog(
            initial = null, startAsLink = true,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.SHELL -> TwoFieldDialog(
            stringResource(R.string.dev_shell_title), stringResource(R.string.field_label), stringResource(R.string.field_command),
            onDismiss = { devDialog = DevDialog.NONE },
        ) { label, cmd -> selected = ActionRef.shell(cmd, label.ifBlank { null }); devDialog = DevDialog.NONE }

        DevDialog.APP_WINDOW -> AppWindowDialog(
            apps = apps,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.APP_PAIR -> AppPairDialog(
            apps = apps,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.TEXT -> TextActionDialog(
            initial = null,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.PANEL -> PanelEditorDialog(
            initial = null, rings = rings,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.MACRO -> MacroEditorDialog(
            initial = null, rings = rings,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.CONDITIONAL -> ConditionalEditorDialog(
            initial = null, rings = rings,
            onDismiss = { devDialog = DevDialog.NONE },
            onSave = { ref -> selected = ref },
        )

        DevDialog.KEYCODE -> TwoFieldDialog(
            stringResource(R.string.dev_key_title), stringResource(R.string.field_label), stringResource(R.string.field_keycode),
            numericSecond = true,
            onDismiss = { devDialog = DevDialog.NONE },
        ) { label, code ->
            code.toIntOrNull()?.let { selected = ActionRef.keyCode(it, label.ifBlank { null }) }
            devDialog = DevDialog.NONE
        }
    }
}

@Composable
private fun PickerHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp),
    )
}

@Composable
private fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
}

@Composable
private fun SuggestedCard(
    item: ResolvedAction,
    used: Boolean,
    selected: Boolean,
    missing: List<Requirement>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(if (selected) 2.dp else 0.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, shape)
            .clickable(enabled = !used, role = Role.Button, onClick = onClick)
            .alpha(if (used) 0.45f else 1f)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PieIconCircle(item.icon, size = 36.dp)
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (used) stringResource(R.string.in_your_pie) else item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.supported) RequirementBadge(stringResource(R.string.needs_android, androidVersionName(item.minSdk)))
        else missing.firstOrNull()?.let { RequirementBadge(stringResource(it.badgeRes)) }
    }
}

@Composable
private fun PickerRow(
    item: ResolvedAction,
    usedKeys: Set<String>,
    current: ActionRef?,
    selected: ActionRef?,
    missing: List<Requirement>,
    onClick: () -> Unit,
) {
    val used = usedKeys.contains(item.ref.key) && item.ref.key != current?.key
    val isSelected = selected?.key == item.ref.key
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = !used, role = Role.Button, onClick = onClick)
            .alpha(if (used || !item.supported) 0.45f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PieIconCircle(item.icon, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (used) stringResource(R.string.in_your_pie) else item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.supported) {
                Spacer(Modifier.height(4.dp))
                RequirementBadge(stringResource(R.string.needs_android, androidVersionName(item.minSdk)))
            } else if (missing.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                RequirementBadge(stringResource(missing.first().badgeRes))
            }
        }
        if (isSelected) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun SimpleRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    PickerRow(
        ResolvedAction(ActionRef(id = title), title, subtitle, "", PieIcon.Vector(icon), emptyList()),
        emptySet(), null, null, emptyList(), onClick,
    )
}

@Composable
private fun AppRow(app: AppEntry, selected: ActionRef?, onClick: () -> Unit) {
    val deps = rememberUiDeps()
    val icon = remember(app.packageName) {
        deps.apps().icon(app.packageName)?.let { PieIcon.Bitmap(it) } ?: PieIcon.Vector(Icons.Rounded.Apps)
    }
    val ref = ActionRef.app(app.packageName, app.activity, app.label)
    PickerRow(
        ResolvedAction(ref, app.label, app.packageName, "", icon, emptyList()),
        emptySet(), null, selected, emptyList(), onClick,
    )
}

