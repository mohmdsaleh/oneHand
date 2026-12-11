package com.appname.onehand.core.actions

import com.appname.onehand.core.model.ActionRef
import com.appname.onehand.core.model.AppSettings
import com.appname.onehand.core.model.flatten

/** One thing in the user's setup that can't work as it is. */
data class DiagnosticIssue(
    /** Where it is used, for example "Right handle · slice 3". */
    val where: String,
    val ref: ActionRef,
    val missing: List<Requirement>,
    val unsupported: Boolean,
)

/**
 * Finds the actions in every handle's pie, its handle gestures and its rings that can't run right now
 * because a permission is missing or the Android version is too old. Pure: the caller says what each
 * action needs.
 */
object Diagnostics {
    fun issues(
        settings: AppSettings,
        state: PermissionChecker.State,
        requirementsOf: (ActionRef) -> List<Requirement>,
        supported: (ActionRef) -> Boolean,
    ): List<DiagnosticIssue> {
        val found = LinkedHashMap<String, DiagnosticIssue>()
        fun check(where: String, ref: ActionRef) {
            ref.flatten().forEach { leaf ->
                val missing = state.missing(requirementsOf(leaf))
                val unsupportedHere = !supported(leaf)
                if ((missing.isNotEmpty() || unsupportedHere) && found.size < 100) {
                    found.getOrPut(leaf.key + "@" + where) { DiagnosticIssue(where, leaf, missing, unsupportedHere) }
                }
            }
        }
        settings.normalized().handles.forEach { h ->
            h.profile.slices.forEachIndexed { i, s ->
                check("${h.name} · slice ${i + 1}", s.tap)
                check("${h.name} · slice ${i + 1} (hold)", s.hold)
            }
            h.profile.ringButtons.forEachIndexed { i, r -> check("${h.name} · ring button ${i + 1}", r) }
            h.profile.rings.forEach { ring -> ring.items.forEachIndexed { i, r -> check("${h.name} · ring ${ring.name} · ${i + 1}", r) } }
            check("${h.name} · tap", h.gestures.tap)
            check("${h.name} · double tap", h.gestures.doubleTap)
            check("${h.name} · long press", h.gestures.longPress)
            check("${h.name} · swipe up", h.gestures.swipeUp)
            check("${h.name} · swipe down", h.gestures.swipeDown)
        }
        return found.values.toList()
    }

    /** Requirements missing anywhere in [issues], most common first, for the "fix these first" list. */
    fun missingOverall(issues: List<DiagnosticIssue>): List<Requirement> =
        issues.flatMap { it.missing }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
}
