package com.nitroboard.keyboard.rgb

import com.nitroboard.keyboard.theme.NitroThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RgbSettingsTest {

    @Test fun six_effects_and_six_presets_as_specified() {
        assertEquals(6, RgbEffect.values().size)
        assertEquals(
            listOf("Nitro Red", "Rainbow RGB", "Ice Blue", "Purple Night", "Toxic Green", "Pure White"),
            RgbThemes.presets.map { it.name }
        )
        assertEquals(RgbThemes.presets.size, RgbThemes.presets.map { it.id }.toSet().size)
        RgbThemes.presets.forEach { t ->
            assertTrue(t.palette.isNotEmpty())
            t.palette.forEach { assertEquals("${t.name} opak olmalı", 0xFF, (it ushr 24) and 0xFF) }
            assertEquals(t, RgbThemes.byId(t.id))
        }
    }

    @Test fun effect_pref_round_trip_and_fallback() {
        RgbEffect.values().forEach { assertEquals(it, RgbEffect.fromPref(it.prefValue)) }
        assertEquals(RgbEffect.values().size, RgbEffect.values().map { it.prefValue }.toSet().size)
        assertEquals(RgbEffect.PRESS_WAVE, RgbEffect.fromPref(-1))
        assertEquals(RgbEffect.PRESS_WAVE, RgbEffect.fromPref(99))
    }

    @Test fun only_continuous_effects_are_animated() {
        assertTrue(RgbEffect.RAINBOW.animated && RgbEffect.COLOR_CYCLE.animated)
        assertTrue(RgbEffect.BREATHING.animated && RgbEffect.NEON_PULSE.animated)
        assertFalse(RgbEffect.STATIC.animated)
        assertFalse(RgbEffect.PRESS_WAVE.animated)
    }

    @Test fun wave_rules() {
        assertTrue(RgbSettings(effect = RgbEffect.PRESS_WAVE).waveActive)
        assertFalse(RgbSettings(effect = RgbEffect.STATIC, pressWave = false).waveActive)
        assertTrue(RgbSettings(effect = RgbEffect.RAINBOW, pressWave = true).waveActive)
    }

    @Test fun brightness_factor_is_clamped() {
        assertEquals(0.1f, RgbSettings(brightness = 0).brightnessFactor, 1e-6f)
        assertEquals(1f, RgbSettings(brightness = 500).brightnessFactor, 1e-6f)
        assertEquals(0.5f, RgbSettings(brightness = 50).brightnessFactor, 1e-6f)
    }

    @Test fun palette_for_custom_and_unknown_theme() {
        val custom = RgbSettings(themeId = RgbThemes.CUSTOM_ID, customColor = 0x00123456)
        assertEquals(listOf(0xFF123456L.toInt()), RgbThemes.paletteFor(custom).toList())
        assertEquals(RgbThemes.NITRO_RED.palette, RgbThemes.paletteFor(RgbSettings(themeId = "yok")).toList())
        assertEquals(RgbThemes.ICE_BLUE.palette[0], RgbThemes.primaryColor(RgbSettings(themeId = "ice_blue")))
    }

    @Test fun effective_theme_off_is_untouched_on_is_black_with_clear_borders() {
        val base = NitroThemes.CARBON
        assertSame(base, RgbThemes.effectiveKeyboardTheme(base, RgbSettings(enabled = false)))
        RgbThemes.presets.forEach { t ->
            val eff = RgbThemes.effectiveKeyboardTheme(base, RgbSettings(themeId = t.id))
            assertEquals(0xFF050505L.toInt(), eff.background)
            assertEquals(0, eff.keyStroke)            // kenarlığı RGB katmanı çizer
            assertEquals(t.palette[0], eff.accent)
            assertNotEquals(eff.accent, eff.accentText)
        }
        // Aynı ayar → eşit tema (gereksiz yeniden kurma yok); renk değişince farklı.
        val a = RgbThemes.effectiveKeyboardTheme(base, RgbSettings())
        assertEquals(a, RgbThemes.effectiveKeyboardTheme(base, RgbSettings(speed = 90, brightness = 20)))
        assertNotEquals(a, RgbThemes.effectiveKeyboardTheme(base, RgbSettings(themeId = "ice_blue")))
    }
}
