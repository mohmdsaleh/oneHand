package com.appname.onehand.core.actions

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.appname.onehand.core.data.SettingsRepository
import com.appname.onehand.core.model.HapticStrength
import com.appname.onehand.core.model.SoundMode
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Haptic ticks (3 strengths) and optional sounds while crossing slices. */
@Singleton
class Feedback @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private var pool: SoundPool? = null
    private var softId = 0
    private var clickId = 0
    private var customId = 0
    private var customUri: String? = null

    /** Crossing into a new slice or button. */
    fun tick() {
        val s = settings.settings.value
        if (s.haptics) vibrate(s.hapticStrength, strong = false)
        playSound()
    }

    /** The hold action took over: always a notch stronger. */
    fun hold() {
        val s = settings.settings.value
        if (s.haptics) vibrate(s.hapticStrength, strong = true)
    }

    fun preview(strength: HapticStrength) = vibrate(strength, strong = false)

    private fun vibrate(strength: HapticStrength, strong: Boolean) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val level = if (strong) (strength.ordinal + 1).coerceAtMost(2) else strength.ordinal
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (level) {
                0 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                1 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
            }
        } else {
            when (level) {
                0 -> VibrationEffect.createOneShot(8, 70)
                1 -> VibrationEffect.createOneShot(14, 150)
                else -> VibrationEffect.createOneShot(24, 255)
            }
        }
        runCatching { v.vibrate(effect) }
    }

    private fun ensurePool(): SoundPool {
        pool?.let { return it }
        val p = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        softId = p.load(context, R.raw.soft_tick, 1)
        clickId = p.load(context, R.raw.click, 1)
        pool = p
        return p
    }

    fun playSound(mode: SoundMode? = null) {
        val s = settings.settings.value
        val m = mode ?: s.soundMode
        if (m == SoundMode.OFF) return
        val p = ensurePool()
        val id = when (m) {
            SoundMode.SOFT_TICK -> softId
            SoundMode.CLICK -> clickId
            SoundMode.CUSTOM -> loadCustom(p, s.customSoundUri)
            SoundMode.OFF -> 0
        }
        if (id == 0) return
        val vol = s.soundVolume / 100f
        p.play(id, vol, vol, 1, 0, 1f)
    }

    private fun loadCustom(p: SoundPool, uri: String?): Int {
        if (uri == null) return softId
        if (uri == customUri && customId != 0) return customId
        customUri = uri
        customId = runCatching {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { p.load(it, 1) } ?: 0
        }.getOrDefault(0)
        return if (customId == 0) softId else customId
    }
}
