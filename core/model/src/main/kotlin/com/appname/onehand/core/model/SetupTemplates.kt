package com.appname.onehand.core.model

/** Ready-made groups of settings, applied in one tap. They only touch the settings they name. */
enum class SetupTemplate { ONE_HAND, DEX, MINIMAL }

object SetupTemplates {
    fun apply(s: AppSettings, t: SetupTemplate): AppSettings = when (t) {
        SetupTemplate.ONE_HAND -> s.copy(
            keyboardMode = KbMode.COMPACT, floatingWindows = false,
            notificationPrefs = s.notificationPrefs.copy(toolbarBottom = true, toolsInMenu = true, keepOpen = false, dockSide = false),
        )
        SetupTemplate.DEX -> s.copy(
            keyboardMode = KbMode.FULL, floatingWindows = true,
            notificationPrefs = s.notificationPrefs.copy(keepOpen = true, dockSide = true, toolbarBottom = false),
        )
        SetupTemplate.MINIMAL -> s.copy(
            notificationPrefs = s.notificationPrefs.copy(ultraCompact = true, appStripe = false, showAvatars = false, groupByApp = true),
        )
    }
}
