package com.nitroboard.keyboard.rgb

/**
 * RGB efektleri. [animated] = true olanlar sürekli kare üretir; diğerleri yalnızca bir kez çizilir
 * (Press Wave yalnızca bir tuşa basıldığında kısa süre kare üretir).
 */
enum class RgbEffect(val prefValue: Int, val title: String, val animated: Boolean) {
    RAINBOW(0, "Rainbow Animation", true),
    COLOR_CYCLE(1, "Color Cycle", true),
    BREATHING(2, "Breathing Effect", true),
    NEON_PULSE(3, "Neon Pulse", true),
    STATIC(4, "Static Color", false),
    PRESS_WAVE(5, "Işık Dalgası (tuşa basınca)", false);

    companion object {
        fun fromPref(value: Int): RgbEffect =
            values().firstOrNull { it.prefValue == value } ?: PRESS_WAVE
    }
}

/**
 * RGB Ayarları'nın değişmez anlık görüntüsü. Android'e bağımlı değildir (birim testle doğrulanır).
 * Klavye bu nesneyi bellekte tutar; ayar değişince yenisi atanır.
 */
data class RgbSettings(
    /** Ana anahtar. Kapalıyken klavye Aşama 3'teki klasik görünümüne döner ve hiçbir RGB döngüsü çalışmaz. */
    val enabled: Boolean = true,
    val themeId: String = RgbThemes.NITRO_RED.id,
    val effect: RgbEffect = RgbEffect.PRESS_WAVE,
    /** [RgbThemes.CUSTOM_ID] teması seçiliyken kullanılan opak ARGB renk. */
    val customColor: Int = DEFAULT_CUSTOM,
    /** 1..100 */
    val speed: Int = DEFAULT_SPEED,
    /** 10..100 */
    val brightness: Int = 100,
    /** Işık dalgası, Press Wave dışındaki efektlerin üzerine de eklenir. */
    val pressWave: Boolean = false,
    /** Düşük donanım modu: 15 kare/sn, dış parıltı yok. */
    val performanceMode: Boolean = false
) {
    val waveActive: Boolean get() = effect == RgbEffect.PRESS_WAVE || pressWave

    /** 0.1..1.0 çarpanı. */
    val brightnessFactor: Float get() = brightness.coerceIn(MIN_BRIGHTNESS, 100) / 100f

    companion object {
        const val DEFAULT_SPEED = 50
        const val MIN_BRIGHTNESS = 10
        val DEFAULT_CUSTOM: Int = 0xFF00E5FFL.toInt()
    }
}
