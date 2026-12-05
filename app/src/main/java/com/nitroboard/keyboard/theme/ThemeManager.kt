package com.nitroboard.keyboard.theme

import android.content.Context

/** Seçili temayı SharedPreferences'ta saklar. Ana uygulama ve IME servisi aynı süreçte çalışır. */
class ThemeManager(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun current(): KeyboardTheme = NitroThemes.byId(prefs.getString(KEY_THEME_ID, null))

    fun select(themeId: String) {
        prefs.edit().putString(KEY_THEME_ID, themeId).apply()
    }

    private companion object {
        const val PREFS_NAME = "nitroboard_prefs"
        const val KEY_THEME_ID = "theme_id"
    }
}
