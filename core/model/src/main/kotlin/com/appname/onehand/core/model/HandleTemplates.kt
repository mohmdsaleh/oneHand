package com.appname.onehand.core.model

/** Ready-made handles: one tap adds a handle with everything set, and the rings it needs. */
enum class HandleTemplate { VOLUME, RECENTS, GRID, NESTED }

object HandleTemplates {
    /** A handle, blank except for what the template sets, and the new rings it points to. */
    data class Result(val handle: HandleConfig, val rings: List<RingConfig>)

    private val blankPie = PieProfile(
        slices = emptyList(), rings = emptyList(), ringButtons = emptyList(),
        outerRingEnabled = false, slidersEnabled = false,
        topSlider = SliderTarget.NONE, bottomSlider = SliderTarget.NONE,
    )

    private fun act(id: String) = ActionRef.action(id)

    fun build(t: HandleTemplate, handleId: String, name: String, edge: Edge, positionPercent: Int, newId: () -> String): Result {
        val base = HandleConfig(id = handleId, name = name, edge = edge, positionPercent = positionPercent, profile = blankPie, swipeOpens = true)
        return when (t) {
            HandleTemplate.VOLUME -> Result(base.copy(swipeAction = act(ActionIds.QUICK_VOLUME)), emptyList())
            HandleTemplate.RECENTS -> Result(base.copy(swipeAction = ActionRef.ring(BuiltinRings.RECENT_ID)), emptyList())
            HandleTemplate.GRID -> {
                val ring = RingConfig(
                    id = newId(), name = "$name grid", look = RingLook.GRID, gridLabels = true,
                    items = listOf(
                        act(ActionIds.GRID_W_BRIGHTNESS), act(ActionIds.GRID_W_VOLUME),
                        act(ActionIds.HOME), act(ActionIds.BACK), act(ActionIds.RECENTS), act(ActionIds.SCREENSHOT),
                        act(ActionIds.NOTIFICATIONS), act(ActionIds.QUICK_SETTINGS), act(ActionIds.LOCK_SCREEN), act(ActionIds.POWER_MENU),
                    ),
                )
                Result(base.copy(swipeAction = ActionRef.ring(ring.id)), listOf(ring))
            }
            HandleTemplate.NESTED -> {
                val inner = RingConfig(
                    id = newId(), name = "$name inner",
                    items = listOf(act(ActionIds.HOME), act(ActionIds.BACK), act(ActionIds.RECENTS), act(ActionIds.SCREENSHOT), act(ActionIds.LOCK_SCREEN)),
                )
                val outer = RingConfig(
                    id = newId(), name = "$name outer",
                    items = listOf(ActionRef.ring(inner.id), act(ActionIds.NOTIFICATIONS), act(ActionIds.QUICK_SETTINGS), act(ActionIds.VOLUME_PANEL)),
                )
                Result(base.copy(swipeAction = ActionRef.ring(outer.id)), listOf(inner, outer))
            }
        }
    }
}
