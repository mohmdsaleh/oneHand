package com.appname.onehand.feature.settings

import com.appname.onehand.core.ui.components.LabeledSlider
import androidx.compose.material3.TextButton
import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appname.onehand.core.model.AppPalette
import com.appname.onehand.core.model.HapticStrength
import com.appname.onehand.core.model.SizeConversion
import com.appname.onehand.core.model.SizeUnit
import com.appname.onehand.core.model.ThemeMode
import com.appname.onehand.core.ui.components.ChevronIcon
import androidx.compose.material.icons.rounded.Tune
import com.appname.onehand.core.ui.components.ColorPickerDialog
import com.appname.onehand.core.ui.components.ColorSwatch
import com.appname.onehand.core.ui.components.DashedCircleButton
import com.appname.onehand.core.ui.components.ExpandableCard
import com.appname.onehand.core.ui.components.GroupCard
import com.appname.onehand.core.ui.components.GroupPos
import com.appname.onehand.core.ui.components.ScreenHeader
import com.appname.onehand.core.ui.components.ScreenList
import com.appname.onehand.core.ui.components.SectionHeader
import com.appname.onehand.core.ui.components.SegmentedPills
import com.appname.onehand.core.ui.components.SettingRow
import com.appname.onehand.core.ui.components.SliderRow
import com.appname.onehand.core.ui.components.SwitchRow
import com.appname.onehand.core.ui.components.TonalPill
import com.appname.onehand.core.ui.SizeSlider
import com.appname.onehand.core.ui.displaySizePx
import com.appname.onehand.core.ui.rememberUiDeps
import com.appname.onehand.core.ui.theme.Palettes
import kotlin.math.roundToInt
import com.appname.onehand.core.ui.R as UiR

private const val TILE_SERVICE = "com.appname.onehand.PauseTileService"

fun paletteNameRes(p: AppPalette): Int = when (p) {
    AppPalette.LILAC -> UiR.string.palette_lilac
    AppPalette.OCEAN -> UiR.string.palette_ocean
    AppPalette.MINT -> UiR.string.palette_mint
    AppPalette.SUNSET -> UiR.string.palette_sunset
    AppPalette.ROSE -> UiR.string.palette_rose
    AppPalette.SLATE -> UiR.string.palette_slate
    AppPalette.CUSTOM -> UiR.string.palette_custom
}

