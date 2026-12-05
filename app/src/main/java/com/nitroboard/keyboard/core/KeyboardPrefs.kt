package com.nitroboard.keyboard.core

import android.content.Context
import android.content.SharedPreferences
import android.app.ActivityManager
import com.nitroboard.keyboard.keyboard.KeyboardLanguage
import com.nitroboard.keyboard.rgb.RgbEffect
import com.nitroboard.keyboard.rgb.RgbSettings
import com.nitroboard.keyboard.rgb.RgbThemes

/**
 * Klavye tercihleri: seçili dil ve Aşama 3 Etkileşim Ayarları.
 * ThemeManager ile aynı SharedPreferences dosyasını kullanır.
 */
class KeyboardPrefs(context: Context) {

    private val lowRam: Boolean = try {
        (context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)
            ?.isLowRamDevice == true
    } catch (e: Exception) {
        false
    }

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var language: KeyboardLanguage
        get() = KeyboardLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null))
        set(value) {
            prefs.edit().putString(KEY_LANGUAGE, value.code).apply()
        }

    // ---------- Etkileşim ayarları ----------

    var keyAnimations: Boolean
        get() = prefs.getBoolean(KEY_ANIMATIONS, true)
        set(value) = putBoolean(KEY_ANIMATIONS, value)

    var touchEffects: Boolean
        get() = prefs.getBoolean(KEY_TOUCH_FX, true)
        set(value) = putBoolean(KEY_TOUCH_FX, value)

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        set(value) = putBoolean(KEY_SOUND, value)

    /** 0..100 */
    var volume: Int
        get() = prefs.getInt(KEY_VOLUME, InteractionSettings.DEFAULT_VOLUME).coerceIn(0, 100)
        set(value) {
            prefs.edit().putInt(KEY_VOLUME, value.coerceIn(0, 100)).apply()
        }

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC, true)
        set(value) = putBoolean(KEY_HAPTIC, value)

    var hapticLevel: HapticLevel
        get() = HapticLevel.fromPref(prefs.getInt(KEY_HAPTIC_LEVEL, HapticLevel.MEDIUM.prefValue))
        set(value) {
            prefs.edit().putInt(KEY_HAPTIC_LEVEL, value.prefValue).apply()
        }

    /** Tüm etkileşim ayarlarının anlık görüntüsü. */
    val interaction: InteractionSettings
        get() = InteractionSettings(
            keyAnimations = keyAnimations,
            touchEffects = touchEffects,
            sound = soundEnabled,
            volume = volume,
            haptic = hapticEnabled,
            hapticLevel = hapticLevel
        )

    // ---------- RGB ayarları (Aşama 4) ----------

    var rgbEnabled: Boolean
        get() = prefs.getBoolean(KEY_RGB_ENABLED, true)
        set(value) = putBoolean(KEY_RGB_ENABLED, value)

    /** Hazır tema kimliği veya [RgbThemes.CUSTOM_ID]. */
    var rgbThemeId: String
        get() = prefs.getString(KEY_RGB_THEME, null) ?: RgbThemes.NITRO_RED.id
        set(value) {
            prefs.edit().putString(KEY_RGB_THEME, value).apply()
        }

    var rgbEffect: RgbEffect
        get() = RgbEffect.fromPref(prefs.getInt(KEY_RGB_EFFECT, RgbEffect.PRESS_WAVE.prefValue))
        set(value) {
            prefs.edit().putInt(KEY_RGB_EFFECT, value.prefValue).apply()
        }

    var rgbCustomColor: Int
        get() = prefs.getInt(KEY_RGB_CUSTOM, RgbSettings.DEFAULT_CUSTOM) or 0xFF000000L.toInt()
        set(value) {
            prefs.edit().putInt(KEY_RGB_CUSTOM, value or 0xFF000000L.toInt()).apply()
        }

    /** 1..100 */
    var rgbSpeed: Int
        get() = prefs.getInt(KEY_RGB_SPEED, RgbSettings.DEFAULT_SPEED).coerceIn(1, 100)
        set(value) {
            prefs.edit().putInt(KEY_RGB_SPEED, value.coerceIn(1, 100)).apply()
        }

    /** 10..100 */
    var rgbBrightness: Int
        get() = prefs.getInt(KEY_RGB_BRIGHTNESS, 100).coerceIn(RgbSettings.MIN_BRIGHTNESS, 100)
        set(value) {
            prefs.edit().putInt(KEY_RGB_BRIGHTNESS, value.coerceIn(RgbSettings.MIN_BRIGHTNESS, 100)).apply()
        }

    var rgbPressWave: Boolean
        get() = prefs.getBoolean(KEY_RGB_WAVE, false)
        set(value) = putBoolean(KEY_RGB_WAVE, value)

    /** Seçilmediyse düşük RAM'li cihazlarda varsayılan olarak açık gelir. */
    var rgbPerformance: Boolean
        get() = prefs.getBoolean(KEY_RGB_PERF, lowRam)
        set(value) = putBoolean(KEY_RGB_PERF, value)

    val rgb: RgbSettings
        get() = RgbSettings(
            enabled = rgbEnabled,
            themeId = rgbThemeId,
            effect = rgbEffect,
            customColor = rgbCustomColor,
            speed = rgbSpeed,
            brightness = rgbBrightness,
            pressWave = rgbPressWave,
            performanceMode = rgbPerformance
        )

    /** RGB ayarı değişince (ana uygulamadan) klavye canlı alır. Dönen nesne [unregister] edilene dek saklanmalı. */
    fun observeRgb(
        onChange: (RgbSettings) -> Unit
    ): SharedPreferences.OnSharedPreferenceChangeListener {
        var last = rgb
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in RGB_KEYS) {
                val now = rgb
                if (now != last) {
                    last = now
                    onChange(now)
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    /**
     * Etkileşim ayarları değişince (ana uygulamadan) çağrılır; klavye ayarı canlı alır.
     * SharedPreferences dinleyicileri zayıf tutar: dönen nesneyi sahibi saklamalı ve
     * işi bitince [unregister] çağırmalıdır.
     */
    fun observeInteraction(
        onChange: (InteractionSettings) -> Unit
    ): SharedPreferences.OnSharedPreferenceChangeListener {
        var last = interaction
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in INTERACTION_KEYS) {
                val now = interaction
                if (now != last) {
                    last = now
                    onChange(now)
                }
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return listener
    }

    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    private companion object {
        const val PREFS_NAME = "nitroboard_prefs"
        const val KEY_LANGUAGE = "language"

        const val KEY_ANIMATIONS = "fx_key_animations"
        const val KEY_TOUCH_FX = "fx_touch_effects"
        const val KEY_SOUND = "fx_sound"
        const val KEY_VOLUME = "fx_volume"
        const val KEY_HAPTIC = "fx_haptic"
        const val KEY_HAPTIC_LEVEL = "fx_haptic_level"

        const val KEY_RGB_ENABLED = "rgb_enabled"
        const val KEY_RGB_THEME = "rgb_theme"
        const val KEY_RGB_EFFECT = "rgb_effect"
        const val KEY_RGB_CUSTOM = "rgb_custom_color"
        const val KEY_RGB_SPEED = "rgb_speed"
        const val KEY_RGB_BRIGHTNESS = "rgb_brightness"
        const val KEY_RGB_WAVE = "rgb_wave"
        const val KEY_RGB_PERF = "rgb_performance"

        val RGB_KEYS = setOf(
            KEY_RGB_ENABLED, KEY_RGB_THEME, KEY_RGB_EFFECT, KEY_RGB_CUSTOM,
            KEY_RGB_SPEED, KEY_RGB_BRIGHTNESS, KEY_RGB_WAVE, KEY_RGB_PERF
        )

        val INTERACTION_KEYS = setOf(
            KEY_ANIMATIONS, KEY_TOUCH_FX, KEY_SOUND, KEY_VOLUME, KEY_HAPTIC, KEY_HAPTIC_LEVEL
        )
    }
}
