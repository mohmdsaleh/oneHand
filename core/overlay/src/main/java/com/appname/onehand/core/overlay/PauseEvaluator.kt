package com.appname.onehand.core.overlay

import com.appname.onehand.core.model.AppSettings

/** Everything that can pause the handles, evaluated whenever something changes. */
data class PauseInputs(
    val foregroundPackage: String? = null,
    val foregroundIsGame: Boolean = false,
    val fullscreen: Boolean = false,
    val keyguardLocked: Boolean = false,
    val landscape: Boolean = false,
    val suppressed: Boolean = false,
    val isLauncher: Boolean = false,
)

object PauseEvaluator {
    /** @return null when the handles should be active, else a short reason for the status screen. */
    fun reason(s: AppSettings, i: PauseInputs): String? = when {
        s.paused -> "Paused"
        i.suppressed -> "Practice mode"
        s.handles.none { it.enabled } -> "No handle on"
        s.pauseOnLockScreen && i.keyguardLocked -> "Lock screen"
        s.pauseInLandscape && i.landscape -> "Landscape"
        s.pauseInExcludedApps && i.foregroundPackage != null && i.foregroundPackage in s.excludedApps -> "Excluded app"
        s.pauseInGames && i.foregroundIsGame -> "Game"
        s.pauseInFullscreen && i.fullscreen && !i.isLauncher -> "Full screen"
        else -> null
    }
}