@Composable
fun SettingsScreen(
    onReliability: () -> Unit,
    onExcludedApps: () -> Unit,
    onAbout: () -> Unit,
    onDiagnostics: () -> Unit,
    onNotifications: () -> Unit,
    onTutorial: () -> Unit,
    onInput: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val deps = rememberUiDeps()
    val appName = stringResource(UiR.string.app_name)
    var pickCustom by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    if (confirmReset) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.reset_all)) },
            text = { Text(stringResource(R.string.reset_all_confirm)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false; viewModel.resetAll() }) {
                    Text(stringResource(R.string.reset_all_do))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.reset_all_cancel))
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { Toast.makeText(context, context.getString(it), Toast.LENGTH_SHORT).show() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.setAutoBackupFolder(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.import(uri)
    }

    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    ScreenList {
        // Search: each group of rows starts with mark(keywords); the rows are shown only when the keywords match the search.
        var visible = true
        var shown = 0
        fun mark(keywords: String) { val k = keywords.lowercase(); visible = words.all { k.contains(it) } }
        fun row(content: @Composable androidx.compose.foundation.lazy.LazyItemScope.() -> Unit) { if (visible) { shown++; item(content = content) } }
        item { ScreenHeader(stringResource(R.string.settings_title), stringResource(R.string.settings_subtitle)) }
        item {
            androidx.compose.material3.OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.settings_search)) },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { query = "" }) { androidx.compose.material3.Icon(Icons.Rounded.Close, androidx.compose.ui.res.stringResource(android.R.string.cancel)) } },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            )
        }

        mark("reliability battery background keep alive restart موثوقية بطارية خلفية")
        row {
            SettingRow(
                title = stringResource(R.string.reliability),
                subtitle = stringResource(R.string.reliability_sub),
                icon = Icons.Rounded.Security,
                onClick = onReliability,
                trailing = { ChevronIcon() },
            )
        }
        mark("notification notifications panel إشعارات copy share remind swipe tap history group fold stripe toolbar bottom quick replies keep open one line compact rules hide pin highlight نسخ مشاركة تذكير سحب سجل تجميع ردود سريعة قواعد إخفاء تثبيت")
        row {
            SettingRow(
                title = stringResource(R.string.notif_title),
                subtitle = stringResource(R.string.notif_row_sub),
                icon = Icons.Rounded.Notifications,
                pos = GroupPos.SINGLE,
                onClick = onNotifications,
                trailing = { ChevronIcon() },
            )
        }
        mark("templates quick setups one hand dex minimal قوالب إعدادات جاهزة يد واحدة")
        row {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.tpl_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.tpl_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        com.appname.onehand.core.model.SetupTemplate.ONE_HAND to R.string.tpl_one_hand,
                        com.appname.onehand.core.model.SetupTemplate.DEX to R.string.tpl_dex,
                        com.appname.onehand.core.model.SetupTemplate.MINIMAL to R.string.tpl_minimal,
                    ).forEach { (t, label) ->
                        TonalPill(stringResource(label), onClick = {
                            viewModel.edit { com.appname.onehand.core.model.SetupTemplates.apply(it, t) }
                            android.widget.Toast.makeText(ctx, ctx.getString(R.string.tpl_applied), android.widget.Toast.LENGTH_SHORT).show()
                        })
                    }
                }
            }
        }
        mark("diagnostics logs report تشخيص سجل")
        row { Spacer(Modifier.height(8.dp)) }
        row {
            SettingRow(
                title = stringResource(R.string.diag_title),
                subtitle = stringResource(R.string.diag_row_sub),
                icon = Icons.Rounded.Security,
                pos = GroupPos.SINGLE,
                onClick = onDiagnostics,
                trailing = { ChevronIcon() },
            )
        }
        mark("games fullscreen lock landscape pause excluded apps ألعاب ملء الشاشة إيقاف تطبيقات مستثناة")
        row { Spacer(Modifier.height(8.dp)) }
        mark("backup export import restore reset about tutorial نسخ احتياطي استيراد تصدير إعادة ضبط حول")
        row {
            ExpandableCard(
                title = stringResource(R.string.where_works, appName),
                subtitle = stringResource(R.string.where_works_sub),
                icon = Icons.Rounded.SportsEsports,
            ) {
                InlineSwitch(stringResource(R.string.pause_games), settings.pauseInGames) { v -> viewModel.edit { it.copy(pauseInGames = v) } }
                InlineSwitch(stringResource(R.string.pause_fullscreen), settings.pauseInFullscreen) { v -> viewModel.edit { it.copy(pauseInFullscreen = v) } }
                InlineSwitch(stringResource(R.string.pause_lock), settings.pauseOnLockScreen) { v -> viewModel.edit { it.copy(pauseOnLockScreen = v) } }
                InlineSwitch(stringResource(R.string.pause_landscape), settings.pauseInLandscape) { v -> viewModel.edit { it.copy(pauseInLandscape = v) } }
                InlineSwitch(stringResource(R.string.pause_selected), settings.pauseInExcludedApps) { v -> viewModel.edit { it.copy(pauseInExcludedApps = v) } }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        context.resources.getQuantityString(R.plurals.excluded_count, settings.excludedApps.size, settings.excludedApps.size),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TonalPill(stringResource(R.string.excluded_apps), onClick = onExcludedApps)
                }
            }
        }
        mark("shortcut home screen launcher اختصار الشاشة الرئيسية")
        row { Spacer(Modifier.height(8.dp)) }
        row {
            SettingRow(
                title = stringResource(R.string.shortcut_title),
                subtitle = stringResource(R.string.shortcut_sub),
                icon = Icons.Rounded.Info,
                onClick = { pinShowPieShortcut(context) },
                trailing = { TonalPill(stringResource(R.string.shortcut_add), onClick = { pinShowPieShortcut(context) }) },
            )
        }
        mark("tile quick settings add بلاطة الإعدادات السريعة")
        row { Spacer(Modifier.height(8.dp)) }
        row {
            GroupCard(GroupPos.SINGLE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.tile_title, appName), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.tile_sub, appName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TonalPill(stringResource(R.string.add_tile), onClick = { requestTile(context, appName) })
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.tile_explain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        mark("display spacing density text size font compact tablet عرض كثافة حجم الخط مضغوط")
        row { SectionHeader(stringResource(R.string.section_display)) }
        row {
            GroupCard(GroupPos.FIRST) {
                Text(stringResource(R.string.ui_spacing), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.ui_spacing_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.ui_auto), stringResource(R.string.ui_comfortable), stringResource(R.string.ui_compact)),
                    settings.uiDensity.ordinal,
                    { i -> viewModel.edit { it.copy(uiDensity = com.appname.onehand.core.model.UiDensity.entries[i]) } },
                )
            }
        }
        row {
            SliderRow(
                title = stringResource(R.string.ui_text_size), valueLabel = "${settings.uiTextScalePercent}%",
                value = settings.uiTextScalePercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(uiTextScalePercent = (v / 5f).roundToInt() * 5) } },
                range = 80f..130f, pos = GroupPos.LAST,
            )
        }

        mark("theme color colour palette dark light mode material مظهر ألوان داكن فاتح")
        row { SectionHeader(stringResource(R.string.section_app_theme)) }
        row {
            GroupCard(GroupPos.FIRST) {
                Text(stringResource(R.string.mode), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.mode_light), stringResource(R.string.mode_dark), stringResource(R.string.mode_system), stringResource(R.string.mode_schedule)),
                    settings.themeMode.ordinal,
                    { i -> viewModel.edit { it.copy(themeMode = ThemeMode.entries[i]) } },
                )
                if (settings.themeMode == ThemeMode.SCHEDULE) {
                    fun clock(m: Int) = "%02d:%02d".format(m / 60, m % 60)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.schedule_from, clock(settings.darkFromMinutes)), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Slider(
                        settings.darkFromMinutes.toFloat(),
                        { v -> viewModel.edit { it.copy(darkFromMinutes = (v / 15f).toInt() * 15) } },
                        valueRange = 0f..1425f,
                    )
                    Text(stringResource(R.string.schedule_to, clock(settings.darkToMinutes)), style = MaterialTheme.typography.bodyMedium)
                    androidx.compose.material3.Slider(
                        settings.darkToMinutes.toFloat(),
                        { v -> viewModel.edit { it.copy(darkToMinutes = (v / 15f).toInt() * 15) } },
                        valueRange = 0f..1425f,
                    )
                }
            }
        }
        row {
            val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            SwitchRow(
                title = stringResource(R.string.dynamic),
                subtitle = stringResource(if (supported) R.string.dynamic_sub else R.string.dynamic_unsupported),
                checked = settings.dynamicColor && supported,
                onCheckedChange = { v -> viewModel.edit { it.copy(dynamicColor = v) } },
                pos = GroupPos.MIDDLE,
                enabled = supported,
            )
        }
        row {
            GroupCard(GroupPos.LAST) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.app_theme), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(stringResource(paletteNameRes(settings.appPalette)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(Palettes.presets) { p ->
                        val (a, b) = Palettes.swatch(p, settings.customPaletteColor)
                        ColorSwatch(
                            color = a, second = b,
                            selected = settings.appPalette == p,
                            onClick = { viewModel.edit { it.copy(appPalette = p, dynamicColor = false) } },
                            contentDescription = stringResource(paletteNameRes(p)),
                        )
                    }
                    item {
                        DashedCircleButton(
                            onClick = { pickCustom = true },
                            contentDescription = stringResource(UiR.string.custom_color),
                            fill = if (settings.appPalette == AppPalette.CUSTOM) Color(settings.customPaletteColor) else null,
                        )
                    }
                }
            }
        }

        mark("size sizes scale حجم أحجام")
        row { SectionHeader(stringResource(R.string.section_sizes)) }
        row {
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.size_unit), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.size_dp), stringResource(R.string.size_percent)),
                    settings.sizeUnit.ordinal,
                    { i ->
                        val (w, h) = displaySizePx(context)
                        val density = context.resources.displayMetrics.density
                        viewModel.edit { SizeConversion.convert(it, SizeUnit.entries[i], w, h, density) }
                    },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(if (settings.sizeUnit == SizeUnit.DP) R.string.size_dp_sub else R.string.size_percent_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        mark("feel haptic vibration sound hold delay speed اهتزاز صوت تأخير")
        row { SectionHeader(stringResource(R.string.section_feel)) }
        row {
            SwitchRow(
                title = stringResource(R.string.haptics),
                subtitle = stringResource(R.string.haptics_sub),
                checked = settings.haptics,
                onCheckedChange = { v -> viewModel.edit { it.copy(haptics = v) } },
                pos = GroupPos.FIRST,
            )
        }
        row {
            GroupCard(GroupPos.MIDDLE) {
                Text(stringResource(R.string.strength), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                SegmentedPills(
                    listOf(stringResource(R.string.strength_light), stringResource(R.string.strength_medium), stringResource(R.string.strength_strong)),
                    settings.hapticStrength.ordinal,
                    { i ->
                        val s = HapticStrength.entries[i]
                        viewModel.edit { it.copy(hapticStrength = s) }
                        deps.feedback().preview(s)
                    },
                )
            }
        }
        row {
            SwitchRow(
                title = stringResource(R.string.flick),
                subtitle = stringResource(R.string.flick_sub),
                checked = settings.flickToSelect,
                onCheckedChange = { v -> viewModel.edit { it.copy(flickToSelect = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        row {
            SliderRow(
                title = stringResource(R.string.hold_delay),
                valueLabel = stringResource(R.string.ms, settings.holdDelayMs),
                value = settings.holdDelayMs.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(holdDelayMs = ((v / 50f).roundToInt() * 50)) } },
                range = 200f..1500f,
                steps = 25,
                pos = GroupPos.LAST,
            )
        }

        mark("screens displays external dex floating windows نوافذ عائمة شاشات خارجية")
        row { SectionHeader(stringResource(R.string.section_screens)) }
        row {
            val st by viewModel.status.collectAsStateWithLifecycle()
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.panels_on), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                com.appname.onehand.core.ui.components.SegmentedPills(
                    listOf(stringResource(R.string.panels_active), stringResource(R.string.panels_phone), stringResource(R.string.panels_external)),
                    settings.panelDisplay.ordinal,
                    { i -> viewModel.edit { it.copy(panelDisplay = com.appname.onehand.core.model.PanelDisplay.entries[i]) } },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.panels_on_sub) + " " + stringResource(if (st.externalDisplays > 0) R.string.screens_connected else R.string.screens_none),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        mark("mouse pad touchpad keyboard cursor opacity transparency scroll gestures input snippets text shortcuts profiles ماوس لوحة لمس كيبورد لوحة مفاتيح شفافية مؤشر اختصارات نصية")
        row {
            SwitchRow(
                title = stringResource(R.string.floating_windows), subtitle = stringResource(R.string.floating_windows_sub),
                checked = settings.floatingWindows, onCheckedChange = { v -> viewModel.edit { it.copy(floatingWindows = v) } },
                pos = GroupPos.FIRST,
            )
        }
        row {
            SwitchRow(
                title = stringResource(R.string.pins_on_lock), subtitle = stringResource(R.string.pins_on_lock_sub),
                checked = settings.pinsOnLockScreen, onCheckedChange = { v -> viewModel.edit { it.copy(pinsOnLockScreen = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        row {
            SwitchRow(
                title = stringResource(R.string.floating_lock), subtitle = stringResource(R.string.floating_lock_sub),
                checked = settings.closeFloatingOnLock, onCheckedChange = { v -> viewModel.edit { it.copy(closeFloatingOnLock = v) } },
                pos = GroupPos.LAST,
            )
        }
        row {
            SwitchRow(
                title = stringResource(R.string.snip_elements), subtitle = stringResource(R.string.snip_elements_sub),
                checked = settings.snipShowElements, onCheckedChange = { v -> viewModel.edit { it.copy(snipShowElements = v) } },
                pos = GroupPos.SINGLE,
            )
        }
        row {
            GroupCard(GroupPos.SINGLE) {
                Text(stringResource(R.string.ocr_language), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                com.appname.onehand.core.ui.components.SegmentedPills(
                    listOf(stringResource(R.string.ocr_both), stringResource(R.string.ocr_arabic), stringResource(R.string.ocr_english)),
                    settings.ocrLanguage.ordinal,
                    { i -> viewModel.edit { it.copy(ocrLanguage = com.appname.onehand.core.model.OcrLanguage.entries[i]) } },
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.ocr_language_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        row { SectionHeader(stringResource(R.string.screens_title)) }
        row {
            val st by viewModel.status.collectAsStateWithLifecycle()
            val keys = (st.displayKeys + settings.screenTweaks.keys).distinct()
            GroupCard(GroupPos.SINGLE) {
                ScreensPreview(settings, (st.displayKeys + settings.screenTweaks.keys + settings.screenProfiles.flatMap { it.screens }).distinct())
                Spacer(Modifier.height(10.dp))
                ScreenProfilesCard(settings, (st.displayKeys + settings.screenTweaks.keys).distinct()) { f -> viewModel.edit(f) }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.screens_sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                keys.forEach { key ->
                    val t = settings.screenTweaks[key] ?: com.appname.onehand.core.model.ScreenTweaks()
                    fun set(f: (com.appname.onehand.core.model.ScreenTweaks) -> com.appname.onehand.core.model.ScreenTweaks) =
                        viewModel.edit { s -> s.copy(screenTweaks = s.screenTweaks + (key to f(s.screenTweaks[key] ?: com.appname.onehand.core.model.ScreenTweaks()))) }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.screens_key, key.replace('x', '×')), style = MaterialTheme.typography.titleSmall)
                    LabeledSlider(stringResource(R.string.screens_pie), "${t.pieSizePercent}%", t.pieSizePercent.toFloat(), { v -> set { it.copy(pieSizePercent = v.toInt()) } }, 40f..200f)
                    LabeledSlider(stringResource(R.string.screens_list), "${t.listSizePercent}%", t.listSizePercent.toFloat(), { v -> set { it.copy(listSizePercent = v.toInt()) } }, 40f..200f)
                    LabeledSlider(stringResource(R.string.screens_recents), "${t.recentsSizePercent}%", t.recentsSizePercent.toFloat(), { v -> set { it.copy(recentsSizePercent = v.toInt()) } }, 40f..200f)
                    LabeledSlider(
                        stringResource(R.string.screens_recents_count),
                        if (t.recentsCount == 0) stringResource(R.string.screens_same) else "${t.recentsCount}",
                        t.recentsCount.toFloat(), { v -> set { it.copy(recentsCount = v.toInt()) } }, 0f..20f,
                    )
                    TextButton(onClick = { viewModel.edit { s -> s.copy(screenTweaks = s.screenTweaks - key) } }) { Text(stringResource(R.string.screens_reset)) }
                }
            }
        }
        row { SectionHeader(stringResource(R.string.section_mouse)) }
        row {
            SliderRow(
                title = stringResource(R.string.mouse_speed),
                valueLabel = "${settings.mouseSpeedPercent}%",
                value = settings.mouseSpeedPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(mouseSpeedPercent = (v / 5f).roundToInt() * 5) } },
                range = 40f..300f,
                pos = GroupPos.FIRST,
            )
        }
        row {
            SliderRow(
                title = stringResource(R.string.mouse_scroll_speed),
                valueLabel = "${settings.mouseScrollPercent}%",
                value = settings.mouseScrollPercent.toFloat(),
                onValueChange = { v -> viewModel.edit { it.copy(mouseScrollPercent = (v / 5f).roundToInt() * 5) } },
                range = 40f..300f,
                pos = GroupPos.MIDDLE,
            )
        }
        row {
            SwitchRow(
                title = stringResource(R.string.mouse_natural),
                subtitle = stringResource(R.string.mouse_natural_sub),
                checked = settings.mouseNaturalScroll,
                onCheckedChange = { v -> viewModel.edit { it.copy(mouseNaturalScroll = v) } },
                pos = GroupPos.MIDDLE,
            )
        }
        row {
            GroupCard(GroupPos.MIDDLE) {
                SizeSlider(stringResource(R.string.mouse_pad_width), settings.mousePadWidthDp, settings.sizeUnit, 200..420, { v -> viewModel.edit { it.copy(mousePadWidthDp = v) } })
                SizeSlider(stringResource(R.string.mouse_pad_height), settings.mousePadHeightDp, settings.sizeUnit, 120..300, { v -> viewModel.edit { it.copy(mousePadHeightDp = v) } })
                SizeSlider(stringResource(R.string.mouse_cursor_size), settings.mouseCursorSizeDp, settings.sizeUnit, 16..48, { v -> viewModel.edit { it.copy(mouseCursorSizeDp = v) } })
            }
        }
        row {
            GroupCard(GroupPos.MIDDLE) {
                SliderRow(
                    title = stringResource(R.string.keyboard_size), valueLabel = "${settings.keyboardScalePercent}%",
                    value = settings.keyboardScalePercent.toFloat(),
                    onValueChange = { v -> viewModel.edit { it.copy(keyboardScalePercent = (v / 5f).roundToInt() * 5) } },
                    range = 60f..140f,
                )
            }
        }
        row {
            SettingRow(
                title = stringResource(R.string.keyboard_try),
                subtitle = stringResource(R.string.keyboard_try_sub),
                pos = GroupPos.MIDDLE,
                trailing = { TonalPill(stringResource(R.string.mouse_open), onClick = { com.appname.onehand.core.data.ServiceStatus.send(com.appname.onehand.core.data.ServiceStatus.Command.TOGGLE_KEYBOARD) }) },
            )
        }
        row {
            SettingRow(
                title = stringResource(R.string.mouse_try),
                subtitle = stringResource(R.string.mouse_try_sub),
                pos = GroupPos.LAST,
                trailing = { TonalPill(stringResource(R.string.mouse_open), onClick = { com.appname.onehand.core.data.ServiceStatus.send(com.appname.onehand.core.data.ServiceStatus.Command.TOGGLE_MOUSE_PAD) }) },
            )
        }
        row {
            SettingRow(
                title = stringResource(R.string.input_title), subtitle = stringResource(R.string.input_entry_sub),
                icon = Icons.Rounded.Tune, pos = GroupPos.SINGLE, onClick = onInput, trailing = { ChevronIcon() },
            )
        }
        row {
            Text(
                stringResource(R.string.mouse_how),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }

        row { SectionHeader(appName) }
        row {
            ExpandableCard(
                title = stringResource(R.string.backup),
                subtitle = stringResource(R.string.backup_sub),
                pos = GroupPos.FIRST,
                icon = Icons.Rounded.Backup,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalPill(stringResource(R.string.export), onClick = { exportLauncher.launch("app-settings.json") })
                    TonalPill(stringResource(R.string.import_), onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) })
                    val shareCtx = androidx.compose.ui.platform.LocalContext.current
                    TonalPill(stringResource(R.string.backup_share), onClick = {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, viewModel.settingsJson())
                        }
                        shareCtx.startActivity(android.content.Intent.createChooser(send, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    })
                }
                Spacer(Modifier.height(12.dp))
                val autoFolder by viewModel.autoBackupFolder.collectAsStateWithLifecycle()
                val autoOk by viewModel.autoBackupOk.collectAsStateWithLifecycle()
                Text(stringResource(R.string.auto_backup), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (autoFolder == null) stringResource(R.string.auto_backup_off)
                    else stringResource(R.string.auto_backup_on) + when (autoOk) { true -> " · " + stringResource(R.string.auto_backup_saved); false -> " · " + stringResource(R.string.auto_backup_failed); null -> "" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalPill(stringResource(R.string.auto_backup_choose), onClick = { folderLauncher.launch(null) })
                    if (autoFolder != null) {
                        TonalPill(stringResource(R.string.auto_backup_restore), onClick = { viewModel.restoreFromFolder() })
                        TonalPill(stringResource(R.string.auto_backup_stop), onClick = { viewModel.setAutoBackupFolder(null) })
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.auto_backup_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        row {
            SettingRow(
                title = stringResource(R.string.reset_all),
                subtitle = stringResource(R.string.reset_all_sub),
                icon = Icons.Rounded.Info,
                pos = GroupPos.MIDDLE,
                onClick = { confirmReset = true },
            )
        }
        row {
            SettingRow(
                title = stringResource(R.string.tutorial_row),
                subtitle = stringResource(R.string.tutorial_row_sub),
                icon = Icons.Rounded.Code,
                pos = GroupPos.MIDDLE,
                onClick = onTutorial,
                trailing = { ChevronIcon() },
            )
        }
        row {
            SettingRow(
                title = stringResource(R.string.about_row, appName, versionName(context)),
                subtitle = stringResource(R.string.about_row_sub),
                icon = Icons.Rounded.Info,
                pos = GroupPos.LAST,
                onClick = onAbout,
                trailing = { ChevronIcon() },
            )
        }
        visible = true
        if (words.isNotEmpty() && shown == 0) item {
            Text(stringResource(R.string.settings_search_none), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        row { Spacer(Modifier.padding(bottom = 16.dp)) }
    }

    if (pickCustom) {
        ColorPickerDialog(
            initial = settings.customPaletteColor,
            onDismiss = { pickCustom = false },
            onPick = { argb ->
                viewModel.edit { it.copy(customPaletteColor = argb, appPalette = AppPalette.CUSTOM, dynamicColor = false) }
                pickCustom = false
            },
        )
    }
}

@Composable
private fun InlineSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = checked, role = Role.Switch, onClick = { onChange(!checked) }),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        com.appname.onehand.core.ui.components.AppSwitch(checked = checked, onCheckedChange = null)
    }
}

fun versionName(context: android.content.Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull() ?: ""

/** Asks the launcher to pin a "Show pie" shortcut to the home screen. */
private fun pinShowPieShortcut(context: android.content.Context) {
    val manager = context.getSystemService(android.content.pm.ShortcutManager::class.java)
    if (manager == null || !manager.isRequestPinShortcutSupported) {
        Toast.makeText(context, context.getString(R.string.shortcut_unsupported), Toast.LENGTH_LONG).show()
        return
    }
    val info = android.content.pm.ShortcutInfo.Builder(context, "pin_show_pie")
        .setShortLabel(context.getString(R.string.shortcut_label))
        .setLongLabel(context.getString(R.string.shortcut_label))
        .setIcon(Icon.createWithResource(context, context.applicationInfo.icon))
        .setIntent(
            android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setClassName(context.packageName, "com.appname.onehand.ShowPieActivity"),
        )
        .build()
    manager.requestPinShortcut(info, null)
}

@android.annotation.SuppressLint("DiscouragedApi")
private fun tileIconRes(context: android.content.Context): Int =
    context.resources.getIdentifier("ic_tile", "drawable", context.packageName).takeIf { it != 0 }
        ?: context.applicationInfo.icon

private fun requestTile(context: android.content.Context, appName: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val sbm = context.getSystemService(StatusBarManager::class.java)
        sbm?.requestAddTileService(
            ComponentName(context.packageName, TILE_SERVICE),
            appName,
            Icon.createWithResource(context, tileIconRes(context)),
            context.mainExecutor,
        ) { }
    } else {
        Toast.makeText(context, context.getString(R.string.tile_manual), Toast.LENGTH_LONG).show()
    }
}
