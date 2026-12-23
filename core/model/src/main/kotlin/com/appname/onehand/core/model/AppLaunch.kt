package com.appname.onehand.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val launchJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
data class AppTarget(val packageName: String, val activity: String? = null, val label: String = "")

@Serializable
enum class WindowSize { SMALL, MEDIUM, LARGE }

@Serializable
enum class WindowPlace { TOP, CENTER, BOTTOM }

/** An app opened as a small window over what is on screen. */
@Serializable
data class AppWindowSpec(val app: AppTarget, val size: WindowSize = WindowSize.MEDIUM, val place: WindowPlace = WindowPlace.BOTTOM) {
    fun toJson(): String = launchJson.encodeToString(serializer(), this)

    /** Left, top, right, bottom of the window on a screen of [width] by [height] pixels. */
    fun bounds(width: Int, height: Int): IntArray {
        val (wide, tall) = when (size) {
            WindowSize.SMALL -> 0.6f to 0.4f
            WindowSize.MEDIUM -> 0.8f to 0.55f
            WindowSize.LARGE -> 0.94f to 0.74f
        }
        val w = (width * wide).toInt()
        val h = (height * tall).toInt()
        val left = (width - w) / 2
        val top = when (place) {
            WindowPlace.TOP -> height * 7 / 100
            WindowPlace.CENTER -> (height - h) / 2
            WindowPlace.BOTTOM -> height - h - height * 6 / 100
        }
        return intArrayOf(left, top, left + w, top + h)
    }

    companion object {
        fun fromJson(raw: String?): AppWindowSpec? =
            raw?.let { runCatching { launchJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}

/** Two apps opened together in split screen. */
@Serializable
data class AppPairSpec(val first: AppTarget, val second: AppTarget) {
    fun toJson(): String = launchJson.encodeToString(serializer(), this)

    companion object {
        fun fromJson(raw: String?): AppPairSpec? =
            raw?.let { runCatching { launchJson.decodeFromString(serializer(), it) }.getOrNull() }
    }
}
