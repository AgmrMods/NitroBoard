package com.nitroboard.keyboard.keyboard

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.SystemClock
import kotlin.math.hypot
import kotlin.math.max

/**
 * Neon kırmızı dokunma efektleri (parlama + ripple) için TEK çizim katmanı.
 *
 * Klavyenin ViewOverlay'ine eklenir: tuşlara ek View/Drawable yaratılmaz, düzen etkilenmez.
 * Her dokunuş kendi "yuva"sını (slot) kullanır; yuvalar önceden ayrılmıştır, çizim sırasında
 * hiçbir nesne üretilmez. Aynı tuşa art arda basılınca önceki efekt sönerken yenisi başlar;
 * efektler birbirini kesmez.
 */
internal class TouchFxDrawable(density: Float) : Drawable() {

    private class Slot {
        var active = false
        var held = false
        var owner: Any? = null
        val rect = RectF()
        var cx = 0f
        var cy = 0f
        var downAt = 0L
        var releasedAt = 0L
        var glow = false
        var ripple = false
        var maxRadius = 0f
        /** 0 = tema vurgu rengi; aksi hâlde bu basışa özel (RGB) renk. */
        var color = 0
    }

    private val slots = Array(MAX_SLOTS) { Slot() }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val tmp = RectF()
    private val clipPath = Path()

    private val dp = density
    private var accent = 0xFFFF1744.toInt()
    private var cornerRadius = 8f * density

    fun setStyle(accentColor: Int, corner: Float) {
        accent = accentColor
        cornerRadius = corner
    }

    /** Bir tuşa basıldı. [owner] bırakılınca aynı yuvayı bulmak için kullanılır. */
    fun press(
        owner: Any,
        left: Float, top: Float, right: Float, bottom: Float,
        touchX: Float, touchY: Float,
        glow: Boolean, ripple: Boolean,
        color: Int = 0
    ) {
        if (!glow && !ripple) return
        val now = SystemClock.uptimeMillis()
        val slot = obtain()
        slot.active = true
        slot.held = true
        slot.owner = owner
        slot.rect.set(left, top, right, bottom)
        slot.cx = touchX.coerceIn(left, right)
        slot.cy = touchY.coerceIn(top, bottom)
        slot.downAt = now
        slot.releasedAt = 0L
        slot.glow = glow
        slot.ripple = ripple
        slot.color = color
        // Dokunma noktasından en uzak köşeye kadar yayılır.
        val dx = max(slot.cx - left, right - slot.cx)
        val dy = max(slot.cy - top, bottom - slot.cy)
        slot.maxRadius = hypot(dx, dy)
        invalidateSelf()
    }

    /** Parmak kalktı: parlama sönmeye başlar, ripple kendi süresini tamamlar. */
    fun release(owner: Any) {
        val now = SystemClock.uptimeMillis()
        for (s in slots) {
            if (s.active && s.held && s.owner === owner) {
                s.held = false
                s.releasedAt = now
            }
        }
        invalidateSelf()
    }

    /** Takılı kalmış efekt kalmasın (klavye yeniden kurulurken / gizlenirken). */
    fun clear() {
        for (s in slots) {
            s.active = false
            s.held = false
            s.owner = null
        }
        invalidateSelf()
    }

    private fun obtain(): Slot {
        var oldest = slots[0]
        for (s in slots) {
            if (!s.active) return s
            if (s.downAt < oldest.downAt) oldest = s
        }
        return oldest // hepsi doluysa en eskisini devral
    }

    override fun draw(canvas: Canvas) {
        val now = SystemClock.uptimeMillis()
        var anyActive = false

        for (s in slots) {
            if (!s.active) continue

            val age = now - s.downAt
            val rippleLive = s.ripple && age < RIPPLE_MS
            // Basılıyken parlama anında görünür (ilk karede %35) ve 40 ms'de tam parlaklığa çıkar.
            val glowLevel = if (!s.glow) 0f else if (s.held) {
                0.35f + 0.65f * minOf(1f, age / GLOW_IN_MS.toFloat())
            } else {
                1f - (now - s.releasedAt) / GLOW_OUT_MS.toFloat()
            }
            val glowVisible = glowLevel > 0f
            val glowAnimating = s.glow && (!s.held || glowLevel < 1f)

            if (!rippleLive && !glowVisible) {
                if (!s.held) {
                    s.active = false
                    s.owner = null
                }
                continue
            }

            val col = if (s.color != 0) s.color else accent
            if (glowVisible) drawGlow(canvas, s.rect, glowLevel, col)
            if (rippleLive) drawRipple(canvas, s, age / RIPPLE_MS.toFloat(), col)
            // Tam parlaklıkta basılı tutulan tuş için her karede yeniden çizim gerekmez.
            if (rippleLive || glowAnimating) anyActive = true
        }

        if (anyActive) invalidateSelf() // bir sonraki kare
    }

    private fun drawGlow(canvas: Canvas, r: RectF, level: Float, accent: Int) {
        // Kenarlık dışına doğru azalan 3 halka + hafif iç dolgu = neon parlama (blur gerektirmez).
        fillPaint.color = withAlpha(accent, 0.20f * level)
        canvas.drawRoundRect(r, cornerRadius, cornerRadius, fillPaint)

        strokePaint.color = withAlpha(accent, 0.55f * level)
        strokePaint.strokeWidth = 2f * dp
        tmp.set(r.left - 1f * dp, r.top - 1f * dp, r.right + 1f * dp, r.bottom + 1f * dp)
        canvas.drawRoundRect(tmp, cornerRadius + dp, cornerRadius + dp, strokePaint)

        strokePaint.color = withAlpha(accent, 0.28f * level)
        strokePaint.strokeWidth = 3f * dp
        tmp.set(r.left - 3f * dp, r.top - 3f * dp, r.right + 3f * dp, r.bottom + 3f * dp)
        canvas.drawRoundRect(tmp, cornerRadius + 3f * dp, cornerRadius + 3f * dp, strokePaint)

        strokePaint.color = withAlpha(accent, 0.12f * level)
        strokePaint.strokeWidth = 4f * dp
        tmp.set(r.left - 5f * dp, r.top - 5f * dp, r.right + 5f * dp, r.bottom + 5f * dp)
        canvas.drawRoundRect(tmp, cornerRadius + 5f * dp, cornerRadius + 5f * dp, strokePaint)
    }

    private fun drawRipple(canvas: Canvas, s: Slot, p: Float, accent: Int) {
        val eased = 1f - (1f - p) * (1f - p)          // ease-out
        val radius = s.maxRadius * eased + 2f * dp
        fillPaint.color = withAlpha(accent, 0.45f * (1f - p))

        val save = canvas.save()
        clipPath.rewind()
        clipPath.addRoundRect(s.rect, cornerRadius, cornerRadius, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.drawCircle(s.cx, s.cy, radius, fillPaint)
        canvas.restoreToCount(save)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val MAX_SLOTS = 16
        const val RIPPLE_MS = 320L
        const val GLOW_IN_MS = 40L
        const val GLOW_OUT_MS = 180L
    }
}
