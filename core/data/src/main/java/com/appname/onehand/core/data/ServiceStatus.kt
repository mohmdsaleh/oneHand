package com.appname.onehand.core.data

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Live status of the accessibility service, shared in-process between the service and the UI. */
object ServiceStatus {
    data class State(
        val running: Boolean = false,
        val startedAt: Long = 0L,
        val lastHeartbeat: Long = 0L,
        val handlesVisible: Boolean = false,
        val pauseReason: String? = null,
        val foregroundPackage: String? = null,
        val recoveries: Int = 0,
        /** Number of connected external displays the app can draw on. */
        val externalDisplays: Int = 0,
        /** "WIDTHxHEIGHT" of the phone screen and of each external display, phone first. */
        val displayKeys: List<String> = emptyList(),
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 8)
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    enum class Command { RESTART_OVERLAYS, SHOW_PIE, TOGGLE_MOUSE_PAD, TOGGLE_KEYBOARD, NEW_NOTE, NEW_NOTE_PASTE, SHOW_NOTIFICATIONS }

    /** A helper the settings ask the service to draw over the screen for one handle. */
    enum class BarToolMode { PREVIEW, EDIT, TRY }

    data class BarTool(val handleId: String, val mode: BarToolMode)

    private val _barTool = MutableStateFlow<BarTool?>(null)
    val barTool: StateFlow<BarTool?> = _barTool.asStateFlow()

    fun setBarTool(tool: BarTool?) {
        _barTool.value = tool
    }

    private val _suppressed = MutableStateFlow(false)

    /** True while the app's practice sandbox is open: the real handles step aside. */
    val suppressed: StateFlow<Boolean> = _suppressed.asStateFlow()

    fun setSuppressed(value: Boolean) {
        _suppressed.value = value
    }

    fun update(transform: (State) -> State) {
        _state.value = transform(_state.value)
    }

    fun send(command: Command) {
        _commands.tryEmit(command)
    }
}
