package com.nitroboard.keyboard.rgb

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.PowerManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Ayarlar ekranındaki canlı RGB önizlemesi. Gerçek klavyedeki aynı [RgbLightDrawable] motorunu kullanır;
 * dokununca ışık dalgası çıkar. Ekran görünmezken kare döngüsü durur.
 */
class RgbPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val light = RgbLightDrawable(density, powerSaveProbe = { powerManager?.isPowerSaveMode == true })
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFF111114.toInt() }
    private val bgPaint = Paint().apply { color = 0xFF050505.toInt() }
    private val tmp = RectF()
    private var settings = RgbSettings()
    private var rects = FloatArray(0)

    init {
        light.callback = this
        light.setCorner(6f * density)
    }

    override fun verifyDrawable(who: Drawable): Boolean = who === light || super.verifyDrawable(who)

    fun updateSettings(s: RgbSettings) {
        settings = s
        light.configure(s)
        syncActive()
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        light.setBounds(0, 0, w, h)
        layoutKeys(w, h)
    }

    private fun layoutKeys(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        val rows = 3
        val cols = 9
        val pad = 10f * density
        val gap = 6f * density
        val top = pad + 4f * density          // üst neon şeridin altı
        val kw = (w - pad * 2 - gap * (cols - 1)) / cols
        val kh = (h - top - pad - gap * (rows - 1)) / rows
        val count = rows * cols
        if (rects.size != count * 4) rects = FloatArray(count * 4)
        light.beginKeys(count, w.toFloat(), h.toFloat())
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val i = r * cols + c
                val l = pad + c * (kw + gap)
                val t = top + r * (kh + gap)
                rects[i * 4] = l
                rects[i * 4 + 1] = t
                rects[i * 4 + 2] = l + kw
                rects[i * 4 + 3] = t + kh
                light.setKey(i, l, t, l + kw, t + kh)
            }
        }
        light.endKeys()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        val radius = 6f * density
        for (i in 0 until rects.size / 4) {
            tmp.set(rects[i * 4], rects[i * 4 + 1], rects[i * 4 + 2], rects[i * 4 + 3])
            canvas.drawRoundRect(tmp, radius, radius, keyPaint)
        }
        light.draw(canvas)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            var best = -1
            var bestD = Float.MAX_VALUE
            for (i in 0 until rects.size / 4) {
                val cx = (rects[i * 4] + rects[i * 4 + 2]) * 0.5f
                val cy = (rects[i * 4 + 1] + rects[i * 4 + 3]) * 0.5f
                val d = (cx - event.x) * (cx - event.x) + (cy - event.y) * (cy - event.y)
                if (d < bestD) { bestD = d; best = i }
            }
            if (best >= 0) light.onKeyDown(best)
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun syncActive() {
        light.setActive(isAttachedToWindow && windowVisibility == VISIBLE && isShown && settings.enabled)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncActive()
    }

    override fun onDetachedFromWindow() {
        light.setActive(false)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncActive()
    }
}
