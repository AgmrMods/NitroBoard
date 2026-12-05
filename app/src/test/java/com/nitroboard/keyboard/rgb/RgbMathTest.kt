package com.nitroboard.keyboard.rgb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RgbMathTest {

    private val opaque = 0xFF000000L.toInt()

    @Test fun hsv_primary_colors_and_wrapping() {
        assertEquals(0xFFFF0000L.toInt(), RgbMath.hsvToRgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00L.toInt(), RgbMath.hsvToRgb(120f, 1f, 1f))
        assertEquals(0xFF0000FFL.toInt(), RgbMath.hsvToRgb(240f, 1f, 1f))
        assertEquals(RgbMath.hsvToRgb(30f, 1f, 1f), RgbMath.hsvToRgb(390f, 1f, 1f))
        assertEquals(RgbMath.hsvToRgb(330f, 1f, 1f), RgbMath.hsvToRgb(-30f, 1f, 1f))
        assertEquals(0xFFFFFFFFL.toInt(), RgbMath.hsvToRgb(200f, 0f, 1f))
        assertEquals(0xFF000000L.toInt(), RgbMath.hsvToRgb(200f, 1f, 0f))
    }

    @Test fun hsv_round_trip() {
        val out = FloatArray(3)
        var h = 0f
        while (h < 360f) {
            val c = RgbMath.hsvToRgb(h, 0.8f, 0.9f)
            RgbMath.rgbToHsv(c, out)
            assertEquals("hue $h", h, out[0], 1.5f)
            assertEquals(0.8f, out[1], 0.02f)
            assertEquals(0.9f, out[2], 0.02f)
            h += 7f
        }
    }

    @Test fun lerp_scale_lighten_keep_opaque() {
        val a = 0xFFFF0000L.toInt()
        val b = 0xFF0000FFL.toInt()
        assertEquals(a, RgbMath.lerp(a, b, 0f))
        assertEquals(b, RgbMath.lerp(a, b, 1f))
        assertEquals(a, RgbMath.lerp(a, b, -5f))
        assertEquals(opaque, RgbMath.scale(a, 0f))
        assertEquals(a, RgbMath.scale(a, 1f))
        assertEquals(a, RgbMath.scale(a, 7f))
        assertEquals(opaque, RgbMath.lerp(a, b, 0.5f) and opaque)
        assertEquals(0xFFFFFFFFL.toInt(), RgbMath.lighten(a, 1f))
        assertEquals(0x80FF0000L.toInt(), RgbMath.withAlpha(a, 0.5f) or 0)
    }

    @Test fun on_color_gives_readable_text() {
        assertEquals(0xFF111111L.toInt(), RgbMath.onColor(0xFFFFFFFFL.toInt()))
        assertEquals(0xFFFFFFFFL.toInt(), RgbMath.onColor(0xFFFF1744L.toInt()))
        assertEquals(0xFF111111L.toInt(), RgbMath.onColor(0xFFC6FF00L.toInt()))
    }

    @Test fun palette_sampling() {
        val p = intArrayOf(0xFFFF0000L.toInt(), 0xFF00FF00L.toInt(), 0xFF0000FFL.toInt())
        assertEquals(p[0], RgbMath.samplePalette(p, 0f, false))
        assertEquals(p[2], RgbMath.samplePalette(p, 1f, false))
        assertEquals(p[1], RgbMath.samplePalette(p, 0.5f, false))
        assertEquals(p[2], RgbMath.samplePalette(p, 5f, false))
        assertEquals(p[0], RgbMath.samplePalette(p, -2f, false))
        // dairesel: faz 1.0 == faz 0.0 ve sınırlar patlamaz
        assertEquals(RgbMath.samplePalette(p, 0f, true), RgbMath.samplePalette(p, 1f, true))
        assertEquals(p[0], RgbMath.samplePalette(p, 0f, true))
        for (i in 0..1000) RgbMath.samplePalette(p, i / 997f, true)
        assertEquals(7, RgbMath.samplePalette(intArrayOf(7), 0.3f, true))
        assertEquals(7, RgbMath.samplePalette(intArrayOf(7), 0.3f, false))
    }

    @Test fun period_gets_shorter_with_speed() {
        assertEquals(12000f, RgbMath.basePeriodMs(1), 1f)
        assertEquals(1200f, RgbMath.basePeriodMs(100), 1f)
        assertEquals(12000f, RgbMath.basePeriodMs(-9), 1f)
        assertEquals(1200f, RgbMath.basePeriodMs(900), 1f)
        var prev = Float.MAX_VALUE
        for (s in 1..100) {
            val p = RgbMath.basePeriodMs(s)
            assertTrue(p < prev || s == 1)
            prev = p
        }
    }

    @Test fun phase_stays_in_unit_range() {
        for (t in longArrayOf(0L, 1L, 999L, 123456789L, 3_599_999L, 3_600_000L, 10_000_000_000L)) {
            val ph = RgbMath.phase(t, 1234f)
            assertTrue("phase $ph", ph >= 0f && ph < 1f)
        }
    }

    @Test fun breathe_and_pulse_ranges_and_continuity() {
        var ph = 0f
        while (ph <= 1f) {
            val b = RgbMath.breathe(ph)
            val n = RgbMath.neonPulse(ph)
            assertTrue("breathe $b", b in 0.15f..1.0001f)
            assertTrue("pulse $n", n in 0.1999f..1.0001f)
            ph += 0.005f
        }
        // Döngü başı/sonu atlama yapmaz (akıcı geçiş).
        assertEquals(RgbMath.breathe(0f), RgbMath.breathe(0.9999f), 0.01f)
        assertEquals(RgbMath.neonPulse(0f), RgbMath.neonPulse(0.9999f), 0.03f)
        // Nabız gerçekten vurur: en az bir tepe ve bir dip.
        var mx = 0f
        var mn = 1f
        ph = 0f
        while (ph < 1f) { val v = RgbMath.neonPulse(ph); mx = maxOf(mx, v); mn = minOf(mn, v); ph += 0.002f }
        assertTrue(mx > 0.95f && mn < 0.25f)
    }

    @Test fun wave_peaks_at_front_and_fades() {
        assertEquals(1f, RgbMath.waveIntensity(100f, 100f, 40f, 0f), 1e-4f)
        assertTrue(RgbMath.waveIntensity(300f, 100f, 40f, 0.2f) < 0.01f)
        assertTrue(RgbMath.waveIntensity(100f, 100f, 40f, 0.9f) < RgbMath.waveIntensity(100f, 100f, 40f, 0.1f))
        assertEquals(0f, RgbMath.waveIntensity(100f, 100f, 40f, 1f), 1e-6f)
    }
}
