package com.nitroboard.keyboard.rgb

import com.nitroboard.keyboard.theme.KeyboardTheme

/** Hazır RGB teması: soldan sağa dizilen renk paleti. */
data class RgbTheme(val id: String, val name: String, val palette: List<Int>)

object RgbThemes {

    const val CUSTOM_ID = "custom"

    private fun c(v: Long): Int = v.toInt()

    val NITRO_RED = RgbTheme("nitro_red", "Nitro Red", listOf(c(0xFFFF1744), c(0xFFFF3D00), c(0xFFD50032)))
    val RAINBOW = RgbTheme(
        "rainbow", "Rainbow RGB",
        listOf(c(0xFFFF0000), c(0xFFFFEA00), c(0xFF00E676), c(0xFF00E5FF), c(0xFF2979FF), c(0xFFD500F9))
    )
    val ICE_BLUE = RgbTheme("ice_blue", "Ice Blue", listOf(c(0xFF80D8FF), c(0xFF00E5FF), c(0xFF2979FF)))
    val PURPLE_NIGHT = RgbTheme("purple_night", "Purple Night", listOf(c(0xFFE040FB), c(0xFFAA00FF), c(0xFF651FFF)))
    val TOXIC_GREEN = RgbTheme("toxic_green", "Toxic Green", listOf(c(0xFFC6FF00), c(0xFF76FF03), c(0xFF00E676)))
    val PURE_WHITE = RgbTheme("pure_white", "Pure White", listOf(c(0xFFFFFFFF), c(0xFFFFE6CC), c(0xFFCCE6FF)))

    val presets: List<RgbTheme> = listOf(NITRO_RED, RAINBOW, ICE_BLUE, PURPLE_NIGHT, TOXIC_GREEN, PURE_WHITE)

    /** Renk seçici için hazır renkler. */
    val swatches: IntArray = longArrayOf(
        0xFFFF1744, 0xFFFF6D00, 0xFFFFD600, 0xFF76FF03, 0xFF00E676, 0xFF1DE9B6,
        0xFF00E5FF, 0xFF2979FF, 0xFF651FFF, 0xFFD500F9, 0xFFFF4081, 0xFFFFFFFF
    ).map { it.toInt() }.toIntArray()

    fun byId(id: String?): RgbTheme? = presets.firstOrNull { it.id == id }

    /** Ayara karşılık gelen palet. Özel temada tek renk (düz) kullanılır. */
    fun paletteFor(s: RgbSettings): IntArray {
        if (s.themeId == CUSTOM_ID) return intArrayOf(opaque(s.customColor))
        return (byId(s.themeId) ?: NITRO_RED).palette.toIntArray()
    }

    fun primaryColor(s: RgbSettings): Int = paletteFor(s)[0]

    private fun opaque(color: Int): Int = color or 0xFF000000L.toInt()

    /**
     * RGB açıkken klavyenin temel görünümü: siyah zemin, koyu tuşlar. Kenarlığı (neon) RGB katmanı çizer;
     * bu yüzden tuşların kendi kenarlığı saydamdır. RGB kapalıysa tema olduğu gibi döner.
     *
     * Not: animasyonlu renk burada YOK; yalnızca sabit değerler. Aksi hâlde her karede klavye yeniden kurulurdu.
     */
    fun effectiveKeyboardTheme(base: KeyboardTheme, s: RgbSettings): KeyboardTheme {
        if (!s.enabled) return base
        val accent = primaryColor(s)
        return base.copy(
            background = 0xFF050505L.toInt(),
            keyNormal = 0xFF111114L.toInt(),
            keySpecial = 0xFF17171BL.toInt(),
            keyPressed = RgbMath.scale(accent, 0.30f),
            keyText = 0xFFFFFFFFL.toInt(),
            keyTextMuted = 0xFFA0A0A8L.toInt(),
            keyStroke = 0x00000000,
            accent = accent,
            accentText = RgbMath.onColor(accent)
        )
    }
}
