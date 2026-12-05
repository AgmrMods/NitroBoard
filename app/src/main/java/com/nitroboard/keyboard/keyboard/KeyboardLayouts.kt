package com.nitroboard.keyboard.keyboard

/**
 * Klavye düzenleri. Yeni dil/düzen eklemek için [letterRows] içine yeni bir dal eklenir.
 * Üretilen satırlar önbelleğe alınır; böylece aynı düzen için aynı liste nesnesi döner
 * ve görünüm gereksiz yere yeniden kurulmaz.
 */
object KeyboardLayouts {

    // ---------- Uzun basınca açılan alternatifler ----------

    private val digitAlts = mapOf(
        '1' to "¹½⅓¼", '2' to "²⅔", '3' to "³¾", '4' to "⁴", '5' to "⁵",
        '6' to "⁶", '7' to "⁷", '8' to "⁸", '9' to "⁹", '0' to "⁰°"
    )

    private val trAlts = mapOf(
        'a' to "âáàä", 'e' to "éèêë", 'i' to "îíïì", 'o' to "ôóòõ", 'u' to "ûúù",
        's' to "ß", 'n' to "ñ", 'y' to "ýÿ", 'z' to "žź", 'l' to "ł", 'd' to "ð", 't' to "þ"
    )

    // İngilizce düzende Türkçe karakterler de uzun basışla yazılabilir.
    private val enAlts = mapOf(
        'a' to "àáâäãåæ", 'c' to "çćč", 'e' to "èéêëēę", 'g' to "ğ", 'i' to "ìíîïı",
        'l' to "ł", 'n' to "ñń", 'o' to "òóôöõœø", 's' to "şßśš", 'u' to "ùúûüū",
        'y' to "ýÿ", 'z' to "žźż", 'd' to "ð", 't' to "þ"
    )

    private val symbolAlts = mapOf(
        '-' to "–—•", '$' to "£€¥₺¢", '"' to "“”«»„", '\'' to "‘’‚", '?' to "¿", '!' to "¡",
        '%' to "‰", '=' to "≠≈", '+' to "±", '(' to "[{", ')' to "]}", '/' to "\\",
        '*' to "†‡★", '<' to "≤«‹", '>' to "≥»›", '°' to "′″", ',' to "'\"@-", '.' to "…!?:;"
    )

    // ---------- Yardımcılar ----------

    private fun chars(s: String, alts: Map<Char, String> = emptyMap()): List<KeyModel> =
        s.map { KeyModel(it.toString(), alts = alts[it].orEmpty()) }

    private fun shiftKey() = KeyModel("⇧", KeyType.SHIFT, 1.5f)
    private fun deleteKey() = KeyModel("⌫", KeyType.DELETE, 1.5f)
    private fun enterKey() = KeyModel("↵", KeyType.ENTER, 1.5f)
    private fun globeKey() = KeyModel("\uD83C\uDF10", KeyType.SWITCH_IME, 1f)
    private fun spacer() = KeyModel("", KeyType.SPACER, 0.5f)

    /** Harf sayfası alt satırı: ?123 · 🌐 · dil · , · boşluk · . · enter (tablette +? +!). */
    private fun letterBottomRow(lang: KeyboardLanguage, wide: Boolean): List<KeyModel> = buildList {
        add(KeyModel("?123", KeyType.SYMBOLS, 1.5f))
        add(globeKey())
        add(KeyModel(lang.code, KeyType.LANGUAGE, 1f))
        add(KeyModel(",", alts = symbolAlts[','].orEmpty()))
        add(KeyModel(" ", KeyType.SPACE, if (wide) 3f else 4f))
        add(KeyModel(".", alts = symbolAlts['.'].orEmpty()))
        if (wide) {
            addAll(chars("?!", symbolAlts))
        }
        add(enterKey())
    }

    /** Sembol sayfaları alt satırı. */
    private fun symbolBottomRow(): List<KeyModel> = listOf(
        KeyModel("ABC", KeyType.LETTERS, 1.5f),
        globeKey(),
        KeyModel(",", alts = symbolAlts[','].orEmpty()),
        KeyModel(" ", KeyType.SPACE, 5f),
        KeyModel(".", alts = symbolAlts['.'].orEmpty()),
        enterKey()
    )

    // ---------- Düzenler ----------

    private fun letterRows(lang: KeyboardLanguage, wide: Boolean): List<List<KeyModel>> {
        val digits = chars("1234567890", digitAlts)
        val bottom = letterBottomRow(lang, wide)
        return when (lang) {
            KeyboardLanguage.TR -> listOf(
                digits,
                chars("qwertyuıopğü", trAlts),
                chars("asdfghjklşi", trAlts),
                listOf(shiftKey()) + chars("zxcvbnmöç", trAlts) + deleteKey(),
                bottom
            )
            KeyboardLanguage.EN -> listOf(
                digits,
                chars("qwertyuiop", enAlts),
                listOf(spacer()) + chars("asdfghjkl", enAlts) + spacer(),
                listOf(shiftKey()) + chars("zxcvbnm", enAlts) + deleteKey(),
                bottom
            )
        }
    }

    private fun symbolRows(): List<List<KeyModel>> = listOf(
        chars("1234567890", digitAlts),
        chars("@#₺_&-+()/", symbolAlts),
        chars("*\"':;!?%=\$", symbolAlts),
        listOf(KeyModel("=\\<", KeyType.SYMBOLS_PAGE, 1.5f)) + chars("€~<>[]{}", symbolAlts) + deleteKey(),
        symbolBottomRow()
    )

    private fun symbolAltRows(): List<List<KeyModel>> = listOf(
        chars("1234567890", digitAlts),
        chars("`|•√π÷×¶∆≈", symbolAlts),
        chars("£¢¥^°=\\©®™", symbolAlts),
        listOf(KeyModel("?123", KeyType.SYMBOLS_PAGE, 1.5f)) + chars("¡¿§±…«»", symbolAlts) + deleteKey(),
        symbolBottomRow()
    )

    // ---------- Genel API ----------

    private data class LayoutKey(val layer: KeyboardLayer, val lang: KeyboardLanguage, val wide: Boolean)

    private val cache = HashMap<LayoutKey, List<List<KeyModel>>>()

    fun rows(layer: KeyboardLayer, lang: KeyboardLanguage, wide: Boolean = false): List<List<KeyModel>> {
        // Sembol sayfaları dilden bağımsız; dil/geniş bilgisi anahtarı gereksiz çoğaltmasın.
        val key = if (layer == KeyboardLayer.LETTERS) LayoutKey(layer, lang, wide)
        else LayoutKey(layer, KeyboardLanguage.TR, false)
        return cache.getOrPut(key) {
            when (layer) {
                KeyboardLayer.LETTERS -> letterRows(lang, wide)
                KeyboardLayer.SYMBOLS -> symbolRows()
                KeyboardLayer.SYMBOLS_ALT -> symbolAltRows()
            }
        }
    }

    // Aşama 1 uyumluluğu
    val turkishQ: List<List<KeyModel>> get() = rows(KeyboardLayer.LETTERS, KeyboardLanguage.TR)
    val symbols: List<List<KeyModel>> get() = rows(KeyboardLayer.SYMBOLS, KeyboardLanguage.TR)
    val englishQ: List<List<KeyModel>> get() = rows(KeyboardLayer.LETTERS, KeyboardLanguage.EN)

    fun rows(layer: KeyboardLayer): List<List<KeyModel>> = rows(layer, KeyboardLanguage.TR)
}
