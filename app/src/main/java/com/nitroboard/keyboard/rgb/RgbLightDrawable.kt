package com.nitroboard.keyboard.rgb

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Choreographer

/** Tuşun anlık ölçeği (basış animasyonu): neon kenarlık tuşla birlikte küçülsün diye. */
interface KeyScaleSource {
    fun scaleAt(index: Int): Float
}

/**
 * RGB neon katmanı. Klavyenin ViewOverlay'ine eklenir (tuşların üstüne çizilir) ve ayarlar önizlemesinde
 * de aynen kullanılır. Tek bir Drawable tüm tuşların neon kenarlığını, parıltısını ve üst şeridi çizer.
 *
 * Kare döngüsü ([Choreographer]) YALNIZCA gerektiğinde çalışır:
 *  - katman aktifse (klavye ekranda görünür), ve
 *  - efekt animasyonluysa veya bir ışık dalgası yaşıyorsa.
 * Statik efektte bir kere çizilir, döngü yoktur. Kare hızı 30 fps'tir; performans modunda veya Android
 * pil tasarrufu açıkken 15 fps'e iner ve dış parıltı çizilmez.
 */
class RgbLightDrawable(
    private val density: Float,
    private val powerSaveProbe: () -> Boolean = { false }
) : Drawable() {

    val lighting = RgbLighting(density)

    var scaleSource: KeyScaleSource? = null

    private var rects = FloatArray(0)
    private var n = 0
    private var corner = 8f * density

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tmp = RectF()

    private var active = false
    private var running = false
    private var choreographer: Choreographer? = null

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            lighting.update(now)
            invalidateSelf()
            if (active && lighting.needsFrames(now)) {
                // Kare aralığı kadar bekle: her vsync'te uyanmak yerine 30 (veya 15) uyanış/sn.
                choreographer?.postFrameCallbackDelayed(this, frameIntervalMs())
            } else {
                running = false
            }
        }
    }

    private fun frameIntervalMs(): Long = if (lighting.performance) 66L else 33L

    fun setCorner(px: Float) {
        corner = px
    }

    // ---------- Geometri ----------

    fun beginKeys(count: Int, w: Float, h: Float) {
        if (rects.size != count * 4) rects = FloatArray(count * 4)
        n = count
        lighting.setKeyCount(count)
        lighting.setSize(w, h)
    }

    fun setKey(i: Int, left: Float, top: Float, right: Float, bottom: Float) {
        val o = i * 4
        rects[o] = left
        rects[o + 1] = top
        rects[o + 2] = right
        rects[o + 3] = bottom
        lighting.setKeyCenter(i, (left + right) * 0.5f, (top + bottom) * 0.5f)
    }

    /** Geometri tamamlandı: renkleri hesapla ve (gerekirse) döngüyü başlat. */
    fun endKeys() = refresh()

    fun clearKeys() {
        n = 0
        lighting.setKeyCount(0)
        invalidateSelf()
    }

    // ---------- Ayar / yaşam döngüsü ----------

    fun configure(settings: RgbSettings) {
        lighting.configure(settings, settings.performanceMode || powerSaveProbe())
        refresh()
    }

    /** Klavye ekranda görünür mü? Görünmezken döngü tamamen durur. */
    fun setActive(value: Boolean) {
        if (active == value) return
        active = value
        if (value) {
            // Pil tasarrufu modu ekran açıkken değişmiş olabilir.
            val s = lighting.settings
            lighting.configure(s, s.performanceMode || powerSaveProbe())
            refresh()
        } else {
            stopLoop()
        }
    }

    /** Anlık yeniden hesapla + çiz; gerekirse döngüyü başlat/durdur. */
    fun refresh() {
        val now = SystemClock.uptimeMillis()
        lighting.update(now)
        invalidateSelf()
        syncLoop(now)
    }

    fun onKeyDown(index: Int) {
        if (!lighting.settings.enabled) return
        val now = SystemClock.uptimeMillis()
        lighting.triggerWave(index, now)
        if (lighting.settings.waveActive) {
            lighting.update(now)
            invalidateSelf()
            syncLoop(now)
        }
    }

    private fun syncLoop(now: Long) {
        if (active && lighting.needsFrames(now)) {
            if (!running) {
                running = true
                val c = choreographer ?: Choreographer.getInstance().also { choreographer = it }
                c.postFrameCallback(frameCallback)
            }
        } else {
            stopLoop()
        }
    }

    private fun stopLoop() {
        if (running) {
            choreographer?.removeFrameCallback(frameCallback)
            running = false
        }
    }

    // ---------- Çizim (nesne üretmez) ----------

    override fun draw(canvas: Canvas) {
        val l = lighting
        if (!l.settings.enabled) return
        val b = bounds
        val perf = l.performance

        drawBar(canvas, b.width().toFloat())

        val sw = 1.5f * density
        val colors = l.colors
        val glows = l.glows
        val src = scaleSource
        for (i in 0 until n) {
            val o = i * 4
            var left = rects[o]
            var top = rects[o + 1]
            var right = rects[o + 2]
            var bottom = rects[o + 3]
            val sc = if (src != null) src.scaleAt(i) else 1f
            if (sc != 1f) {
                val mx = (left + right) * 0.5f
                val my = (top + bottom) * 0.5f
                val hw = (right - left) * 0.5f * sc
                val hh = (bottom - top) * 0.5f * sc
                left = mx - hw; right = mx + hw; top = my - hh; bottom = my + hh
            }
            val c = colors[i]
            val g = glows[i]

            // Tuşun içine hafif renkli ışık.
            fillPaint.color = RgbMath.withAlpha(c, 0.06f + 0.16f * g)
            tmp.set(left, top, right, bottom)
            canvas.drawRoundRect(tmp, corner, corner, fillPaint)

            if (!perf) {
                // Neon dış parıltı: iki halka, blur gerektirmez.
                strokePaint.color = RgbMath.withAlpha(c, 0.50f * g)
                strokePaint.strokeWidth = 2f * density
                val e1 = 1.5f * density
                tmp.set(left - e1, top - e1, right + e1, bottom + e1)
                canvas.drawRoundRect(tmp, corner + e1, corner + e1, strokePaint)

                strokePaint.color = RgbMath.withAlpha(c, 0.22f * g)
                strokePaint.strokeWidth = 1.5f * density
                val e2 = 2.75f * density
                tmp.set(left - e2, top - e2, right + e2, bottom + e2)
                canvas.drawRoundRect(tmp, corner + e2, corner + e2, strokePaint)
            }

            // Keskin neon kenarlık (tuş kenarının içinde, GradientDrawable kenarlığıyla aynı hizada).
            strokePaint.color = c
            strokePaint.strokeWidth = sw
            val inset = sw * 0.5f
            tmp.set(left + inset, top + inset, right - inset, bottom - inset)
            canvas.drawRoundRect(tmp, corner, corner, strokePaint)
        }
    }

    private fun drawBar(canvas: Canvas, w: Float) {
        val l = lighting
        val cnt = l.barCount
        if (cnt <= 0 || w <= 0f) return
        val seg = w / cnt
        val h = 2f * density
        for (j in 0 until cnt) {
            fillPaint.color = l.bar[j]
            canvas.drawRect(j * seg, 0f, (j + 1) * seg + 1f, h, fillPaint)
        }
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
