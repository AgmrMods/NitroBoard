package com.nitroboard.keyboard.rgb

import kotlin.math.hypot
import kotlin.math.max

/**
 * RGB ışıklandırmanın hesaplama çekirdeği: zamanı ve tuş konumlarını alır, her tuş için renk ve
 * parlaklık üretir. Android'e bağımlı DEĞİLDİR (birim testle doğrulanır) ve [update] sırasında
 * nesne üretmez; diziler yalnızca tuş sayısı değişince yeniden ayrılır.
 *
 * Tuş konumu: merkez (px) ve klavye boyutu. Gradyanlar ve dalga bu konumlardan hesaplanır.
 */
class RgbLighting(private val dp: Float) {

    var settings: RgbSettings = RgbSettings()
        private set

    /** Düşük donanım / pil tasarrufu: çizim katmanı dış parıltıyı atlar, kare hızı düşer. */
    var performance: Boolean = false
        private set

    private var palette: IntArray = RgbThemes.paletteFor(settings)

    var count = 0
        private set
    private var cx = FloatArray(0)
    private var cy = FloatArray(0)
    private var width = 1f
    private var height = 1f

    /** Parlaklık ve efekt çarpanı uygulanmış tuş rengi (çizilen renk). */
    var colors = IntArray(0)
        private set

    /** Tam parlaklıkta tuş rengi (yalnızca ayardaki parlaklık uygulanmış); basış efektleri bunu kullanır. */
    var fullColors = IntArray(0)
        private set

    /** 0..1 parıltı şiddeti. */
    var glows = FloatArray(0)
        private set

    /** Üst neon şerit renkleri. */
    val bar = IntArray(BAR_SEGMENTS)
    var barCount = BAR_SEGMENTS
        private set

    private val waveX = FloatArray(MAX_WAVES)
    private val waveY = FloatArray(MAX_WAVES)
    private val waveStart = LongArray(MAX_WAVES)

    private val hsv = FloatArray(3)
    private var lastRaw = 0
    private var lastFull = 0
    private var lastGlow = 0f
    private var uniform = 0

    fun configure(s: RgbSettings, performance: Boolean) {
        settings = s
        this.performance = performance
        palette = RgbThemes.paletteFor(s)
        barCount = if (performance) BAR_SEGMENTS / 2 else BAR_SEGMENTS
        if (!s.waveActive) clearWaves()
    }

    fun setKeyCount(n: Int) {
        if (n != count || cx.size != n) {
            cx = FloatArray(n)
            cy = FloatArray(n)
            colors = IntArray(n)
            fullColors = IntArray(n)
            glows = FloatArray(n)
            count = n
            clearWaves()
        }
    }

    fun setKeyCenter(i: Int, x: Float, y: Float) {
        cx[i] = x
        cy[i] = y
    }

    fun setSize(w: Float, h: Float) {
        width = if (w < 1f) 1f else w
        height = if (h < 1f) 1f else h
    }

    private fun clearWaves() {
        for (i in 0 until MAX_WAVES) waveStart[i] = 0L
    }

    /** Işık dalgası başlat (tuşa basıldı). Dalga kapalıysa hiçbir şey yapmaz. */
    fun triggerWave(key: Int, nowMs: Long) {
        if (!settings.enabled || !settings.waveActive || key < 0 || key >= count) return
        var slot = 0
        for (i in 0 until MAX_WAVES) {
            if (waveStart[i] == 0L) { slot = i; break }
            if (waveStart[i] < waveStart[slot]) slot = i
        }
        waveX[slot] = cx[key]
        waveY[slot] = cy[key]
        waveStart[slot] = if (nowMs <= 0L) 1L else nowMs
    }

    fun waveDurationMs(): Float {
        val x = (settings.speed.coerceIn(1, 100) - 1) / 99f
        return 900f - 420f * x
    }

    private fun anyWaveAlive(nowMs: Long): Boolean {
        val dur = waveDurationMs()
        for (i in 0 until MAX_WAVES) {
            if (waveStart[i] != 0L && nowMs - waveStart[i] < dur) return true
        }
        return false
    }

    /** Kare üretmeye gerek var mı? Statik efektte ve dalga yokken false: döngü durur, pil harcanmaz. */
    fun needsFrames(nowMs: Long): Boolean {
        if (!settings.enabled) return false
        if (settings.effect.animated) return true
        return settings.waveActive && anyWaveAlive(nowMs)
    }

