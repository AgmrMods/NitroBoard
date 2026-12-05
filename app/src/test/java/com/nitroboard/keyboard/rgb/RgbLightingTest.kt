package com.nitroboard.keyboard.rgb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RgbLightingTest {

    private val opaqueMask = 0xFF000000L.toInt()

    /** 3 satır x 10 tuş, 1000x300 px klavye. */
    private fun lighting(s: RgbSettings, perf: Boolean = false): RgbLighting {
        val l = RgbLighting(2f)
        l.setKeyCount(30)
        l.setSize(1000f, 300f)
        for (r in 0 until 3) for (c in 0 until 10) l.setKeyCenter(r * 10 + c, 50f + c * 100f, 50f + r * 100f)
        l.configure(s, perf)
        l.update(1000L)
        return l
    }

    @Test fun static_effect_needs_no_frames() {
        val l = lighting(RgbSettings(effect = RgbEffect.STATIC))
        assertFalse(l.needsFrames(1000L))
        assertFalse(l.needsFrames(99999L))
    }

    @Test fun press_wave_effect_only_needs_frames_while_wave_lives() {
        val l = lighting(RgbSettings(effect = RgbEffect.PRESS_WAVE))
        assertFalse(l.needsFrames(1000L))
        l.triggerWave(0, 1000L)
        assertTrue(l.needsFrames(1100L))
        assertTrue(l.needsFrames(1000L + l.waveDurationMs().toLong() - 1))
        assertFalse(l.needsFrames(1000L + l.waveDurationMs().toLong() + 5))
    }

    @Test fun animated_effects_need_frames_and_disabled_never_does() {
        listOf(RgbEffect.RAINBOW, RgbEffect.COLOR_CYCLE, RgbEffect.BREATHING, RgbEffect.NEON_PULSE).forEach {
            assertTrue("$it", lighting(RgbSettings(effect = it)).needsFrames(5000L))
            assertFalse("$it kapalı", lighting(RgbSettings(effect = it, enabled = false)).needsFrames(5000L))
        }
    }

    @Test fun wave_does_nothing_when_not_active_or_disabled() {
        val l = lighting(RgbSettings(effect = RgbEffect.STATIC, pressWave = false))
        l.triggerWave(3, 1000L)
        assertFalse(l.needsFrames(1010L))
        val off = lighting(RgbSettings(effect = RgbEffect.PRESS_WAVE, enabled = false))
        off.triggerWave(3, 1000L)
        assertFalse(off.needsFrames(1010L))
    }

    @Test fun wave_lights_pressed_key_first_then_travels_and_dies() {
        val l = lighting(RgbSettings(effect = RgbEffect.PRESS_WAVE, themeId = "ice_blue"))
        val rest = l.glows.copyOf()
        val restColors = l.colors.copyOf()
        l.triggerWave(0, 2000L)
        l.update(2000L)
        assertTrue(l.glows[0] > rest[0])
        assertTrue("uzak tuş henüz yanmamalı", l.glows[9] <= rest[9] + 0.01f)
        assertNotEquals(restColors[0], l.colors[0])
        // Dalga ilerler: bir süre sonra uzaktaki tuş, ilk tuştan daha çok parlar.
        val mid = 2000L + (l.waveDurationMs() * 0.55f).toLong()
        l.update(mid)
        var farLit = false
        for (i in 5..9) if (l.glows[i] > rest[i] + 0.05f) farLit = true
        assertTrue("dalga yayılmalı", farLit)
        // Süre bitince her şey dinlenme rengine döner.
        l.update(2000L + l.waveDurationMs().toLong() + 10)
        assertTrue(restColors.contentEquals(l.colors))
        assertTrue(rest.contentEquals(l.glows))
    }

    @Test fun wave_can_be_added_to_any_effect() {
        val l = lighting(RgbSettings(effect = RgbEffect.BREATHING, pressWave = true))
        l.triggerWave(5, 3000L)
        assertTrue(l.needsFrames(3001L))
        l.update(3000L)
        assertTrue(l.glows[5] > 0.9f)
    }

    @Test fun rainbow_spans_spectrum_and_moves() {
        val l = lighting(RgbSettings(effect = RgbEffect.RAINBOW))
        val a = l.colors.copyOf()
        assertTrue("tuşlar farklı renkte olmalı", a.toSet().size > 8)
        l.update(1000L + 500L)
        assertFalse("renkler zamanla akmalı", a.contentEquals(l.colors))
    }

    @Test fun color_cycle_is_uniform_and_changes() {
        for (theme in listOf("pure_white", "custom")) {
            val l = lighting(RgbSettings(effect = RgbEffect.COLOR_CYCLE, themeId = theme, customColor = 0xFF2979FFL.toInt()))
            assertEquals(1, l.colors.toSet().size)
            val before = l.colors[0]
            l.update(1000L + 2000L)
            assertEquals(1, l.colors.toSet().size)
            assertNotEquals("$theme döngüsü renk değiştirmeli", before, l.colors[0])
        }
    }

    @Test fun breathing_and_pulse_change_brightness_not_hue_order() {
        for (e in listOf(RgbEffect.BREATHING, RgbEffect.NEON_PULSE)) {
            val l = lighting(RgbSettings(effect = e, themeId = "toxic_green"))
            var mn = 1f
            var mx = 0f
            var t = 0L
            while (t < 12000L) {
                l.update(t)
                mn = minOf(mn, l.glows[0]); mx = maxOf(mx, l.glows[0])
                t += 30L
            }
            assertTrue("$e sönmeli", mn < 0.12f)
            assertTrue("$e parlamalı", mx > 0.45f)
        }
    }

    @Test fun brightness_setting_scales_everything() {
        val full = lighting(RgbSettings(effect = RgbEffect.STATIC, themeId = "pure_white", brightness = 100))
        val dim = lighting(RgbSettings(effect = RgbEffect.STATIC, themeId = "pure_white", brightness = 20))
        for (i in 0 until 30) {
            assertTrue(RgbMath.red(dim.colors[i]) < RgbMath.red(full.colors[i]) * 0.3f)
            assertTrue(dim.glows[i] < full.glows[i])
        }
        // Dalga parlaklık ayarını aşmaz.
        val w = lighting(RgbSettings(effect = RgbEffect.PRESS_WAVE, themeId = "pure_white", brightness = 20))
        w.triggerWave(0, 5000L); w.update(5000L)
        assertTrue(w.glows[0] <= 0.2f + 1e-4f)
        for (i in 0 until 30) assertTrue(RgbMath.red(w.colors[i]) <= 255 * 0.2f + 1f)
    }

    @Test fun every_effect_and_theme_yields_valid_opaque_colors_over_time() {
        val themes = RgbThemes.presets.map { it.id } + "custom"
        for (e in RgbEffect.values()) for (th in themes) for (speed in intArrayOf(1, 50, 100)) {
            val l = lighting(RgbSettings(effect = e, themeId = th, speed = speed, pressWave = true))
            l.triggerWave(7, 100L)
            var t = 0L
            while (t < 20000L) {
                l.update(t)
                for (i in 0 until l.count) {
                    assertEquals("$e/$th", opaqueMask, l.colors[i] and opaqueMask)
                    assertEquals(opaqueMask, l.fullColors[i] and opaqueMask)
                    assertTrue("$e/$th glow ${l.glows[i]}", l.glows[i] in 0f..1f)
                }
                for (j in 0 until l.barCount) assertEquals(opaqueMask, l.bar[j] and opaqueMask)
                t += 137L
            }
        }
    }

    @Test fun performance_mode_halves_bar_segments() {
        val n = lighting(RgbSettings(), perf = false)
        val p = lighting(RgbSettings(), perf = true)
        assertTrue(p.performance && !n.performance)
        assertEquals(n.barCount / 2, p.barCount)
    }

    @Test fun key_count_changes_and_empty_layout_are_safe() {
        val l = RgbLighting(1f)
        l.configure(RgbSettings(effect = RgbEffect.RAINBOW), false)
        l.update(10L)                       // hiç tuş yok
        l.triggerWave(0, 10L)               // geçersiz indeks
        l.setKeyCount(3)
        l.setSize(0f, 0f)                   // sıfır boyut bölme hatası vermemeli
        for (i in 0 until 3) l.setKeyCenter(i, 0f, 0f)
        l.update(50L)
        l.triggerWave(99, 10L)
        assertEquals(3, l.count)
    }
}
