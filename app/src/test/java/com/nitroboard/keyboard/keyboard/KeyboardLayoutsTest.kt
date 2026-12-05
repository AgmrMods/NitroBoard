package com.nitroboard.keyboard.keyboard

import com.nitroboard.keyboard.core.soundKindFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tüm düzenlerde (katman × dil × geniş/dar) HER tuşu tek tek dolaşır. */
class KeyboardLayoutsTest {

    private fun allLayouts(): List<Triple<String, KeyboardLanguage, List<List<KeyModel>>>> {
        val out = ArrayList<Triple<String, KeyboardLanguage, List<List<KeyModel>>>>()
        for (layer in KeyboardLayer.values()) for (lang in KeyboardLanguage.values()) for (wide in listOf(false, true)) {
            out.add(Triple("$layer/$lang/wide=$wide", lang, KeyboardLayouts.rows(layer, lang, wide)))
        }
        return out
    }

    @Test fun every_key_is_well_formed_and_has_feedback() {
        var checked = 0
        for ((name, _, rows) in allLayouts()) {
            assertEquals("$name: 5 rows", 5, rows.size)
            for (row in rows) for (key in row) {
                assertTrue("$name: weight of '${key.label}'", key.weight > 0f)
                if (key.type == KeyType.SPACER) continue          // dokunulamaz
                soundKindFor(key.type)                              // her tuşun sesi var
                if (key.type == KeyType.CHARACTER) {
                    assertTrue("$name: empty output for '${key.label}'", key.output.isNotEmpty())
                    assertEquals("$name: single glyph", 1, key.label.codePointCount(0, key.label.length))
                }
                checked++
            }
        }
        assertTrue("walked a meaningful number of keys", checked > 500)
    }

    @Test fun letter_pages_keep_shift_backspace_enter_and_space() {
        for (lang in KeyboardLanguage.values()) for (wide in listOf(false, true)) {
            val keys = KeyboardLayouts.rows(KeyboardLayer.LETTERS, lang, wide).flatten()
            fun count(t: KeyType) = keys.count { it.type == t }
            assertEquals("$lang shift", 1, count(KeyType.SHIFT))
            assertEquals("$lang delete", 1, count(KeyType.DELETE))
            assertEquals("$lang enter", 1, count(KeyType.ENTER))
            assertEquals("$lang space", 1, count(KeyType.SPACE))
            assertEquals("$lang language key", 1, count(KeyType.LANGUAGE))
        }
    }

    @Test fun symbol_pages_keep_backspace_enter_and_space_but_no_shift() {
        for (layer in listOf(KeyboardLayer.SYMBOLS, KeyboardLayer.SYMBOLS_ALT)) {
            val keys = KeyboardLayouts.rows(layer, KeyboardLanguage.TR).flatten()
            assertEquals(1, keys.count { it.type == KeyType.DELETE })
            assertEquals(1, keys.count { it.type == KeyType.ENTER })
            assertEquals(1, keys.count { it.type == KeyType.SPACE })
            assertFalse(keys.any { it.type == KeyType.SHIFT })
        }
    }

    @Test fun turkish_page_still_has_special_letters() {
        val letters = KeyboardLayouts.rows(KeyboardLayer.LETTERS, KeyboardLanguage.TR).flatten()
            .filter { it.type == KeyType.CHARACTER }.joinToString("") { it.label }
        for (c in "ığüşiöç") assertTrue("missing $c", letters.contains(c))
    }
}
