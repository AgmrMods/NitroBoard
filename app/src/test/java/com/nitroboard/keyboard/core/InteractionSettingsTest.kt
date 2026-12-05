package com.nitroboard.keyboard.core

import com.nitroboard.keyboard.keyboard.KeyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionSettingsTest {

    @Test fun defaults_are_on_with_medium_haptic() {
        val s = InteractionSettings()
        assertTrue(s.keyAnimations && s.touchEffects && s.sound && s.haptic)
        assertEquals(HapticLevel.MEDIUM, s.hapticLevel)
        assertEquals(InteractionSettings.DEFAULT_VOLUME, s.volume)
    }

    @Test fun volume_gain_is_clamped_and_monotonic() {
        assertEquals(0f, InteractionSettings.volumeToGain(-50), 0f)
        assertEquals(0f, InteractionSettings.volumeToGain(0), 0f)
        assertEquals(1f, InteractionSettings.volumeToGain(100), 0f)
        assertEquals(1f, InteractionSettings.volumeToGain(500), 0f)
        var prev = -1f
        for (v in 0..100) {
            val g = InteractionSettings.volumeToGain(v)
            assertTrue("gain must not decrease at $v", g >= prev)
            assertTrue(g in 0f..1f)
            prev = g
        }
    }

    @Test fun haptic_levels_get_stronger_and_longer() {
        val l = HapticLevel.values()
        for (i in 1 until l.size) {
            assertTrue(l[i].amplitude > l[i - 1].amplitude)
            assertTrue(l[i].durationMs > l[i - 1].durationMs)
            assertTrue(l[i].fallbackMs > l[i - 1].fallbackMs)
        }
        l.forEach { assertTrue(it.amplitude in 1..255 && it.durationMs > 0 && it.fallbackMs > 0) }
    }

    @Test fun haptic_pref_round_trip_and_bad_value_fallback() {
        HapticLevel.values().forEach { assertEquals(it, HapticLevel.fromPref(it.prefValue)) }
        assertEquals(HapticLevel.MEDIUM, HapticLevel.fromPref(-1))
        assertEquals(HapticLevel.MEDIUM, HapticLevel.fromPref(99))
    }

    @Test fun every_key_type_has_a_sound() {
        KeyType.values().forEach { soundKindFor(it) }   // when kapsamlı; istisna atmamalı
        assertEquals(SoundKind.CLICK, soundKindFor(KeyType.CHARACTER))
        assertEquals(SoundKind.SPACE, soundKindFor(KeyType.SPACE))
        assertEquals(SoundKind.SPECIAL, soundKindFor(KeyType.SHIFT))
        assertEquals(SoundKind.SPECIAL, soundKindFor(KeyType.DELETE))
        assertEquals(SoundKind.SPECIAL, soundKindFor(KeyType.ENTER))
    }
}
