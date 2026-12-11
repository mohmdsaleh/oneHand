package com.appname.onehand.core.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tiny on-device log for crashes and service recovery events, shown on the Reliability screen.
 * Never leaves the device.
 */
object AppLog {
    private const val MAX_LINES = 200
    private var file: File? = null
    private val _entries = MutableStateFlow<List<String>>(emptyList())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.filesDir, "reliability.log")
        file = f
        _entries.value = runCatching { if (f.exists()) f.readLines().takeLast(MAX_LINES) else emptyList() }
            .getOrDefault(emptyList())
    }

    @Synchronized
    fun log(tag: String, message: String) {
        val line = "${format.format(Date())}  [$tag] $message"
        val next = (_entries.value + line).takeLast(MAX_LINES)
        _entries.value = next
        val f = file ?: return
        runCatching { f.writeText(next.joinToString("\n")) }
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        runCatching { file?.writeText("") }
    }
}
