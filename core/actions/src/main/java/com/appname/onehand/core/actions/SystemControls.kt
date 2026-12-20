package com.appname.onehand.core.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.appname.onehand.core.model.SliderTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** Thin wrapper over the system APIs used by actions and the arc sliders. */
@Singleton
class SystemControls @Inject constructor(
    @ApplicationContext private val context: Context,
    private val shell: ShizukuShell,
) {
    private val audio: AudioManager = context.getSystemService(AudioManager::class.java)
    private val camera: CameraManager? = context.getSystemService(CameraManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private companion object {
        const val FONT_MIN = 0.85f
        const val FONT_MAX = 1.3f
        const val NIGHT_MIN = 2596
        const val NIGHT_MAX = 4082
    }

    @Volatile
    var torchOn: Boolean = false
        private set

    private var torchCameraId: String? = null

    init {
        runCatching {
            camera?.let { cm ->
                torchCameraId = cm.cameraIdList.firstOrNull { id ->
                    cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                }
                cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == torchCameraId) torchOn = enabled
                    }
                }, Handler(Looper.getMainLooper()))
            }
        }
    }

    val hasTorch: Boolean get() = torchCameraId != null

    fun toggleTorch(): Boolean {
        val id = torchCameraId ?: return false
        return runCatching { camera?.setTorchMode(id, !torchOn); torchOn = !torchOn; true }.getOrDefault(false)
    }

    // ---- Brightness (0..1) ----
    fun canWriteSettings(): Boolean = Settings.System.canWrite(context)

    private fun isAdaptive(): Boolean =
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC

    /** The slider position. With adaptive brightness on, it is the adjustment on top of the automatic level (-1..1 mapped to 0..1). */
    fun brightness(): Float {
        val cr = context.contentResolver
        if (isAdaptive()) {
            val adj = Settings.System.getFloat(cr, "screen_auto_brightness_adj", 0f)
            return ((adj + 1f) / 2f).coerceIn(0f, 1f)
        }
        return (Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).coerceIn(0f, 1f)
    }

    /**
     * Sets the brightness without ever switching adaptive brightness off: in adaptive mode the slider moves the
     * automatic level up or down (like the slider in the system panel), otherwise it sets the fixed level.
     */
    fun setBrightness(value: Float): Boolean {
        if (!canWriteSettings()) return false
        return runCatching {
            val cr = context.contentResolver
            val v = value.coerceIn(0f, 1f)
            if (isAdaptive()) Settings.System.putFloat(cr, "screen_auto_brightness_adj", v * 2f - 1f)
            else Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, (v * 254 + 1).roundToInt())
            true
        }.getOrDefault(false)
    }

    // ---- Volumes (0..1) ----
    fun streamFor(target: SliderTarget): Int = when (target) {
        SliderTarget.MEDIA_VOLUME, SliderTarget.BRIGHTNESS -> AudioManager.STREAM_MUSIC
        SliderTarget.RING_VOLUME -> AudioManager.STREAM_RING
        SliderTarget.ALARM_VOLUME -> AudioManager.STREAM_ALARM
        SliderTarget.NOTIFICATION_VOLUME -> AudioManager.STREAM_NOTIFICATION
        SliderTarget.CALL_VOLUME -> AudioManager.STREAM_VOICE_CALL
        SliderTarget.NONE, SliderTarget.COLOR_TEMP, SliderTarget.FONT_SCALE -> AudioManager.STREAM_MUSIC
    }

    fun volume(stream: Int): Float {
        val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        return audio.getStreamVolume(stream) / max.toFloat()
    }

    fun setVolume(stream: Int, value: Float, showUi: Boolean = false): Boolean = runCatching {
        val max = audio.getStreamMaxVolume(stream)
        audio.setStreamVolume(stream, (value.coerceIn(0f, 1f) * max).roundToInt(), if (showUi) AudioManager.FLAG_SHOW_UI else 0)
        true
    }.getOrDefault(false)

    fun readSlider(target: SliderTarget): Float = when (target) {
        SliderTarget.NONE -> 0f
        SliderTarget.BRIGHTNESS -> brightness()
        SliderTarget.FONT_SCALE -> fontScaleValue()
        SliderTarget.COLOR_TEMP -> colorTempValue()
        else -> volume(streamFor(target))
    }

    fun writeSlider(target: SliderTarget, value: Float): Boolean = when (target) {
        SliderTarget.NONE -> false
        SliderTarget.BRIGHTNESS -> setBrightness(value)
        SliderTarget.FONT_SCALE -> setFontScaleValue(value)
        SliderTarget.COLOR_TEMP -> setColorTempValue(value)
        else -> setVolume(streamFor(target), value)
    }

    /** Switches one notification channel of [pkg] off (or all its channels when [channelId] is null) through Shizuku. */
    suspend fun silenceChannel(pkg: String, channelId: String?): Int {
        val uid = runCatching { context.packageManager.getApplicationInfo(pkg, 0).uid }.getOrDefault(if (pkg == "android") 1000 else -1)
        if (uid < 0) return -2
        return shell.setChannelImportance(0, pkg, uid, channelId)
    }

    suspend fun allowSensitiveNotifications(): Boolean = shell.allowSensitiveNotifications(context.packageName)

    // ---- Font size: the system font scale, 0.85 .. 1.3 (needs the "modify system settings" permission) ----
    fun fontScaleValue(): Float =
        ((Settings.System.getFloat(context.contentResolver, Settings.System.FONT_SCALE, 1f) - FONT_MIN) / (FONT_MAX - FONT_MIN)).coerceIn(0f, 1f)

    fun setFontScaleValue(value: Float): Boolean {
        if (!canWriteSettings()) return false
        // Snap to hundredths so dragging does not rewrite the setting for every pixel.
        val scale = ((FONT_MIN + value.coerceIn(0f, 1f) * (FONT_MAX - FONT_MIN)) * 20f).roundToInt() / 20f
        return runCatching { Settings.System.putFloat(context.contentResolver, Settings.System.FONT_SCALE, scale) }.getOrDefault(false)
    }

    // ---- Color temperature: the night-light setting. Writing it needs WRITE_SECURE_SETTINGS or Shizuku, and some makers use another setting. ----
    fun colorTempValue(): Float {
        val k = secureInt("night_display_color_temperature", NIGHT_MIN + (NIGHT_MAX - NIGHT_MIN) / 2)
        return ((NIGHT_MAX - k).toFloat() / (NIGHT_MAX - NIGHT_MIN)).coerceIn(0f, 1f)
    }

    /** 0 is cool, 1 is warm. The night light is switched on while the slider is above zero. */
    fun setColorTempValue(value: Float): Boolean {
        val v = value.coerceIn(0f, 1f)
        val kelvin = NIGHT_MAX - (v * (NIGHT_MAX - NIGHT_MIN)).roundToInt()
        if (!hasSecureSettings() && !shell.isGranted()) return false
        scope.launch {
            putSecureInt("night_display_color_temperature", kelvin)
            putSecureInt("night_display_activated", if (v > 0.02f) 1 else 0)
        }
        return true
    }

    /**
     * One press of the + or - button of a slider. Volumes move by whole steps (at least one),
     * brightness by [percent]. Returns the new value, or null when brightness isn't allowed yet.
     */
    fun stepSlider(target: SliderTarget, plus: Boolean, percent: Int): Float? {
        val sign = if (plus) 1 else -1
        if (target == SliderTarget.NONE) return 0f
        if (target == SliderTarget.COLOR_TEMP || target == SliderTarget.FONT_SCALE) return stepOther(target, sign, percent)
        if (target == SliderTarget.BRIGHTNESS) {
            if (!canWriteSettings()) return null
            val next = (brightness() + sign * percent / 100f).coerceIn(0f, 1f)
            setBrightness(next)
            return next
        }
        val stream = streamFor(target)
        val max = audio.getStreamMaxVolume(stream).coerceAtLeast(1)
        val delta = max(1, (max * percent / 100f).roundToInt())
        val step = (audio.getStreamVolume(stream) + sign * delta).coerceIn(0, max)
        runCatching { audio.setStreamVolume(stream, step, 0) }
        return step / max.toFloat()
    }

    /** The two sliders without a stream: moved in steps of [percent] of their range. */
    private fun stepOther(target: SliderTarget, sign: Int, percent: Int): Float? {
        val next = (readSlider(target) + sign * percent / 100f).coerceIn(0f, 1f)
        return if (writeSlider(target, next)) next else null
    }

    fun adjustVolume(direction: Int, stream: Int = AudioManager.STREAM_MUSIC) {
        audio.adjustStreamVolume(stream, direction, AudioManager.FLAG_SHOW_UI)
    }

    val audioManager: AudioManager get() = audio

    // ---- System settings ----
    fun systemInt(key: String, def: Int): Int = Settings.System.getInt(context.contentResolver, key, def)

    fun putSystemInt(key: String, value: Int): Boolean =
        canWriteSettings() && runCatching { Settings.System.putInt(context.contentResolver, key, value) }.getOrDefault(false)

    // ---- Secure settings: direct write with WRITE_SECURE_SETTINGS, else through Shizuku ----
    fun hasSecureSettings(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun secureInt(key: String, def: Int): Int = Settings.Secure.getInt(context.contentResolver, key, def)

    suspend fun putSecureInt(key: String, value: Int): Boolean {
        if (hasSecureSettings()) {
            val ok = runCatching { Settings.Secure.putInt(context.contentResolver, key, value) }.getOrDefault(false)
            if (ok) return true
        }
        return shell.exec("settings put secure $key $value").ok
    }

    fun globalInt(key: String, def: Int): Int = Settings.Global.getInt(context.contentResolver, key, def)
}
