package com.nitroboard.keyboard.ime

import android.content.SharedPreferences
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.nitroboard.keyboard.R
import com.nitroboard.keyboard.core.HapticManager
import com.nitroboard.keyboard.core.ImeHelper
import com.nitroboard.keyboard.core.InteractionSettings
import com.nitroboard.keyboard.core.KeyboardPrefs
import com.nitroboard.keyboard.core.SoundManager
import com.nitroboard.keyboard.core.soundKindFor
import com.nitroboard.keyboard.keyboard.KeyModel
import com.nitroboard.keyboard.keyboard.KeyType
import com.nitroboard.keyboard.keyboard.KeyboardLanguage
import com.nitroboard.keyboard.keyboard.KeyboardLayer
import com.nitroboard.keyboard.keyboard.KeyboardLayouts
import com.nitroboard.keyboard.keyboard.NitroKeyboardView
import com.nitroboard.keyboard.keyboard.ShiftController
import com.nitroboard.keyboard.keyboard.ShiftState
import com.nitroboard.keyboard.rgb.RgbSettings
import com.nitroboard.keyboard.theme.ThemeManager

/** NitroBoard'un gerçek Android IME servisi. */
class NitroBoardService : InputMethodService(), NitroKeyboardView.Listener {

    private lateinit var themeManager: ThemeManager
    private lateinit var prefs: KeyboardPrefs
    private var keyboardView: NitroKeyboardView? = null

    private var language = KeyboardLanguage.TR
    private var layer = KeyboardLayer.LETTERS
    private val shiftCtl = ShiftController()
    private val shift: ShiftState get() = shiftCtl.state
    private var lastInputClass = -1
    private var enterLabel = DEFAULT_ENTER_LABEL
    private var wideLayout = false

    // Aşama 3: etkileşim (ses, titreşim, animasyon ayarları)
    private lateinit var sound: SoundManager
    private lateinit var haptic: HapticManager
    private var interaction = InteractionSettings()
    private var prefsListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    // Aşama 4: RGB aydınlatma
    private var rgbListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** Ses ve titreşim, tuşa basıldığı anda (ACTION_DOWN) tetiklenir; ayarlar bellekten okunur. */
    private val feedback = object : NitroKeyboardView.Feedback {
        override fun onKeyDown(type: KeyType) {
            val s = interaction
            if (s.sound) sound.play(soundKindFor(type), s.gain)
            if (s.haptic) haptic.tick(s.hapticLevel)
        }

        override fun onLongPress() {
            val s = interaction
            if (s.haptic) haptic.longPress(s.hapticLevel)
        }
    }

    override fun onCreate() {
        super.onCreate()
        themeManager = ThemeManager(this)
        prefs = KeyboardPrefs(this)
        language = prefs.language
        wideLayout = resources.getBoolean(R.bool.keyboard_wide)

        sound = SoundManager(this)
        haptic = HapticManager(this)
        applyInteraction(prefs.interaction)
        // Ana uygulamada ayar değişince klavye yeniden başlatılmadan anında uygulanır.
        prefsListener = prefs.observeInteraction { applyInteraction(it) }
        // RGB ayarları da klavye açıkken anında uygulanır.
        rgbListener = prefs.observeRgb { applyRgb(it) }
    }

    private fun applyRgb(settings: RgbSettings) {
        keyboardView?.rgb = settings
    }

    private fun applyInteraction(settings: InteractionSettings) {
        interaction = settings
        keyboardView?.settings = settings
        // Ses kapalıyken örnekler bellekte tutulmaz.
        if (settings.sound) sound.prepare() else sound.release()
    }

    override fun onCreateInputView(): View {
        // Ekran döndürülünce Android görünümü yeniden oluşturur; geniş/dar düzen buradan güncellenir.
        wideLayout = resources.getBoolean(R.bool.keyboard_wide)
        val view = NitroKeyboardView(this)
        view.listener = this
        view.feedback = feedback
        view.settings = interaction
        view.rgb = prefs.rgb
        keyboardView = view
        render()
        return view
    }

    /** Yatay modda tam ekran yazma penceresi açılmasın. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)

        val inputClass = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        val classChanged = inputClass != lastInputClass
        lastInputClass = inputClass
        enterLabel = enterLabelFor(info)

        // Aynı alanda yeniden başlatma (restarting) kullanıcının Shift/sayfa durumunu SIFIRLAMAZ.
        if (!restarting || classChanged) {
            layer = when (inputClass) {
                InputType.TYPE_CLASS_NUMBER,
                InputType.TYPE_CLASS_PHONE,
                InputType.TYPE_CLASS_DATETIME -> KeyboardLayer.SYMBOLS
                else -> KeyboardLayer.LETTERS
            }
            shiftCtl.reset()
            applyAutoCapitalization(info)
        }
        render()
    }

    /** Klavye penceresi gizlenince RGB döngüsü durur (pil); gösterilince yeniden başlar. */
    override fun onWindowShown() {
        super.onWindowShown()
        keyboardView?.setLightingAllowed(true)
    }

