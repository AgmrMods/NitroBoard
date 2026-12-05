package com.nitroboard.keyboard.keyboard

/**
 * Shift / Caps Lock durum makinesi. Android'e bağımlı değildir, birim testle doğrulanır.
 *
 * Kurallar:
 *  - Shift'e dokunuş: KAPALI → AÇIK (tek harf) → KAPALI. Her dokunuş durumu değiştirir.
 *  - Caps Lock ayrıdır: Shift'e uzun basış ([onCapsLock]) veya hızlı çift dokunuş.
 *  - Kullanıcı Shift'e dokunduysa ([manual]) otomatik büyük harf o durumu EZMEZ;
 *    manuel seçim bir karakter yazılana kadar korunur.
 *  - Otomatik büyük harf (cümle başı) yalnızca kullanıcı müdahale etmediyse uygulanır.
 */
class ShiftController(private val doubleTapMs: Long = DOUBLE_TAP_MS) {

    var state: ShiftState = ShiftState.OFF
        private set

    private var manual = false
    private var lastTapAt = NEVER

    val isUpper: Boolean get() = state != ShiftState.OFF

    /** Yeni giriş alanı: her şey sıfırlanır. */
    fun reset() {
        state = ShiftState.OFF
        manual = false
        lastTapAt = NEVER
    }

    /** Shift tuşuna tek dokunuş. [now] ms cinsinden tekdüze zaman. */
    fun onShiftTap(now: Long) {
        when (state) {
            ShiftState.OFF -> {
                state = ShiftState.ON
            }
            ShiftState.ON -> {
                // Hızlı çift dokunuş yalnızca ilk dokunuş bu tuştan geldiyse Caps Lock yapar.
                state = if (manual && now - lastTapAt < doubleTapMs) ShiftState.CAPS else ShiftState.OFF
            }
            ShiftState.CAPS -> {
                state = ShiftState.OFF
            }
        }
        manual = true
        lastTapAt = now
    }

    /** Shift'e uzun basış: Caps Lock aç/kapat. */
    fun onCapsLock() {
        state = if (state == ShiftState.CAPS) ShiftState.OFF else ShiftState.CAPS
        manual = true
        lastTapAt = NEVER
    }

    /** Harf yazıldı: tek seferlik Shift tüketilir, manuel işaret düşer. Caps Lock sürer. */
    fun onLetterCommitted() {
        if (state == ShiftState.ON) state = ShiftState.OFF
        manual = false
    }

    /** İmleç konumu büyük harf gerektiriyor mu? Kullanıcı seçimine ve Caps Lock'a dokunmaz. */
    fun onAutoCapitalize(wantCaps: Boolean) {
        if (state == ShiftState.CAPS || manual) return
        state = if (wantCaps) ShiftState.ON else ShiftState.OFF
    }

    companion object {
        const val DOUBLE_TAP_MS = 300L
        private const val NEVER = -1_000_000L
    }
}
