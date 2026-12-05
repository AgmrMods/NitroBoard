package com.nitroboard.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.DimenRes
import com.nitroboard.keyboard.R
import com.nitroboard.keyboard.core.InteractionSettings
import com.nitroboard.keyboard.rgb.KeyScaleSource
import com.nitroboard.keyboard.rgb.RgbLightDrawable
import com.nitroboard.keyboard.rgb.RgbSettings
import com.nitroboard.keyboard.rgb.RgbThemes
import com.nitroboard.keyboard.theme.KeyboardTheme
import java.util.Locale

/**
 * Klavyenin görünümü. Yalnızca çizim ve dokunma işini yapar;
 * ne yazılacağına [Listener] (IME servisi) karar verir.
 *
 * Performans: tuş görünümleri yalnızca düzen/tema/ekran boyutu değişince yeniden kurulur.
 * Shift gibi durum değişimlerinde sadece etiketler ve renkler güncellenir.
 *
 * Aşama 3: tuş animasyonları (küçülme + neon parlama), ripple efekti, ses ve titreşim geri bildirimi.
 * Efektler tek bir [TouchFxDrawable] katmanında çizilir; ses/titreşim [Feedback] ile servise devredilir.
 *
 * Aşama 4: RGB neon aydınlatma. [RgbLightDrawable] tuşların neon kenarlığını, parıltısını ve üst şeridi
 * GERÇEK klavye görünümünde çizer; efekt döngüsü yalnızca klavye görünürken ve gerektiğinde çalışır.
 */
class NitroKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    interface Listener {
        fun onKeyPressed(key: KeyModel)
    }

    /** Ses ve titreşim geri bildirimi; tuşa basıldığı anda (ACTION_DOWN) çağrılır. */
    interface Feedback {
        fun onKeyDown(type: KeyType)
        fun onLongPress()
    }

    var listener: Listener? = null
    var feedback: Feedback? = null

    /** Animasyon / dokunma efekti ayarları. Bellekte tutulur; tuşa basarken disk okunmaz. */
    var settings: InteractionSettings = InteractionSettings()
        set(value) {
            field = value
            if (!value.keyAnimations) resetKeyScales()
            if (!value.keyAnimations && !value.touchEffects) fx.clear()
        }

    private class KeyHolder(val model: KeyModel, val view: TextView) {
        var shownLabel: String? = null
        var shownAccent: Boolean? = null
    }

    private data class StyleKey(
        val fill: Int,
        val pressed: Int,
        val stroke: Int,
        val neon: Int,
        val radius: Float,
        val strokeWidth: Int
    )

    private val uiHandler = Handler(Looper.getMainLooper())
    private var repeatTask: Runnable? = null
    private var longPressTask: Runnable? = null
    private var longPressOwner: View? = null
    private var altPopup: AltPopup? = null
    private var lastRawX = 0f
    private var downRawX = 0f
    private var longPressConsumed: View? = null

    private val holders = ArrayList<KeyHolder>(64)
    private val styleCache = HashMap<StyleKey, Drawable.ConstantState>()
    private var headerMode: TextView? = null

    private var builtRows: List<List<KeyModel>>? = null
    private var builtTheme: KeyboardTheme? = null
    private var builtKeyHeight = -1

    private var curShift = ShiftState.OFF
    private var curLayer = KeyboardLayer.LETTERS
    private var curLocale: Locale = TURKISH_LOCALE

    private val fx = TouchFxDrawable(resources.displayMetrics.density)
    private val pressInterpolator = DecelerateInterpolator()

    private class RenderArgs(
        val rows: List<List<KeyModel>>,
        val theme: KeyboardTheme,
        val shift: ShiftState,
        val layer: KeyboardLayer,
        val enterLabel: String,
        val language: KeyboardLanguage
    )

    private var lastArgs: RenderArgs? = null

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    private val light = RgbLightDrawable(
        resources.displayMetrics.density,
        powerSaveProbe = { powerManager?.isPowerSaveMode == true }
    )
    private var lightingAllowed = true

    /** RGB ayarları. Değişince klavye yeniden kurulmadan (gerekmedikçe) anında uygulanır. */
    var rgb: RgbSettings = RgbSettings()
        set(value) {
            field = value
            light.configure(value)
            // Temel tema (siyah zemin, saydam tuş kenarlığı) RGB açık/kapalıya ve ana renge bağlıdır.
            lastArgs?.let { a -> render(a.rows, a.theme, a.shift, a.layer, a.enterLabel, a.language) }
            syncLighting()
        }

    /** Servis: klavye penceresi gösterildi/gizlendi. Gizliyken RGB döngüsü tamamen durur. */
    fun setLightingAllowed(allowed: Boolean) {
        lightingAllowed = allowed
        syncLighting()
    }

    private fun syncLighting() {
        // View kurulurken (alanlar hazır olmadan) çağrılabilir; bağlı değilken yapacak iş yok.
        if (!isAttachedToWindow) return
        light.setActive(
            lightingAllowed && rgb.enabled && isAttachedToWindow &&
                windowVisibility == View.VISIBLE && isShown
        )
    }

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        // Efekt katmanı tuşların ÜSTÜNE çizilir; düzeni etkilemez, ek View yaratmaz.
        // RGB katmanı önce eklenir (altta), dokunma efektleri onun üstüne çizilir.
        overlay.add(light)
        overlay.add(fx)
        light.scaleSource = object : KeyScaleSource {
            override fun scaleAt(index: Int): Float =
                if (index < holders.size) holders[index].view.scaleX else 1f
        }
        light.configure(rgb)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        fx.setBounds(0, 0, w, h)
        light.setBounds(0, 0, w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        updateLightGeometry()
    }

    /** Tuş konumlarını RGB katmanına bildirir (yalnızca yerleşim değişince çalışır). */
    private fun updateLightGeometry() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0 || holders.isEmpty()) return
        light.beginKeys(holders.size, w.toFloat(), h.toFloat())
        for (i in holders.indices) {
            val v = holders[i].view
            val row = v.parent as? View
            val ox = (row?.left ?: 0) + v.left
            val oy = (row?.top ?: 0) + v.top
            light.setKey(i, ox.toFloat(), oy.toFloat(), (ox + v.width).toFloat(), (oy + v.height).toFloat())
        }
        light.endKeys()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncLighting()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncLighting()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncLighting()
    }

    fun render(
        rows: List<List<KeyModel>>,
        baseTheme: KeyboardTheme,
        shift: ShiftState,
        layer: KeyboardLayer,
        enterLabel: String,
        language: KeyboardLanguage = KeyboardLanguage.TR
    ) {
        lastArgs = RenderArgs(rows, baseTheme, shift, layer, enterLabel, language)
        val theme = RgbThemes.effectiveKeyboardTheme(baseTheme, rgb)
        curShift = shift
        curLayer = layer
        curLocale = language.locale

        val keyHeight = computeKeyHeight(rows.size)
        if (rows !== builtRows || theme != builtTheme || keyHeight != builtKeyHeight) {
            rebuild(rows, theme, keyHeight)
        }
        updateKeys(theme, enterLabel)
        updateHeader(theme, language)
    }

    /** Açık alternatif penceresini ve tekrarlayan görevleri temizler. */
    fun cancelTransient() {
        stopRepeat()
        cancelLongPressTask()
        dismissPopup()
        fx.clear()
        resetKeyScales()
    }

    // ---------- Yapı ----------

    private fun rebuild(rows: List<List<KeyModel>>, theme: KeyboardTheme, keyHeight: Int) {
        cancelTransient()
        removeAllViews()
        holders.clear()
        light.clearKeys()
        styleCache.clear()
        builtRows = rows
        builtTheme = theme
        builtKeyHeight = keyHeight
        fx.setStyle(theme.accent, resources.getDimension(R.dimen.key_corner))

        setBackgroundColor(theme.background)
        setPadding(0, 0, 0, px(R.dimen.keyboard_bottom_padding))

        addView(buildNeonLine(theme))
        addView(buildHeader(theme))
        rows.forEach { addView(buildRow(it, theme, keyHeight)) }
    }

    /**
     * Tuş yüksekliğini ekran boyutuna göre ölçekler: klavye ekranın makul bir oranını kaplar.
     * Sonuç, dimens (telefon/tablet/yatay) değerinin 0.85x–1.3x aralığında tutulur.
     */
    private fun computeKeyHeight(rowCount: Int): Int {
        val base = px(R.dimen.key_height)
        val cfg = resources.configuration
        val landscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
        val tablet = cfg.smallestScreenWidthDp >= 600
        val fraction = when {
            tablet && landscape -> 0.40f
            tablet -> 0.30f
            landscape -> 0.52f
            else -> 0.38f
        }
        val margin = px(R.dimen.key_margin)
        val chrome = dp(2) + px(R.dimen.keyboard_header_height) + px(R.dimen.keyboard_bottom_padding)
        val budget = resources.displayMetrics.heightPixels * fraction - chrome
        val perRow = (budget / rowCount - margin * 2).toInt()
        return perRow.coerceIn((base * 0.85f).toInt(), (base * 1.3f).toInt())
    }

    private fun buildNeonLine(theme: KeyboardTheme): View = View(context).apply {
        // RGB açıkken şeridi RGB katmanı çizer (gradyan); alttaki çizgi siyah kalır.
        setBackgroundColor(if (rgb.enabled) 0xFF000000L.toInt() else theme.accent)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(2))
    }

    private fun buildHeader(theme: KeyboardTheme): View {
        val side = px(R.dimen.keyboard_side_padding) * 2
        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(side, 0, side, 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, px(R.dimen.keyboard_header_height))
        }

        header.addView(TextView(context).apply {
            text = "⚡ NITROBOARD"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.15f
            setTextColor(theme.accent)
            setShadowLayer(8f, 0f, 0f, theme.accent)
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val mode = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.1f
            setTextColor(theme.keyTextMuted)
        }
        headerMode = mode
        header.addView(mode, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

        return header
    }

    private fun updateHeader(theme: KeyboardTheme, language: KeyboardLanguage) {
        val mode = when (curLayer) {
            KeyboardLayer.LETTERS -> "ABC"
            KeyboardLayer.SYMBOLS -> "123"
            KeyboardLayer.SYMBOLS_ALT -> "#+="
        }
        val shiftText = if (curLayer != KeyboardLayer.LETTERS) "" else when (curShift) {
            ShiftState.OFF -> ""
            ShiftState.ON -> " · ⇧"
            ShiftState.CAPS -> " · CAPS"
        }
        headerMode?.text = "${language.code} · $mode$shiftText"
        headerMode?.setTextColor(theme.keyTextMuted)
    }

    private fun buildRow(keys: List<KeyModel>, theme: KeyboardTheme, keyHeight: Int): View {
        val margin = px(R.dimen.key_margin)
        val side = px(R.dimen.keyboard_side_padding)
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            layoutParams = LayoutParams(
                LayoutParams.MATCH_PARENT,
                keyHeight + margin * 2
            ).apply { setMargins(side, 0, side, 0) }
        }
        keys.forEach { key ->
            row.addView(
                if (key.type == KeyType.SPACER) buildSpacer(key)
                else buildKey(key, keyHeight, margin)
            )
        }
        return row
    }

    private fun buildSpacer(key: KeyModel): View = View(context).apply {
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, key.weight)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildKey(key: KeyModel, keyHeight: Int, margin: Int): View {
        val normalSize = minOf(resources.getDimension(R.dimen.key_text_size), keyHeight * 0.5f)
        val specialSize = minOf(resources.getDimension(R.dimen.key_text_size_special), keyHeight * 0.4f)

        val tv = TextView(context).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(
                TypedValue.COMPLEX_UNIT_PX,
                when (key.type) {
                    KeyType.SPACE -> specialSize * 0.7f
                    KeyType.CHARACTER -> normalSize
                    else -> specialSize
                }
            )
            if (key.type == KeyType.SPACE) letterSpacing = 0.25f
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, key.weight)
                .apply { setMargins(margin, margin, margin, margin) }
            setOnTouchListener { v, event -> handleTouch(v, event, key) }
        }
        holders.add(KeyHolder(key, tv))
        return tv
    }

    // ---------- Durum güncelleme (yeniden kurmadan) ----------

    private fun updateKeys(theme: KeyboardTheme, enterLabel: String) {
        val shifted = curLayer == KeyboardLayer.LETTERS && curShift != ShiftState.OFF
        for (h in holders) {
            val key = h.model
            val label = when (key.type) {
                KeyType.CHARACTER -> if (shifted) key.label.uppercase(curLocale) else key.label
                KeyType.SPACE -> "NITROBOARD"
                KeyType.ENTER -> enterLabel
                KeyType.SHIFT -> if (curShift == ShiftState.CAPS) "⇪" else "⇧"
                else -> key.label
            }
            if (label != h.shownLabel) {
                h.view.text = label
                h.shownLabel = label
            }

            val accent = when (key.type) {
                KeyType.ENTER -> true
                KeyType.SHIFT -> shifted
                else -> false
            }
            if (accent != h.shownAccent) {
                val (bg, fg) = colorsFor(key, accent, theme)
                h.view.background = keyBackground(bg, theme)
                h.view.setTextColor(fg)
                h.shownAccent = accent
            }
        }
    }

    private fun colorsFor(key: KeyModel, accent: Boolean, theme: KeyboardTheme): Pair<Int, Int> = when {
        key.type == KeyType.ENTER -> theme.accent to theme.accentText
        key.type == KeyType.SHIFT && accent -> theme.accent to theme.accentText
        key.type == KeyType.CHARACTER -> theme.keyNormal to theme.keyText
        key.type == KeyType.SPACE -> theme.keyNormal to theme.keyTextMuted
        key.type == KeyType.LANGUAGE -> theme.keySpecial to theme.accent
        else -> theme.keySpecial to theme.keyText
    }

    // ---------- Neon tuş çizimi (paylaşılan önbellek) ----------

    private fun keyBackground(fill: Int, theme: KeyboardTheme): Drawable {
        val style = StyleKey(
            fill = fill,
            pressed = theme.keyPressed,
            stroke = theme.keyStroke,
            neon = theme.accent,
            radius = resources.getDimension(R.dimen.key_corner),
            strokeWidth = (resources.displayMetrics.density * 1.5f).toInt().coerceAtLeast(1)
        )
        val state = styleCache.getOrPut(style) { buildKeyDrawable(style).constantState!! }
        return state.newDrawable(resources)
    }

    private fun buildKeyDrawable(s: StyleKey): StateListDrawable {
        fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
            setColor(fill)
            cornerRadius = s.radius
            setStroke(s.strokeWidth, stroke)
        }
        return StateListDrawable().apply {
            // Basılıyken kenarlık tam neon parlaklığa çıkar.
            addState(intArrayOf(android.R.attr.state_pressed), shape(s.pressed, s.neon))
            addState(intArrayOf(), shape(s.fill, s.stroke))
        }
    }

    // ---------- Dokunma ----------

    private fun handleTouch(v: View, event: MotionEvent, key: KeyModel): Boolean {
        lastRawX = event.rawX
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                v.isPressed = true
                pressVisual(v, event)
                feedback?.onKeyDown(key.type)
                downRawX = event.rawX
                if (longPressConsumed === v) longPressConsumed = null
                if (key.type == KeyType.DELETE) {
                    listener?.onKeyPressed(key)
                    startRepeat(key)
                } else {
                    // Başka bir tuşa basıldı: takılı kalmış Backspace tekrarı yazılanı silmesin.
                    stopRepeat()
                    if (key.type == KeyType.SHIFT || key.alts.isNotEmpty()) scheduleLongPress(v, key)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val p = altPopup
                if (p != null && p.owner === v && movedEnough(event.rawX)) p.update(event.rawX)
            }
            MotionEvent.ACTION_UP -> {
                v.isPressed = false
                releaseVisual(v)
                if (key.type == KeyType.DELETE) {
                    stopRepeat()
                } else {
                    if (longPressOwner === v) cancelLongPressTask()
                    val p = altPopup
                    if (longPressConsumed === v) {
                        // Uzun basış zaten işlendi (Caps Lock): bırakınca ikinci olay üretme.
                        longPressConsumed = null
                    } else if (p != null && p.owner === v) {
                        if (movedEnough(event.rawX)) p.update(event.rawX)
                        val choice = p.selectedAlt()
                        dismissPopup()
                        // Parmak kaymadıysa alternatif seçilmez: normal harf yazılır.
                        if (choice != null) emitAlternative(choice) else listener?.onKeyPressed(key)
                    } else {
                        listener?.onKeyPressed(key)
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                v.isPressed = false
                releaseVisual(v)
                stopRepeat()
                if (longPressOwner === v) cancelLongPressTask()
                if (longPressConsumed === v) longPressConsumed = null
                if (altPopup?.owner === v) dismissPopup()
            }
        }
        return true
    }

    // ---------- Animasyon ve dokunma efektleri ----------

    /**
     * Basış: tuş hafifçe küçülür, kırmızı neon parlama ve ripple başlar.
     * Parlama "tuş animasyonları", ripple "dokunma efektleri" ayarına bağlıdır.
     */
    private fun pressVisual(v: View, event: MotionEvent) {
        val s = settings
        if (s.keyAnimations) {
            v.animate()
                .scaleX(PRESS_SCALE).scaleY(PRESS_SCALE)
                .setDuration(PRESS_MS)
                .setInterpolator(pressInterpolator)
                .start()
        }
        // RGB: basılan tuşun anlık rengi + ışık dalgası.
        var rgbColor = 0
        if (rgb.enabled) {
            val idx = indexOfKey(v)
            if (idx >= 0) {
                light.onKeyDown(idx)
                if (idx < light.lighting.count) rgbColor = light.lighting.fullColors[idx]
            }
        }
        if (s.keyAnimations || s.touchEffects) {
            // Tuşun klavye içindeki konumu: satır ofseti + tuş ofseti.
            val row = v.parent as? View
            val ox = (row?.left ?: 0) + v.left
            val oy = (row?.top ?: 0) + v.top
            fx.press(
                owner = v,
                left = ox.toFloat(), top = oy.toFloat(),
                right = (ox + v.width).toFloat(), bottom = (oy + v.height).toFloat(),
                touchX = ox + event.x, touchY = oy + event.y,
                glow = s.keyAnimations, ripple = s.touchEffects,
                color = rgbColor
            )
        }
    }

    private fun indexOfKey(v: View): Int {
        for (i in holders.indices) if (holders[i].view === v) return i
        return -1
    }

    /** Bırakma: tuş orijinal boyutuna döner, parlama söner (ripple kendi süresini tamamlar). */
    private fun releaseVisual(v: View) {
        fx.release(v)
        if (v.scaleX != 1f || v.scaleY != 1f) {
            if (settings.keyAnimations) {
                v.animate()
                    .scaleX(1f).scaleY(1f)
                    .setDuration(RELEASE_MS)
                    .setInterpolator(pressInterpolator)
                    .start()
            } else {
                v.animate().cancel()
                v.scaleX = 1f
                v.scaleY = 1f
            }
        }
    }

    private fun resetKeyScales() {
        for (h in holders) {
            val v = h.view
            if (v.scaleX != 1f || v.scaleY != 1f) {
                v.animate().cancel()
                v.scaleX = 1f
                v.scaleY = 1f
            }
        }
    }

    private fun movedEnough(rawX: Float): Boolean = kotlin.math.abs(rawX - downRawX) > dp(10)

    private fun emitAlternative(alt: String) {
        // Shift durumu serviste uygulanır (aynı CHARACTER yolu).
        listener?.onKeyPressed(KeyModel(label = alt, type = KeyType.CHARACTER, output = alt))
    }

    private fun scheduleLongPress(v: View, key: KeyModel) {
        cancelLongPressTask()
        val task = Runnable {
            longPressTask = null
            longPressOwner = null
            if (key.type == KeyType.SHIFT) {
                longPressConsumed = v
                feedback?.onLongPress()
                listener?.onKeyPressed(KeyModel(label = "⇪", type = KeyType.CAPS_LOCK))
            } else {
                showAlternatives(v, key)
            }
        }
        longPressOwner = v
        longPressTask = task
        uiHandler.postDelayed(task, LONG_PRESS_MS)
    }

    private fun cancelLongPressTask() {
        longPressTask?.let { uiHandler.removeCallbacks(it) }
        longPressTask = null
        longPressOwner = null
    }

    private fun showAlternatives(v: View, key: KeyModel) {
        dismissPopup()
        val popup = AltPopup(v, key.alts.map { it.toString() })
        if (popup.show()) {
            altPopup = popup
            feedback?.onLongPress()
        }
    }

    private fun dismissPopup() {
        altPopup?.dismiss()
        altPopup = null
    }

    private fun startRepeat(key: KeyModel) {
        stopRepeat()
        val task = object : Runnable {
            override fun run() {
                listener?.onKeyPressed(key)
                uiHandler.postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
        repeatTask = task
        uiHandler.postDelayed(task, REPEAT_START_DELAY_MS)
    }

    private fun stopRepeat() {
        repeatTask?.let { uiHandler.removeCallbacks(it) }
        repeatTask = null
    }

    override fun onDetachedFromWindow() {
        cancelTransient()
        light.setActive(false)
        super.onDetachedFromWindow()
    }

    // ---------- Alternatif karakter penceresi ----------

    /** Uzun basınca tuşun üstünde açılan seçim şeridi. Parmak kaydırılarak seçilir, bırakınca yazılır. */
    private inner class AltPopup(val owner: View, private val raw: List<String>) {

        private val theme = builtTheme
        private val shifted = curLayer == KeyboardLayer.LETTERS && curShift != ShiftState.OFF
        private val pad = dp(3)
        private val cellW = maxOf(owner.width, dp(40))
        private val cellH = owner.height + dp(4)
        private val cells = ArrayList<TextView>(raw.size)
        private var window: PopupWindow? = null
        private var contentLeft = 0
        private var selected = -1

        fun show(): Boolean {
            val t = theme ?: return false
            val accent = t.accent
            val content = LinearLayout(context).apply {
                orientation = HORIZONTAL
                setPadding(pad, pad, pad, pad)
                background = GradientDrawable().apply {
                    setColor(t.keySpecial)
                    cornerRadius = resources.getDimension(R.dimen.key_corner)
                    setStroke(dp(2), accent)
                }
            }
            val size = resources.getDimension(R.dimen.key_text_size)
            raw.forEach { alt ->
                val tv = TextView(context).apply {
                    text = if (shifted) alt.uppercase(curLocale) else alt
                    gravity = Gravity.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
                    setTextColor(t.keyText)
                }
                content.addView(tv, LinearLayout.LayoutParams(cellW, cellH))
                cells.add(tv)
            }

            val w = cellW * raw.size + pad * 2
            val h = cellH + pad * 2
            val loc = IntArray(2)
            owner.getLocationOnScreen(loc)
            val screenW = resources.displayMetrics.widthPixels
            val left = (loc[0] + (owner.width - w) / 2).coerceIn(0, maxOf(0, screenW - w))
            contentLeft = left + pad

            val win = PopupWindow(content, w, h, false).apply {
                isTouchable = false          // dokunmalar tuşa gelmeye devam eder
                isClippingEnabled = false    // klavyenin üst satırında pencere dışına taşabilsin
                inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
                elevation = dp(8).toFloat()
            }
            return try {
                win.showAsDropDown(owner, left - loc[0], -(owner.height + h + dp(2)))
                window = win
                true
            } catch (e: WindowManager.BadTokenException) {
                false
            }
        }

        fun update(rawX: Float) {
            val t = theme ?: return
            val idx = ((rawX - contentLeft) / cellW).toInt().coerceIn(0, raw.size - 1)
            if (idx == selected) return
            selected = idx
            cells.forEachIndexed { i, tv ->
                if (i == idx) {
                    tv.background = GradientDrawable().apply {
                        setColor(t.accent)
                        cornerRadius = dp(6).toFloat()
                    }
                    tv.setTextColor(t.accentText)
                } else {
                    tv.background = null
                    tv.setTextColor(t.keyText)
                }
            }
        }

        fun selectedAlt(): String? = raw.getOrNull(selected)

        fun dismiss() {
            window?.dismiss()
            window = null
        }
    }

    // ---------- Yardımcılar ----------

    private fun px(@DimenRes id: Int): Int = resources.getDimensionPixelSize(id)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private companion object {
        const val REPEAT_START_DELAY_MS = 400L
        const val REPEAT_INTERVAL_MS = 45L
        const val LONG_PRESS_MS = 350L

        const val PRESS_SCALE = 0.92f
        const val PRESS_MS = 55L
        const val RELEASE_MS = 110L
    }
}
