package com.nitroboard.keyboard.core

import com.nitroboard.keyboard.keyboard.KeyType

/**
 * Titreşim yoğunluğu seçenekleri. Android'e bağımlı değildir (birim testle doğrulanır).
 *
 * @param amplitude 1..255; genlik kontrolü olan cihazlarda kullanılır.
 * @param durationMs genlik kontrolü olan cihazlardaki darbe süresi.
 * @param fallbackMs genlik kontrolü OLMAYAN cihazlarda yoğunluk yalnızca süreyle ayarlanır.
 */
enum class HapticLevel(
    val prefValue: Int,
    val durationMs: Long,
    val amplitude: Int,
    val fallbackMs: Long
) {
    LIGHT(0, 10L, 70, 10L),
    MEDIUM(1, 16L, 140, 20L),
    STRONG(2, 26L, 255, 35L);

    companion object {
        fun fromPref(value: Int): HapticLevel =
            values().firstOrNull { it.prefValue == value } ?: MEDIUM
    }
}

/** Hangi tuş hangi ses örneğini çalar. */
enum class SoundKind { CLICK, SPACE, SPECIAL }

/** Her tuş tipi için bir ses türü. `when` kapsamlı olduğundan yeni tuş tipi eklenince derleme uyarır. */
fun soundKindFor(type: KeyType): SoundKind = when (type) {
    KeyType.CHARACTER -> SoundKind.CLICK
    KeyType.SPACE -> SoundKind.SPACE
    KeyType.SHIFT,
    KeyType.DELETE,
    KeyType.ENTER,
    KeyType.SYMBOLS,
    KeyType.LETTERS,
    KeyType.SWITCH_IME,
    KeyType.LANGUAGE,
    KeyType.SYMBOLS_PAGE,
    KeyType.CAPS_LOCK,
    KeyType.SPACER -> SoundKind.SPECIAL
}

/**
 * Etkileşim Ayarları'nın değişmez anlık görüntüsü. Tuşa basış sırasında disk okunmaz;
 * klavye bu nesneyi bellekte tutar, ayar değişince yenisi atanır.
 */
data class InteractionSettings(
    val keyAnimations: Boolean = true,
    val touchEffects: Boolean = true,
    val sound: Boolean = true,
    /** 0..100 */
    val volume: Int = DEFAULT_VOLUME,
    val haptic: Boolean = true,
    val hapticLevel: HapticLevel = HapticLevel.MEDIUM
) {
    /** SoundPool kazancı (0..1). Kulağa doğrusal gelmesi için kareli eğri kullanılır. */
    val gain: Float get() = volumeToGain(volume)

    companion object {
        const val DEFAULT_VOLUME = 70

        fun volumeToGain(volume: Int): Float {
            val x = volume.coerceIn(0, 100) / 100f
            return x * x
        }
    }
}
