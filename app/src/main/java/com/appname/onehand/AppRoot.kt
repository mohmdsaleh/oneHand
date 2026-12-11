package com.appname.onehand

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.appname.onehand.core.ui.R
import com.appname.onehand.core.ui.components.LocalOverlayHost
import com.appname.onehand.core.ui.components.OverlayHostState
import com.appname.onehand.core.ui.components.OverlayLayer
import com.appname.onehand.feature.handle.HandleScreen
import com.appname.onehand.feature.home.HomeScreen
import com.appname.onehand.feature.home.PracticeScreen
import com.appname.onehand.feature.look.LookScreen
import com.appname.onehand.feature.onboarding.OnboardingScreen
import com.appname.onehand.feature.rings.RingButtonsScreen
import com.appname.onehand.feature.rings.RingEditorScreen
import com.appname.onehand.feature.rings.RingsScreen
import com.appname.onehand.feature.settings.AboutScreen
import com.appname.onehand.feature.settings.DiagnosticsScreen
import com.appname.onehand.feature.settings.NotificationExcludedScreen
import com.appname.onehand.feature.settings.NotificationRulesScreen
import com.appname.onehand.feature.settings.InputExtrasScreen
import com.appname.onehand.feature.settings.InputProfileAppsScreen
import com.appname.onehand.feature.settings.InputProfilesScreen
import com.appname.onehand.feature.settings.KeyShortcutsScreen
import com.appname.onehand.feature.settings.SnippetsScreen
import com.appname.onehand.feature.settings.NotificationShareTargetScreen
import com.appname.onehand.feature.settings.NotificationSettingsScreen
import com.appname.onehand.feature.settings.IntentTutorialScreen
import com.appname.onehand.feature.settings.ExcludedAppsScreen
import com.appname.onehand.feature.settings.ReliabilityScreen
import com.appname.onehand.feature.settings.SettingsScreen
import com.appname.onehand.feature.slices.SlicesScreen

object Routes {
    const val HOME = "home"
    const val SLICES = "slices"
    const val LOOK = "look"
    const val HANDLE = "handle"
    const val SETTINGS = "settings"
    const val RINGS = "rings"
    const val RING_BUTTONS = "ring_buttons"
    const val RING_EDIT = "ring_edit/{id}"
    const val RELIABILITY = "reliability"
    const val EXCLUDED = "excluded"
    const val ABOUT = "about"
    const val DIAGNOSTICS = "diagnostics"
    const val NOTIFICATIONS = "notification_settings"
    const val NOTIF_EXCLUDED = "notification_excluded"
    const val NOTIF_SHARE = "notification_share_target"
    const val NOTIF_RULES = "notification_rules"
    const val INPUT = "input_extras"
    const val PROFILES = "input_profiles"
    const val PROFILE_APPS = "input_profile_apps/{id}"
    const val SHORTCUTS = "key_shortcuts"
    const val SNIPPETS = "text_snippets"
    const val TUTORIAL = "tutorial"
    const val PRACTICE = "practice"
    const val ONBOARDING = "onboarding"

    fun ringEdit(id: String) = "ring_edit/$id"
}

