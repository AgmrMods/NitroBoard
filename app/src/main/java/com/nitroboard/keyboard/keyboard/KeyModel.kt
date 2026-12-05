package com.nitroboard.keyboard.keyboard

import java.util.Locale

val TURKISH_LOCALE: Locale = Locale.forLanguageTag("tr-TR")

enum class KeyType {
    CHARACTER, SHIFT, DELETE, SPACE, ENTER, SYMBOLS, LETTERS, SWITCH_IME,

    /** Aşama 2: TR ↔ EN dil değiştirme tuşu. */
    LANGUAGE,

    /** Aşama 2: sembol sayfası 1 ↔ 2 geçişi. */
    SYMBOLS_PAGE,

    /** Aşama 2: Satırı hizalamak için boş, dokunulamayan boşluk. */
    SPACER,

    /** Shift'e uzun basış: Caps Lock aç/kapat (düzende tuş olarak yer almaz, görünümden gelir). */
    CAPS_LOCK
}

enum class KeyboardLayer { LETTERS, SYMBOLS, SYMBOLS_ALT }

enum class ShiftState { OFF, ON, CAPS }

/**
 * Tek bir tuşun tanımı.
 * @param label ekranda görünen yazı
 * @param weight satırdaki göreli genişlik
 * @param output karakter tuşlarında yazılacak metin
 * @param alts uzun basınca açılan alternatif karakterler (her karakter bir seçenek)
 */
data class KeyModel(
    val label: String,
    val type: KeyType = KeyType.CHARACTER,
    val weight: Float = 1f,
    val output: String = label,
    val alts: String = ""
)
