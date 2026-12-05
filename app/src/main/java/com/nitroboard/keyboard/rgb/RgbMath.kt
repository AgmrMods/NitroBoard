package com.nitroboard.keyboard.rgb

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Renk ve zamanlama matematiği. Android'e bağımlı değildir; çizim sırasında nesne üretmez. */
object RgbMath {

    private const val OPAQUE = 0xFF000000L

    fun frac(x: Float): Float = x - floor(x)

    fun smooth(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun to255(v: Float): Int = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()

    private fun pack(r: Int, g: Int, b: Int): Int =
        OPAQUE.toInt() or (r shl 16) or (g shl 8) or b

    fun red(c: Int) = (c shr 16) and 0xFF
    fun green(c: Int) = (c shr 8) and 0xFF
    fun blue(c: Int) = c and 0xFF

    /** h: derece (herhangi bir değer, 360'a sarılır), s ve v: 0..1. Opak ARGB döner. */
    fun hsvToRgb(h: Float, s: Float, v: Float): Int {
        val hh = frac(h / 360f) * 6f
        val i = hh.toInt()
        val f = hh - i
        val p = v * (1f - s)
        val q = v * (1f - s * f)
        val t = v * (1f - s * (1f - f))
        var r = 0f
        var g = 0f
        var b = 0f
        when (i) {
            0 -> { r = v; g = t; b = p }
            1 -> { r = q; g = v; b = p }
            2 -> { r = p; g = v; b = t }
            3 -> { r = p; g = q; b = v }
            4 -> { r = t; g = p; b = v }
            else -> { r = v; g = p; b = q }
        }
        return pack(to255(r), to255(g), to255(b))
    }

    /** out[0]=hue(0..360), out[1]=saturation(0..1), out[2]=value(0..1). */
    fun rgbToHsv(color: Int, out: FloatArray) {
        val r = red(color) / 255f
        val g = green(color) / 255f
        val b = blue(color) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        var h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        if (h < 0f) h += 360f
        out[0] = h
        out[1] = if (mx == 0f) 0f else d / mx
        out[2] = mx
    }

    fun lerp(a: Int, b: Int, t: Float): Int {
        val x = t.coerceIn(0f, 1f)
        val r = red(a) + (red(b) - red(a)) * x
        val g = green(a) + (green(b) - green(a)) * x
        val bl = blue(a) + (blue(b) - blue(a)) * x
        return pack((r + 0.5f).toInt(), (g + 0.5f).toInt(), (bl + 0.5f).toInt())
    }

    /** Rengi koyulaştırır (f < 1). Alfa her zaman opak kalır. */
    fun scale(color: Int, f: Float): Int {
        val x = f.coerceIn(0f, 1f)
        return pack(
            (red(color) * x + 0.5f).toInt(),
            (green(color) * x + 0.5f).toInt(),
            (blue(color) * x + 0.5f).toInt()
        )
    }

    fun lighten(color: Int, amount: Float): Int = lerp(color, 0xFFFFFFFFL.toInt(), amount)

    fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or (to255(alpha) shl 24)

    /** Verilen zemin üzerinde okunur yazı rengi. */
    fun onColor(bg: Int): Int {
        val lum = (0.299f * red(bg) + 0.587f * green(bg) + 0.114f * blue(bg)) / 255f
        return if (lum > 0.6f) 0xFF111111L.toInt() else 0xFFFFFFFFL.toInt()
    }

    /**
     * Palet örnekleme. pos 0..1. [circular] ise son renk ilkine geri akar (yumuşak geçişle),
     * değilse palet soldan sağa düz bir gradyan olarak yayılır.
     */
    fun samplePalette(palette: IntArray, pos: Float, circular: Boolean): Int {
        val n = palette.size
        if (n == 1) return palette[0]
        if (circular) {
            val x = frac(pos) * n
            val i = min(x.toInt(), n - 1)
            val f = x - i
            return lerp(palette[i], palette[(i + 1) % n], smooth(f))
        }
        val x = pos.coerceIn(0f, 1f) * (n - 1)
        val i = min(x.toInt(), n - 2)
        return lerp(palette[i], palette[i + 1], x - i)
    }

    // ---------- Zamanlama ----------

    /** Hız 1..100 → temel döngü süresi 12000 ms (yavaş) … 1200 ms (hızlı), logaritmik. */
    fun basePeriodMs(speed: Int): Float {
        val x = (speed.coerceIn(1, 100) - 1) / 99f
        return 12000f * 0.1f.pow(x)
    }

    fun phase(nowMs: Long, periodMs: Float): Float = frac((nowMs % 3_600_000L) / periodMs)

    /** Nefes: yumuşak sinüs, 0.15..1. */
    fun breathe(phase: Float): Float =
        0.15f + 0.85f * (0.5f - 0.5f * cos(2.0 * Math.PI * phase).toFloat())

    /** Neon nabzı: hızlı yükseliş, uzun sönüş, ikinci küçük vuruş. 0.2..1. */
    fun neonPulse(phase: Float): Float {
        val a = smooth(phase / 0.05f) * exp(-phase * 5f)
        val b = if (phase >= 0.28f) 0.65f * smooth((phase - 0.28f) / 0.05f) * exp(-(phase - 0.28f) * 7f) else 0f
        return 0.2f + 0.8f * min(1f, max(a, b) / 0.78f)
    }

    /** Işık dalgası: halka yarıçapı [radius], bant genişliği [band]; yaşlandıkça zayıflar. */
    fun waveIntensity(dist: Float, radius: Float, band: Float, progress: Float): Float {
        val d = (dist - radius) / band
        return exp(-d * d) * (1f - progress)
    }
}
