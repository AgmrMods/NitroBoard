package com.nitroboard.keyboard.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftControllerTest {

    private fun ShiftController.type(letter: String, lang: KeyboardLanguage = KeyboardLanguage.TR): String {
        val out = if (isUpper) letter.uppercase(lang.locale) else letter
        onLetterCommitted()
        return out
    }

    @Test fun lowercase_typing_stays_lowercase() {
        val c = ShiftController()
        assertEquals("abc", c.type("a") + c.type("b") + c.type("c"))
        assertEquals(ShiftState.OFF, c.state)
    }

    @Test fun shift_gives_exactly_one_uppercase_then_returns_to_lowercase() {
        val c = ShiftController()
        c.onShiftTap(1000)
        assertEquals(ShiftState.ON, c.state)
        assertEquals("Ab", c.type("a") + c.type("b"))
        assertEquals(ShiftState.OFF, c.state)
    }

    @Test fun second_shift_tap_cancels_uppercase() {
        val c = ShiftController()
        c.onShiftTap(1000)
        c.onShiftTap(2000)               // yavaş ikinci dokunuş: küçük harfe dön
        assertEquals(ShiftState.OFF, c.state)
        assertEquals("a", c.type("a"))
    }

    @Test fun caps_lock_by_long_press_on_and_off() {
        val c = ShiftController()
        c.onCapsLock()
        assertEquals(ShiftState.CAPS, c.state)
        assertEquals("ABC", c.type("a") + c.type("b") + c.type("c"))
        assertEquals(ShiftState.CAPS, c.state)          // harf yazmak Caps Lock'u bozmaz
        c.onCapsLock()
        assertEquals(ShiftState.OFF, c.state)
        assertEquals("a", c.type("a"))
    }

    @Test fun caps_lock_by_quick_double_tap_and_one_tap_turns_it_off() {
        val c = ShiftController()
        c.onShiftTap(1000)
        c.onShiftTap(1200)
        assertEquals(ShiftState.CAPS, c.state)
        c.onShiftTap(5000)
        assertEquals(ShiftState.OFF, c.state)
    }

    @Test fun autocap_does_not_override_manual_shift_off() {
        val c = ShiftController()
        c.reset()
        c.onAutoCapitalize(true)                         // cümle başı
        assertEquals(ShiftState.ON, c.state)
        c.onShiftTap(1000)                               // kullanıcı kapattı
        assertEquals(ShiftState.OFF, c.state)
        c.onAutoCapitalize(true)                         // Backspace / Space sonrası
        c.onAutoCapitalize(true)
        assertEquals(ShiftState.OFF, c.state)            // geri açılmamalı
    }

    @Test fun autocap_resumes_after_a_letter_is_typed() {
        val c = ShiftController()
        c.onShiftTap(1000)
        c.onShiftTap(3000)                               // manuel KAPALI
        c.type("a")
        c.onAutoCapitalize(true)                         // yeni cümle
        assertEquals(ShiftState.ON, c.state)
    }

    @Test fun autocap_never_touches_caps_lock() {
        val c = ShiftController()
        c.onCapsLock()
        c.onAutoCapitalize(false)
        assertEquals(ShiftState.CAPS, c.state)
    }

    @Test fun backspace_autocap_cannot_leave_shift_stuck_on() {
        val c = ShiftController()
        c.onAutoCapitalize(true)                         // boş alan: ON
        c.onShiftTap(1000)                               // kullanıcı OFF yaptı
        repeat(20) { c.onAutoCapitalize(true) }          // Backspace basılı tutuluyor
        assertFalse(c.isUpper)
    }

    @Test fun reset_on_new_field_clears_everything() {
        val c = ShiftController()
        c.onCapsLock()
        c.reset()
        assertEquals(ShiftState.OFF, c.state)
        c.onAutoCapitalize(false)
        assertEquals(ShiftState.OFF, c.state)
    }

    @Test fun turkish_case_conversion() {
        val tr = KeyboardLanguage.TR.locale
        assertEquals("İ", "i".uppercase(tr))
        assertEquals("I", "ı".uppercase(tr))
        assertEquals("ŞĞÜÖÇ", "şğüöç".uppercase(tr))
        assertEquals("İSTANBUL", "istanbul".uppercase(tr))
    }

    @Test fun english_case_conversion_keeps_dotless_rules() {
        val en = KeyboardLanguage.EN.locale
        assertEquals("I", "i".uppercase(en))
        assertEquals("I", "ı".uppercase(en))
    }

    @Test fun turkish_letters_typed_with_shift() {
        val c = ShiftController()
        c.onShiftTap(1000)
        assertEquals("İ", c.type("i"))
        c.onShiftTap(2000)
        assertEquals("I", c.type("ı"))
        assertTrue(!c.isUpper)
    }
}
