package com.nitroboard.keyboard.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Titreşim sistemi. Titreşim motoru olmayan cihazlarda ([isSupported] = false)
 * tüm çağrılar sessizce hiçbir şey yapmaz; hata fırlatmaz.
 */
class HapticManager(context: Context) {

    private val vibrator: Vibrator? = resolveVibrator(context.applicationContext)

    /** Cihazda titreşim motoru var mı? Ayarlar ekranı buna göre anahtarı devre dışı bırakır. */
    val isSupported: Boolean = safe { vibrator?.hasVibrator() == true } ?: false

    private val hasAmplitudeControl: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            (safe { vibrator?.hasAmplitudeControl() == true } ?: false)

    /** Tuşa basış darbesi. */
    fun tick(level: HapticLevel) {
        pulse(if (hasAmplitudeControl) level.durationMs else level.fallbackMs, level.amplitude)
    }

    /** Uzun basış (Caps Lock, alternatif karakterler) için biraz daha uzun darbe. */
    fun longPress(level: HapticLevel) {
        val base = if (hasAmplitudeControl) level.durationMs else level.fallbackMs
        pulse(base * 2, level.amplitude)
    }

    private fun pulse(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!isSupported) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = if (hasAmplitudeControl) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
                v.vibrate(VibrationEffect.createOneShot(durationMs, amp))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (e: Exception) {
            // SecurityException / IllegalStateException gibi durumlarda sessizce devam et.
        }
    }

    private inline fun <T> safe(block: () -> T): T? = try {
        block()
    } catch (e: Exception) {
        null
    }

    private companion object {
        fun resolveVibrator(context: Context): Vibrator? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                    ?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            null
        }
    }
}
