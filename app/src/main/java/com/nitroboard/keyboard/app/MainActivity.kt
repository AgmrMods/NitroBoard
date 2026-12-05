package com.nitroboard.keyboard.app

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.nitroboard.keyboard.R
import com.nitroboard.keyboard.core.HapticLevel
import com.nitroboard.keyboard.core.HapticManager
import com.nitroboard.keyboard.core.ImeHelper
import com.nitroboard.keyboard.core.InteractionSettings
import com.nitroboard.keyboard.core.KeyboardPrefs
import com.nitroboard.keyboard.core.SoundKind
import com.nitroboard.keyboard.core.SoundManager
import com.nitroboard.keyboard.databinding.ActivityMainBinding
import com.nitroboard.keyboard.rgb.RgbEffect
import com.nitroboard.keyboard.rgb.RgbMath
import com.nitroboard.keyboard.rgb.RgbSettings
import com.nitroboard.keyboard.rgb.RgbThemes
import com.nitroboard.keyboard.theme.KeyboardTheme
import com.nitroboard.keyboard.theme.NitroThemes
import com.nitroboard.keyboard.theme.ThemeManager
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var themeManager: ThemeManager
    private lateinit var prefs: KeyboardPrefs

    // Etkileşim ayarları önizlemesi (ses / titreşim). Yalnızca ihtiyaç olunca kurulur.
    private var previewSound: SoundManager? = null
    private var previewHaptic: HapticManager? = null
    private var hapticSupported = true
    private var volumeDragging = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        themeManager = ThemeManager(this)
        prefs = KeyboardPrefs(this)

        applyTabletWidth()
        setupActions()
        buildThemeList()
        setupInteractionSettings()
        setupRgbSettings()
    }

    override fun onDestroy() {
        previewSound?.release()
        previewSound = null
        previewHaptic = null
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refreshStatus()
    }

    /** Tablet gibi geniş ekranlarda içeriği ortalanmış, sınırlı genişlikte tutar. */
    private fun applyTabletWidth() {
        val maxWidth = resources.getDimensionPixelSize(R.dimen.content_max_width)
        if (resources.displayMetrics.widthPixels > maxWidth) {
            val lp = binding.contentRoot.layoutParams as FrameLayout.LayoutParams
            lp.width = maxWidth
            lp.gravity = Gravity.CENTER_HORIZONTAL
            binding.contentRoot.layoutParams = lp
        }
    }

    private fun setupActions() {
        binding.btnEnable.setOnClickListener { openImeSettings() }
        binding.btnImeSettings.setOnClickListener { openImeSettings() }

        binding.btnSelect.setOnClickListener {
            if (ImeHelper.isEnabled(this)) {
                ImeHelper.showPicker(this)
            } else {
                Toast.makeText(this, R.string.toast_enable_first, Toast.LENGTH_SHORT).show()
                openImeSettings()
            }
        }

        binding.btnAppInfo.setOnClickListener {
            if (!ImeHelper.openAppDetails(this)) showSettingsError()
        }
    }

    private fun openImeSettings() {
        if (!ImeHelper.openInputMethodSettings(this)) showSettingsError()
    }

    private fun showSettingsError() {
        Toast.makeText(this, R.string.toast_settings_error, Toast.LENGTH_SHORT).show()
    }

    // ---------- Durum ----------

    private fun refreshStatus() {
        val enabled = ImeHelper.isEnabled(this)
        val isDefault = enabled && ImeHelper.isDefault(this)

        val ok = color(R.color.nitro_ok)
        val warn = color(R.color.nitro_warn)
        val off = color(R.color.nitro_red)

        binding.dotStep1.backgroundTintList = ColorStateList.valueOf(if (enabled) ok else off)
        binding.tvStep1.setText(if (enabled) R.string.step1_done else R.string.step1_todo)
        binding.dotStep2.backgroundTintList = ColorStateList.valueOf(if (isDefault) ok else off)
        binding.tvStep2.setText(if (isDefault) R.string.step2_done else R.string.step2_todo)

        when {
            isDefault -> {
                binding.tvStatusTitle.setText(R.string.status_ready)
                binding.tvStatusTitle.setTextColor(ok)
                binding.tvStatusDesc.setText(R.string.status_ready_desc)
            }
            enabled -> {
                binding.tvStatusTitle.setText(R.string.status_almost)
                binding.tvStatusTitle.setTextColor(warn)
                binding.tvStatusDesc.setText(R.string.status_almost_desc)
            }
            else -> {
                binding.tvStatusTitle.setText(R.string.status_setup)
                binding.tvStatusTitle.setTextColor(off)
                binding.tvStatusDesc.setText(R.string.status_setup_desc)
            }
        }
    }

    // ---------- Tema ----------

    private fun buildThemeList() {
        val list = binding.themeList
        list.removeAllViews()
        val selected = themeManager.current()

        NitroThemes.all.forEach { theme ->
            val isSelected = theme.id == selected.id
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(
                    fill = color(R.color.nitro_surface_alt),
                    stroke = if (isSelected) color(R.color.nitro_red) else 0x00000000,
                    strokeDp = 1,
                    radiusDp = 12
                )
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(10) }
                setOnClickListener {
                    themeManager.select(theme.id)
                    buildThemeList()
                }
            }

            listOf(theme.background, theme.keyNormal, theme.accent).forEach { swatchColor ->
                row.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(swatchColor)
                        setStroke(dp(1), 0x55FFFFFF)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(4) }
                })
            }

            row.addView(TextView(this).apply {
                text = theme.name
                setTextColor(color(R.color.nitro_text))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    .apply { marginStart = dp(10) }
            })

            if (isSelected) {
                row.addView(TextView(this).apply {
                    setText(R.string.theme_active)
                    setTextColor(color(R.color.nitro_red))
                    textSize = 12f
                    letterSpacing = 0.15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                })
            }

            list.addView(row)
        }

        refreshPreview(selected)
    }

    /** Seçili temanın küçük klavye önizlemesi. */
    private fun refreshPreview(theme: KeyboardTheme) {
        val preview = binding.themePreview
        preview.removeAllViews()
        preview.background = rounded(theme.background, theme.accent, 1, 14)
        preview.setPadding(dp(6), dp(6), dp(6), dp(6))

        listOf("N", "I", "T", "R", "O", "↵").forEachIndexed { index, label ->
            val isAccent = index == 5
            preview.addView(TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(if (isAccent) theme.accentText else theme.keyText)
                background = rounded(
                    if (isAccent) theme.accent else theme.keyNormal,
                    theme.keyStroke, 1, 8
                )
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                }
            })
        }
    }

    // ---------- Etkileşim ayarları (Aşama 3) ----------

    private fun setupInteractionSettings() {
        val s = prefs.interaction
        hapticSupported = hapticPreview().isSupported

        binding.swKeyAnimations.isChecked = s.keyAnimations
        binding.swTouchEffects.isChecked = s.touchEffects
        binding.swSound.isChecked = s.sound
        binding.swHaptic.isChecked = s.haptic && hapticSupported
        binding.seekVolume.progress = s.volume
        binding.tvVolume.text = percent(s.volume)

        // Dinleyiciler başlangıç değerleri atandıktan SONRA bağlanır.
        binding.swKeyAnimations.setOnCheckedChangeListener { _, on -> prefs.keyAnimations = on }
        binding.swTouchEffects.setOnCheckedChangeListener { _, on -> prefs.touchEffects = on }
        binding.swSound.setOnCheckedChangeListener { _, on ->
            prefs.soundEnabled = on
            if (on) soundPreview().prepare()
            updateInteractionEnabledStates()
        }
        binding.swHaptic.setOnCheckedChangeListener { _, on ->
            prefs.hapticEnabled = on
            updateInteractionEnabledStates()
            if (on) hapticPreview().tick(prefs.hapticLevel)
        }

        binding.seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                binding.tvVolume.text = percent(progress)
                // Klavye/erişilebilirlik ile değişirse (sürükleme yok) hemen kaydet.
                if (fromUser && !volumeDragging) commitVolume(progress)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                volumeDragging = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                volumeDragging = false
                commitVolume(bar.progress)
            }
        })

        buildHapticLevelChips()
        if (s.sound) soundPreview().prepare()
        updateInteractionEnabledStates()
    }

    private fun commitVolume(progress: Int) {
        prefs.volume = progress
        previewClick()
    }

    private fun previewClick() {
        if (!prefs.soundEnabled) return
        soundPreview().play(SoundKind.CLICK, InteractionSettings.volumeToGain(prefs.volume))
    }

    private fun soundPreview(): SoundManager =
        previewSound ?: SoundManager(this).also { previewSound = it }

    private fun hapticPreview(): HapticManager =
        previewHaptic ?: HapticManager(this).also { previewHaptic = it }

    /** Bağımlı kontroller: ses kapalıyken ses seviyesi, titreşim kapalıyken yoğunluk soluk ve dokunulamaz. */
    private fun updateInteractionEnabledStates() {
        val soundOn = binding.swSound.isChecked
        setGroupEnabled(binding.volumeGroup, soundOn)

        binding.swHaptic.isEnabled = hapticSupported
        binding.tvHapticUnsupported.visibility = if (hapticSupported) View.GONE else View.VISIBLE
        setGroupEnabled(binding.hapticLevelGroup, hapticSupported && binding.swHaptic.isChecked)
    }

    private fun setGroupEnabled(group: ViewGroup, enabled: Boolean) {
        group.alpha = if (enabled) 1f else 0.4f
        setEnabledRecursive(group, enabled)
    }

    private fun setEnabledRecursive(view: View, enabled: Boolean) {
        view.isEnabled = enabled
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) setEnabledRecursive(view.getChildAt(i), enabled)
        }
    }

    private fun buildHapticLevelChips() {
        val container = binding.hapticLevels
        container.removeAllViews()
        val selected = prefs.hapticLevel
        val labels = mapOf(
            HapticLevel.LIGHT to R.string.fx_level_light,
            HapticLevel.MEDIUM to R.string.fx_level_medium,
            HapticLevel.STRONG to R.string.fx_level_strong
        )

        HapticLevel.values().forEach { level ->
            val isSelected = level == selected
            container.addView(TextView(this).apply {
                setText(labels.getValue(level))
                gravity = Gravity.CENTER
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(color(if (isSelected) R.color.nitro_text else R.color.nitro_text_muted))
                background = rounded(
                    fill = if (isSelected) color(R.color.nitro_red_stroke) else color(R.color.nitro_surface_alt),
                    stroke = if (isSelected) color(R.color.nitro_red) else 0x00000000,
                    strokeDp = 1,
                    radiusDp = 10
                )
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    marginEnd = if (level == HapticLevel.STRONG) 0 else dp(8)
                }
                setOnClickListener {
                    if (!isEnabled) return@setOnClickListener
                    prefs.hapticLevel = level
                    buildHapticLevelChips()
                    updateInteractionEnabledStates()
                    hapticPreview().tick(level)
                }
            })
        }
    }

    private fun percent(value: Int) = "%$value"

    // ---------- RGB ayarları (Aşama 4) ----------

    private var rgbNow = RgbSettings()
    private var customHue = 0f
    private var customSat = 1f

    private fun setupRgbSettings() {
        rgbNow = prefs.rgb
        val hsv = FloatArray(3)
        RgbMath.rgbToHsv(rgbNow.customColor, hsv)
        customHue = hsv[0]
        customSat = hsv[1]

        // Başlangıç değerleri dinleyiciler bağlanmadan ÖNCE atanır.
        binding.swRgb.isChecked = rgbNow.enabled
        binding.swRgbWave.isChecked = rgbNow.pressWave
        binding.swRgbPerf.isChecked = rgbNow.performanceMode
        binding.seekRgbSpeed.progress = rgbNow.speed - 1
        binding.seekRgbBrightness.progress = rgbNow.brightness - RgbSettings.MIN_BRIGHTNESS
        binding.seekHue.progress = customHue.roundToInt().coerceIn(0, 360)
        binding.seekSat.progress = (customSat * 100f).roundToInt().coerceIn(0, 100)
        binding.tvRgbSpeed.text = (rgbNow.speed).toString()
        binding.tvRgbBrightness.text = percent(rgbNow.brightness)
        binding.tvHue.text = "${binding.seekHue.progress}°"
        binding.tvSat.text = percent(binding.seekSat.progress)

        binding.seekHue.progressDrawable = gradientTrack(
            intArrayOf(0, 60, 120, 180, 240, 300, 360).map { RgbMath.hsvToRgb(it.toFloat(), 1f, 1f) }.toIntArray()
        )
        updateCustomPreview()

        binding.swRgb.setOnCheckedChangeListener { _, on ->
            prefs.rgbEnabled = on
            refreshRgb()
        }
        binding.swRgbWave.setOnCheckedChangeListener { _, on ->
            prefs.rgbPressWave = on
            refreshRgb()
        }
        binding.swRgbPerf.setOnCheckedChangeListener { _, on ->
            prefs.rgbPerformance = on
            refreshRgb()
        }

        onSeek(binding.seekRgbSpeed,
            live = { p ->
                binding.tvRgbSpeed.text = (p + 1).toString()
                binding.rgbPreview.updateSettings(rgbNow.copy(speed = p + 1))
            },
            commit = { p -> prefs.rgbSpeed = p + 1; refreshRgb() })

        onSeek(binding.seekRgbBrightness,
            live = { p ->
                val b = p + RgbSettings.MIN_BRIGHTNESS
                binding.tvRgbBrightness.text = percent(b)
                binding.rgbPreview.updateSettings(rgbNow.copy(brightness = b))
            },
            commit = { p -> prefs.rgbBrightness = p + RgbSettings.MIN_BRIGHTNESS; refreshRgb() })

        onSeek(binding.seekHue,
            live = { p ->
                customHue = p.toFloat()
                binding.tvHue.text = "$p°"
                updateCustomPreview()
                previewCustom()
            },
            commit = { commitCustom() })

        onSeek(binding.seekSat,
            live = { p ->
                customSat = p / 100f
                binding.tvSat.text = percent(p)
                updateCustomPreview()
                previewCustom()
            },
            commit = { commitCustom() })

        refreshRgb()
    }

    /** Ayarları prefs'ten yeniden okur; önizlemeyi ve seçim görünümlerini günceller. */
    private fun refreshRgb() {
        rgbNow = prefs.rgb
        binding.rgbPreview.updateSettings(rgbNow)
        buildRgbThemeChips()
        buildRgbEffectChips()
        buildRgbSwatches()
        setGroupEnabled(binding.rgbGroup, rgbNow.enabled)
    }

    private fun customColor(): Int = RgbMath.hsvToRgb(customHue, customSat, 1f)

    private fun previewCustom() {
        binding.rgbPreview.updateSettings(rgbNow.copy(themeId = RgbThemes.CUSTOM_ID, customColor = customColor()))
    }

    private fun commitCustom() {
        prefs.rgbCustomColor = customColor()
        prefs.rgbThemeId = RgbThemes.CUSTOM_ID
        refreshRgb()
    }

    private fun updateCustomPreview() {
        val c = customColor()
        binding.viewCustomColor.background = GradientDrawable().apply {
            setColor(c)
            cornerRadius = dp(10).toFloat()
            setStroke(dp(1), 0x55FFFFFF)
        }
        binding.tvCustomHex.text = String.format("#%06X", c and 0xFFFFFF)
        binding.seekSat.progressDrawable = gradientTrack(
            intArrayOf(0xFFFFFFFFL.toInt(), RgbMath.hsvToRgb(customHue, 1f, 1f))
        )
    }

    private fun gradientTrack(colors: IntArray): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors).apply {
            cornerRadius = dp(5).toFloat()
            setSize(-1, dp(10))
        }

    /** Sürüklerken canlı önizleme ([live]); parmak kalkınca (veya klavyeyle) kaydet ([commit]). */
    private fun onSeek(bar: SeekBar, live: (Int) -> Unit, commit: (Int) -> Unit) {
        var dragging = false
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                live(progress)
                if (!dragging) commit(progress)
            }

            override fun onStartTrackingTouch(b: SeekBar) {
                dragging = true
            }

            override fun onStopTrackingTouch(b: SeekBar) {
                dragging = false
                commit(b.progress)
            }
        })
    }

    private fun buildRgbThemeChips() {
        val chips = ArrayList<View>()
        RgbThemes.presets.forEach { t ->
            val selected = rgbNow.themeId == t.id
            chips.add(rgbChip(t.name, t.palette.toIntArray(), selected, t.palette[0]) {
                prefs.rgbThemeId = t.id
                refreshRgb()
            })
        }
        val customSelected = rgbNow.themeId == RgbThemes.CUSTOM_ID
        chips.add(rgbChip(getString(R.string.rgb_custom_theme), intArrayOf(rgbNow.customColor), customSelected, rgbNow.customColor) {
            prefs.rgbThemeId = RgbThemes.CUSTOM_ID
            refreshRgb()
        })
        fillGrid(binding.rgbThemes, chips, 2)
    }

    private fun buildRgbEffectChips() {
        val accent = RgbThemes.primaryColor(rgbNow)
        val chips = RgbEffect.values().map { e ->
            rgbChip(e.title, null, rgbNow.effect == e, accent) {
                prefs.rgbEffect = e
                refreshRgb()
            }
        }
        fillGrid(binding.rgbEffects, chips, 2)
    }

    private fun buildRgbSwatches() {
        val chips = RgbThemes.swatches.map { c ->
            val selected = rgbNow.themeId == RgbThemes.CUSTOM_ID && (rgbNow.customColor and 0xFFFFFF) == (c and 0xFFFFFF)
            View(this).apply {
                background = GradientDrawable().apply {
                    setColor(c)
                    cornerRadius = dp(12).toFloat()
                    setStroke(if (selected) dp(3) else dp(1), if (selected) 0xFFFFFFFFL.toInt() else 0x55FFFFFF)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (!isEnabled) return@setOnClickListener
                    RgbMath.rgbToHsv(c, hsvTmp)
                    customHue = hsvTmp[0]
                    customSat = hsvTmp[1]
                    binding.seekHue.progress = customHue.roundToInt().coerceIn(0, 360)
                    binding.seekSat.progress = (customSat * 100f).roundToInt().coerceIn(0, 100)
                    binding.tvHue.text = "${binding.seekHue.progress}°"
                    binding.tvSat.text = percent(binding.seekSat.progress)
                    prefs.rgbCustomColor = c
                    prefs.rgbThemeId = RgbThemes.CUSTOM_ID
                    updateCustomPreview()
                    refreshRgb()
                }
            }
        }
        fillGrid(binding.rgbSwatches, chips, 6, fixedHeightDp = 40, gapDp = 6)
    }

    private val hsvTmp = FloatArray(3)

    private fun rgbChip(label: String, swatch: IntArray?, selected: Boolean, accent: Int, onClick: () -> Unit): View {
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(44)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(
                fill = if (selected) RgbMath.withAlpha(accent, 0.18f) else color(R.color.nitro_surface_alt),
                stroke = if (selected) accent else 0x00000000,
                strokeDp = 1,
                radiusDp = 10
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { if (isEnabled) onClick() }
        }
        if (swatch != null) {
            chip.addView(View(this).apply {
                background = if (swatch.size > 1) {
                    GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, swatch).apply { cornerRadius = dp(3).toFloat() }
                } else {
                    GradientDrawable().apply { setColor(swatch[0]); cornerRadius = dp(3).toFloat() }
                }
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(10)).apply { marginEnd = dp(8) }
            })
        }
        chip.addView(TextView(this).apply {
            text = label
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(color(if (selected) R.color.nitro_text else R.color.nitro_text_muted))
        })
        return chip
    }

    /** [items] öğelerini [cols] sütunlu bir ızgaraya dizer. */
    private fun fillGrid(
        container: LinearLayout,
        items: List<View>,
        cols: Int,
        fixedHeightDp: Int = 0,
        gapDp: Int = 8
    ) {
        container.removeAllViews()
        var i = 0
        while (i < items.size) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(gapDp) }
            }
            for (c in 0 until cols) {
                val item = items.getOrNull(i + c)
                val h = if (fixedHeightDp > 0) dp(fixedHeightDp) else ViewGroup.LayoutParams.WRAP_CONTENT
                val lp = LinearLayout.LayoutParams(0, h, 1f).apply {
                    if (c < cols - 1) marginEnd = dp(gapDp)
                }
                if (item != null) row.addView(item, lp) else row.addView(View(this), lp)
            }
            container.addView(row)
            i += cols
        }
    }

    // ---------- Yardımcılar ----------

    private fun color(id: Int): Int = ContextCompat.getColor(this, id)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun rounded(fill: Int, stroke: Int, strokeDp: Int, radiusDp: Int) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(strokeDp), stroke)
        }
}
