package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class GuideStep(val file: String, val caption: String = "")

/** A how-to made of numbered pictures, each with a few words. */
@Serializable
data class Guide(val title: String = "", val steps: List<GuideStep> = emptyList()) {
    val full: Boolean get() = steps.size >= MAX

    fun add(step: GuideStep): Guide = if (full) this else copy(steps = steps + step)

    fun remove(file: String): Guide = copy(steps = steps.filter { it.file != file })

    /** One place earlier (-1) or later (+1). */
    fun move(file: String, by: Int): Guide = copy(steps = Placement.step(steps, steps.indexOfFirst { it.file == file }, by))

    fun caption(file: String, words: String): Guide = copy(steps = steps.map { if (it.file == file) it.copy(caption = words) else it })

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val MAX = 40
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(raw: String?): Guide = raw?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: Guide()
    }
}