enum class TopLevel(val route: String, val labelRes: Int, val icon: ImageVector) {
    HOME(Routes.HOME, R.string.nav_home, Icons.Rounded.Home),
    SLICES(Routes.SLICES, R.string.nav_slices, Icons.Rounded.DonutLarge),
    LOOK(Routes.LOOK, R.string.nav_look, Icons.Rounded.Brush),
    HANDLE(Routes.HANDLE, R.string.nav_handle, Icons.Rounded.DragHandle),
    SETTINGS(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings),
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** NavigationRail on wide screens and landscape, bottom NavigationBar on compact phones. */
@Composable
fun AppRoot(onboardingDone: Boolean) {
    val nav = rememberNavController()
    // Decided once: finishing onboarding navigates instead of rebuilding the graph.
    val startDestination = remember { if (onboardingDone) Routes.HOME else Routes.ONBOARDING }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val isTopLevel = TopLevel.entries.any { it.route == route }
    val layoutType = if (isTopLevel) {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
    } else {
        NavigationSuiteType.None
    }

    val overlayHost = remember { OverlayHostState() }
    CompositionLocalProvider(LocalOverlayHost provides overlayHost) {
    Box(Modifier.fillMaxSize()) {
    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            TopLevel.entries.forEach { dest ->
                item(
                    selected = route == dest.route,
                    onClick = { nav.navigateTopLevel(dest.route) },
                    icon = { Icon(dest.icon, contentDescription = null) },
                    label = { Text(stringResource(dest.labelRes)) },
                )
            }
        },
    ) {
        val insets = if (isTopLevel) {
            WindowInsets.statusBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        } else {
            WindowInsets.statusBars.union(WindowInsets.navigationBars).union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
            NavHost(
                navController = nav,
                startDestination = startDestination,
            ) {
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(onFinished = {
                        nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                    })
                }
                composable(Routes.HOME) {
                    HomeScreen(
                        onOpenSlices = { nav.navigateTopLevel(Routes.SLICES) },
                        onOpenRings = { nav.navigate(Routes.RINGS) },
                        onOpenHandle = { nav.navigateTopLevel(Routes.HANDLE) },
                        onPractice = { nav.navigate(Routes.PRACTICE) },
                    )
                }
                composable(Routes.PRACTICE) { PracticeScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.SLICES) { SlicesScreen(onOpenRings = { nav.navigate(Routes.RINGS) }) }
                composable(Routes.RINGS) {
                    RingsScreen(
                        onBack = { nav.popBackStack() },
                        onEditButtons = { nav.navigate(Routes.RING_BUTTONS) },
                        onEditRing = { nav.navigate(Routes.ringEdit(it)) },
                    )
                }
                composable(Routes.RING_BUTTONS) { RingButtonsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.RING_EDIT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { e ->
                    RingEditorScreen(ringId = e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
                }
                composable(Routes.LOOK) { LookScreen() }
                composable(Routes.HANDLE) { HandleScreen() }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onReliability = { nav.navigate(Routes.RELIABILITY) },
                        onExcludedApps = { nav.navigate(Routes.EXCLUDED) },
                        onAbout = { nav.navigate(Routes.ABOUT) },
                        onDiagnostics = { nav.navigate(Routes.DIAGNOSTICS) },
                        onNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
                        onTutorial = { nav.navigate(Routes.TUTORIAL) },
                        onInput = { nav.navigate(Routes.INPUT) },
                    )
                }
                composable(Routes.INPUT) {
                    InputExtrasScreen(
                        onBack = { nav.popBackStack() },
                        onProfiles = { nav.navigate(Routes.PROFILES) },
                        onShortcuts = { nav.navigate(Routes.SHORTCUTS) },
                        onSnippets = { nav.navigate(Routes.SNIPPETS) },
                    )
                }
                composable(Routes.PROFILES) { InputProfilesScreen(onBack = { nav.popBackStack() }, onApps = { nav.navigate("input_profile_apps/$it") }) }
                composable(Routes.PROFILE_APPS) { entry ->
                    InputProfileAppsScreen(entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
                }
                composable(Routes.SNIPPETS) { SnippetsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.SHORTCUTS) { KeyShortcutsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.RELIABILITY) { ReliabilityScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.EXCLUDED) { ExcludedAppsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.TUTORIAL) { IntentTutorialScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.NOTIFICATIONS) {
                    NotificationSettingsScreen(
                        onBack = { nav.popBackStack() },
                        onExcluded = { nav.navigate(Routes.NOTIF_EXCLUDED) },
                        onShareTarget = { nav.navigate(Routes.NOTIF_SHARE) },
                        onRules = { nav.navigate(Routes.NOTIF_RULES) },
                    )
                }
                composable(Routes.NOTIF_SHARE) { NotificationShareTargetScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.NOTIF_RULES) { NotificationRulesScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.NOTIF_EXCLUDED) { NotificationExcludedScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
            }
        }
    }
    OverlayLayer(overlayHost)
    }
    }
}