    // ---------- Renk hesabı ----------

    /**
     * (xN, yN) konumundaki renk. Yan etkiler: [lastRaw] (parlaklıksız tam renk), [lastFull] (parlaklık
     * uygulanmış tam renk), [lastGlow] (0..1 parıltı); dönüş değeri çizilecek renk.
     */
    private fun shade(xN: Float, yN: Float, nowMs: Long): Int {
        val pos = xN * 0.85f + yN * 0.15f
        val period = RgbMath.basePeriodMs(settings.speed)
        var mult = 1f
        val full: Int = when (settings.effect) {
            RgbEffect.RAINBOW ->
                RgbMath.hsvToRgb((pos * 0.9f - RgbMath.phase(nowMs, period)) * 360f, 1f, 1f)
            RgbEffect.COLOR_CYCLE -> uniform
            RgbEffect.BREATHING -> {
                mult = RgbMath.breathe(RgbMath.phase(nowMs, period * 0.6f))
                RgbMath.samplePalette(palette, pos, false)
            }
            RgbEffect.NEON_PULSE -> {
                mult = RgbMath.neonPulse(RgbMath.phase(nowMs, period * 0.4f))
                RgbMath.samplePalette(palette, pos, false)
            }
            RgbEffect.STATIC, RgbEffect.PRESS_WAVE ->
                RgbMath.samplePalette(palette, pos, false)
        }
        val bf = settings.brightnessFactor
        lastFull = RgbMath.scale(full, bf)
        // Dinlenme parıltısı 0.5; dalga ve nabız tepesi 1.0'a çıkarır.
        lastGlow = 0.5f * (if (settings.effect == RgbEffect.NEON_PULSE) mult * mult else mult) * bf
        lastRaw = full
        return RgbMath.scale(full, mult * bf)
    }

    /** Color Cycle tüm tuşlarda aynı renktir; karede bir kez hesaplanır. */
    private fun computeUniform(nowMs: Long) {
        if (settings.effect != RgbEffect.COLOR_CYCLE) return
        val ph = RgbMath.phase(nowMs, RgbMath.basePeriodMs(settings.speed) * 1.5f)
        uniform = if (palette.size > 1) {
            RgbMath.samplePalette(palette, ph, true)
        } else {
            // Tek renkli (özel) palet: seçilen rengin tonu spektrumda döner.
            RgbMath.rgbToHsv(palette[0], hsv)
            RgbMath.hsvToRgb(hsv[0] + ph * 360f, max(hsv[1], 0.9f), 1f)
        }
    }

    /** Tüm tuş renklerini ve şeridi [nowMs] anı için hesaplar. */
    fun update(nowMs: Long) {
        if (!settings.enabled) return
        computeUniform(nowMs)

        val waves = settings.waveActive
        val dur = waveDurationMs()
        val reach = hypot(width, height)
        val band = 44f * dp
        val bf = settings.brightnessFactor

        for (i in 0 until count) {
            val xN = cx[i] / width
            val yN = cy[i] / height
            var c = shade(xN, yN, nowMs)
            var g = lastGlow
            var f = lastFull
            val raw = lastRaw

            if (waves) {
                var inten = 0f
                for (w in 0 until MAX_WAVES) {
                    val start = waveStart[w]
                    if (start == 0L) continue
                    val age = (nowMs - start).toFloat()
                    if (age < 0f || age >= dur) continue
                    val p = age / dur
                    val d = hypot(cx[i] - waveX[w], cy[i] - waveY[w])
                    val v = RgbMath.waveIntensity(d, p * reach, band, p)
                    if (v > inten) inten = v
                }
                if (inten > 0.01f) {
                    // Dalga, efektin sönük anında bile tuşu parlatır; parlaklık ayarını aşmaz.
                    val boost = RgbMath.scale(RgbMath.lighten(raw, 0.55f), bf)
                    c = RgbMath.lerp(c, boost, inten)
                    f = RgbMath.lerp(f, boost, inten)
                    g += (bf - g).coerceAtLeast(0f) * inten
                }
            }
            colors[i] = c
            fullColors[i] = f
            glows[i] = g.coerceIn(0f, 1f)
        }

        for (j in 0 until barCount) {
            bar[j] = shade((j + 0.5f) / barCount, 0f, nowMs)
        }
    }

    companion object {
        const val MAX_WAVES = 6
        const val BAR_SEGMENTS = 24
    }
}