    override fun onWindowHidden() {
        keyboardView?.setLightingAllowed(false)
        super.onWindowHidden()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardView?.cancelTransient()
        super.onFinishInputView(finishingInput)
    }

    override fun onDestroy() {
        prefsListener?.let { prefs.unregister(it) }
        prefsListener = null
        rgbListener?.let { prefs.unregister(it) }
        rgbListener = null
        sound.release()
        keyboardView?.listener = null
        keyboardView?.feedback = null
        keyboardView = null
        super.onDestroy()
    }

    override fun onKeyPressed(key: KeyModel) {
        val ic = currentInputConnection
        val prevShift = shift
        val prevLayer = layer
        val prevLanguage = language

        when (key.type) {
            KeyType.CHARACTER -> {
                // Büyük harf yalnızca harf sayfasında uygulanır; semboller olduğu gibi yazılır.
                val letters = layer == KeyboardLayer.LETTERS
                val text = if (letters && shift != ShiftState.OFF) key.output.uppercase(language.locale) else key.output
                ic?.commitText(text, 1)
                if (letters) shiftCtl.onLetterCommitted()
            }
            KeyType.SPACE -> {
                ic?.commitText(" ", 1)
                applyAutoCapitalization(currentInputEditorInfo)
            }
            KeyType.DELETE -> {
                if (ic != null && !ic.getSelectedText(0).isNullOrEmpty()) {
                    ic.commitText("", 1)
                } else {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                }
                applyAutoCapitalization(currentInputEditorInfo)
            }
            KeyType.ENTER -> {
                handleEnter()
                applyAutoCapitalization(currentInputEditorInfo)
            }
            KeyType.SHIFT -> shiftCtl.onShiftTap(SystemClock.uptimeMillis())
            KeyType.CAPS_LOCK -> shiftCtl.onCapsLock()
            KeyType.SYMBOLS -> layer = KeyboardLayer.SYMBOLS
            KeyType.LETTERS -> layer = KeyboardLayer.LETTERS
            KeyType.SYMBOLS_PAGE -> layer =
                if (layer == KeyboardLayer.SYMBOLS) KeyboardLayer.SYMBOLS_ALT else KeyboardLayer.SYMBOLS
            KeyType.LANGUAGE -> {
                language = language.next()
                prefs.language = language
            }
            KeyType.SWITCH_IME -> ImeHelper.showPicker(this)
            KeyType.SPACER -> Unit
        }

        if (prevShift != shift || prevLayer != layer || prevLanguage != language) render()
    }

    // ---------- Yardımcılar ----------

    private fun render() {
        keyboardView?.render(
            rows = KeyboardLayouts.rows(layer, language, wideLayout),
            baseTheme = themeManager.current(),
            shift = shift,
            layer = layer,
            enterLabel = enterLabel,
            language = language
        )
    }

    private fun handleEnter() {
        val options = currentInputEditorInfo?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val noEnterAction = options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        if (noEnterAction ||
            action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        } else {
            currentInputConnection?.performEditorAction(action)
        }
    }

    private fun enterLabelFor(info: EditorInfo?): String {
        val options = info?.imeOptions ?: return DEFAULT_ENTER_LABEL
        if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) return DEFAULT_ENTER_LABEL
        return when (options and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> getString(R.string.key_go)
            EditorInfo.IME_ACTION_SEARCH -> getString(R.string.key_search)
            EditorInfo.IME_ACTION_SEND -> getString(R.string.key_send)
            EditorInfo.IME_ACTION_NEXT -> getString(R.string.key_next)
            EditorInfo.IME_ACTION_DONE -> getString(R.string.key_done)
            else -> DEFAULT_ENTER_LABEL
        }
    }

    /** Cümle başında otomatik büyük harf. Caps Lock'a ve kullanıcının Shift seçimine dokunmaz. */
    private fun applyAutoCapitalization(info: EditorInfo?) {
        val inputType = info?.inputType ?: 0
        val capMode = if (inputType != 0) {
            currentInputConnection?.getCursorCapsMode(inputType) ?: 0
        } else 0
        shiftCtl.onAutoCapitalize(capMode != 0)
    }

    private companion object {
        const val DEFAULT_ENTER_LABEL = "↵"
    }
}
