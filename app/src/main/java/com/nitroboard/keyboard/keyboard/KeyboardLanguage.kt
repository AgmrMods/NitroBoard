package com.nitroboard.keyboard.keyboard

import java.util.Locale

/** Desteklenen klavye dilleri. Yeni dil eklemek: buraya bir satır + KeyboardLayouts'a düzen. */
enum class KeyboardLanguage(val code: String, val locale: Locale) {
    TR("TR", TURKISH_LOCALE),
    EN("EN", Locale.ENGLISH);

    /** Dil değiştirme tuşuna basınca sıradaki dil. */
    fun next(): KeyboardLanguage {
        val all = values()
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromCode(code: String?): KeyboardLanguage = values().firstOrNull { it.code == code } ?: TR
    }
}
