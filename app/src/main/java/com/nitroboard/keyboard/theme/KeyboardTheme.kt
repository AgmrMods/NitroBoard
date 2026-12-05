package com.nitroboard.keyboard.theme

/** Bir klavye temasının tüm renkleri. Yeni tema eklemek = [NitroThemes.all] listesine bir satır. */
data class KeyboardTheme(
    val id: String,
    val name: String,
    val background: Int,
    val keyNormal: Int,
    val keySpecial: Int,
    val keyPressed: Int,
    val keyText: Int,
    val keyTextMuted: Int,
    val keyStroke: Int,
    val accent: Int,
    val accentText: Int
)

object NitroThemes {

    val NITRO_RED = KeyboardTheme(
        id = "nitro_red",
        name = "Nitro Red",
        background = 0xFF050505.toInt(),
        keyNormal = 0xFF17171B.toInt(),
        keySpecial = 0xFF2A0F14.toInt(),
        keyPressed = 0xFF5A0A18.toInt(),
        keyText = 0xFFFFFFFF.toInt(),
        keyTextMuted = 0xFF9A9AA3.toInt(),
        keyStroke = 0x99FF1744.toInt(),
        accent = 0xFFFF1744.toInt(),
        accentText = 0xFFFFFFFF.toInt()
    )

    val BLOOD_MOON = KeyboardTheme(
        id = "blood_moon",
        name = "Blood Moon",
        background = 0xFF120004.toInt(),
        keyNormal = 0xFF2B0A10.toInt(),
        keySpecial = 0xFF45101B.toInt(),
        keyPressed = 0xFF7A1226.toInt(),
        keyText = 0xFFFFE9EC.toInt(),
        keyTextMuted = 0xFFC98A94.toInt(),
        keyStroke = 0x88FF3D3D.toInt(),
        accent = 0xFFFF3D3D.toInt(),
        accentText = 0xFFFFFFFF.toInt()
    )

    val CARBON = KeyboardTheme(
        id = "carbon",
        name = "Carbon",
        background = 0xFF0B0B0C.toInt(),
        keyNormal = 0xFF1F2023.toInt(),
        keySpecial = 0xFF2C2D32.toInt(),
        keyPressed = 0xFF3A3B41.toInt(),
        keyText = 0xFFEDEDED.toInt(),
        keyTextMuted = 0xFF8D8E96.toInt(),
        keyStroke = 0x22FFFFFF,
        accent = 0xFFE53935.toInt(),
        accentText = 0xFFFFFFFF.toInt()
    )

    val all: List<KeyboardTheme> = listOf(NITRO_RED, BLOOD_MOON, CARBON)

    val default: KeyboardTheme = NITRO_RED

    fun byId(id: String?): KeyboardTheme = all.firstOrNull { it.id == id } ?: default
}
