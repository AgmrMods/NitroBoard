# NitroBoard – Aşama 4 (RGB ve Neon Aydınlatma Sistemi)

## Android Studio'da açma
1. Android Studio (Koala / Ladybug veya daha yeni) → File → Open → `NitroBoard` klasörünü seç.
2. Gradle sync bitene kadar bekle (ilk seferde internet gerekir). JDK 17 kullanılmalı (Android Studio ile gelen JBR yeterli).

## Telefonda çalıştırma
1. Telefonda Geliştirici seçenekleri → USB hata ayıklama açık olsun, telefonu bağla.
2. Üstte cihazı seç → Run (▶).
3. Uygulama açılınca: "1 · KLAVYEYİ ETKİNLEŞTİR" → NitroBoard anahtarını aç.
4. "2 · NITROBOARD'U SEÇ" → listeden NitroBoard'u seç.

## APK oluşturma
- Android Studio: Build → Build Bundle(s) / APK(s) → Build APK(s)
  Çıktı: `app/build/outputs/apk/debug/app-debug.apk`
- Terminal (Gradle wrapper oluşturulduktan sonra: `gradle wrapper --gradle-version 8.7`):
  `./gradlew assembleDebug`  (Windows: `gradlew.bat assembleDebug`)
- Release APK: `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
  (Aşama 1'de debug anahtarıyla imzalanır; yayın için kendi keystore'unu ekle.)

## Mimari
- `app/`      MainActivity (durum, ayarlar, tema)
- `core/`     ImeHelper (etkin/varsayılan kontrolü, ayar ekranları), KeyboardPrefs (seçili dil)
- `ime/`      NitroBoardService (InputMethodService)
- `keyboard/` KeyModel, KeyboardLanguage, KeyboardLayouts (düzenler), NitroKeyboardView (çizim + dokunma)
- `theme/`    KeyboardTheme, NitroThemes, ThemeManager

## Aşama 2 özellikleri
- **Diller:** Türkçe Q ve İngilizce Q. Alt satırdaki `TR`/`EN` tuşu dili değiştirir; seçim hatırlanır. 🌐 tuşu Android klavye seçicisini açar.
- **Sayfalar:** Harf (sayı satırı dahil) · Sembol 1 (`?123`) · Sembol 2 (`=\<`). `ABC` ile harflere dönülür.
- **Shift:** Tek dokunuş = bir harf büyük, hızlı çift dokunuş = CAPS kilidi. Türkçede `i→İ`, `ı→I` doğru çalışır. Shift yalnızca harf sayfasında etkilidir.
- **Uzun basma:** Harf, rakam ve noktalama tuşlarında alternatif karakterler (ör. `a → â á à ä`, `$ → £ € ¥ ₺ ¢`). Basılı tutup parmağı kaydır, bırakınca yazılır. Backspace basılı tutulunca tekrarlar.
- **Tema:** Siyah/kırmızı, neon kenarlıklı yuvarlatılmış tuşlar; basılı tuşta kenarlık tam parlaklığa çıkar.
- **Uyumluluk:** Tuş yüksekliği ekran yüksekliğine göre ölçeklenir (telefon/tablet, dikey/yatay). Tablette (sw600dp) alt satıra ek `?` ve `!` tuşları gelir.
- **Performans:** Shift değişiminde tuşlar yeniden yaratılmaz, yalnızca etiket/renk güncellenir; tuş arka planları paylaşımlı önbellekten gelir.

Yeni dil eklemek: `KeyboardLanguage` enum'una satır + `KeyboardLayouts.letterRows` içine düzen.

## Shift / Caps Lock davranışı (hata düzeltmesi)
- **Shift tek dokunuş:** bir harf büyük → otomatik küçüğe döner. Tekrar dokunuş büyük harfi iptal eder.
- **Caps Lock:** Shift'e **uzun bas** (aç/kapat) veya hızlı (300 ms) çift dokun. Caps açıkken tek dokunuş kapatır.
- **Otomatik büyük harf** (cümle başı) kullanıcının Shift seçimini ezmez; Backspace/Space/Enter durumu zorla değiştirmez.
- Aynı alanda klavye yeniden başlatılınca (restarting) Shift ve sayfa durumu korunur; yeni alanda sıfırlanır.
- Uzun basma alternatifleri yalnızca parmak yana kaydırılırsa seçilir; kaydırılmazsa normal harf yazılır.
- Başka bir tuşa basılınca Backspace tekrarı durur.
- Testler: `./gradlew testDebugUnitTest` (ShiftControllerTest)

## Aşama 3: Animasyon ve etkileşim sistemi
Ana uygulamada yeni **ETKİLEŞİM AYARLARI** kartı: tuş animasyonları, dokunma efektleri, tuş sesi + ses seviyesi, titreşim + yoğunluk (Hafif/Orta/Güçlü). Değişiklikler klavye açıkken **anında** uygulanır.

- **Tuş animasyonu:** basınca tuş %92'ye küçülür (55 ms), bırakınca orijinal boyuta döner (110 ms); basılı tuşta kırmızı neon parlama, bırakınca 180 ms'de söner.
- **Dokunma efekti:** dokunulan noktadan yayılan neon kırmızı ripple (320 ms), tuş şekline kırpılır.
- **Çakışma yok:** efektler tek bir katmanda (`TouchFxDrawable`, ViewOverlay) çizilir; her dokunuşun kendi yuvası vardır, çoklu parmak ve hızlı art arda basış birbirini kesmez. Çizim sırasında nesne üretilmez.
- **Ses:** `SoundManager` (SoundPool). 3 örnek: harf, boşluk, özel tuşlar (`res/raw/*.wav`). Sesler `tools/generate_sounds.py` ile sentezlenir; istersen kendi WAV dosyalarınla değiştir. Ses kapalıyken havuz bellekten kaldırılır.
- **Titreşim:** `HapticManager`. Genlik kontrolü olan cihazlarda genlik+süre, olmayanlarda yalnız süre. Titreşim motoru yoksa anahtar devre dışı kalır ve hata oluşmaz.
- **Performans:** ayarlar bellekte tutulur (tuşa basarken disk okunmaz); ses/titreşim yalnızca ilk basışta (Backspace tekrarında değil) tetiklenir.

Varsayılanlar: animasyon açık, efekt açık, ses açık (%70), titreşim açık (Orta).

### Testler
`./gradlew testDebugUnitTest` → `ShiftControllerTest`, `KeyboardLayoutsTest` (tüm düzenlerde her tuş), `InteractionSettingsTest`.
Cihazda elle kontrol listesi: her harfe, Shift (tek/çift/uzun), Backspace (tek/basılı tut), Enter, Space, `?123`/`ABC`, TR/EN, 🌐 tuşlarına bas; animasyon, ses, titreşim ve ripple görünmeli; ayarlardan her biri kapatılınca ilgili efekt kesilmeli.

### APK'yı bilgisayarsız derleme
`.github/workflows/build-apk.yml`: projeyi GitHub'a yükle → Actions → "Build APK" → çıktı olarak `NitroBoard-debug-apk` indirilir.


## Aşama 4: RGB ve neon aydınlatma sistemi
Ana uygulamada yeni **RGB AYDINLATMA** kartı. RGB, **gerçek klavyede** çalışır: tuşların neon kenarlığı, iç ışığı, dış parıltısı ve üst neon şerit klavye görünümünde çizilir. Ayar ekranındaki canlı önizleme aynı motoru kullanır (dokununca ışık dalgası çıkar). Ayarlar klavye açıkken **anında** uygulanır.

**Hazır temalar:** Nitro Red · Rainbow RGB · Ice Blue · Purple Night · Toxic Green · Pure White (+ Özel renk)
**Efektler:** Rainbow Animation (renk spektrumu tuşlar boyunca akar) · Color Cycle (tüm klavye paletin renkleri arasında geçer) · Breathing Effect · Neon Pulse (kalp atışı gibi nabız) · Static Color (palet soldan sağa gradyan) · Işık Dalgası (tuşa basılan yerden yayılan halka)
**Kişiselleştirme:** renk seçici (12 hazır renk) · özel renk oluşturma (ton + doygunluk) · animasyon hızı · parlaklık · ana RGB anahtarı · "Işık dalgası" anahtarı (dalgayı tüm efektlere ekler)
**Görsel:** siyah zemin, koyu tuşlar, neon kenarlık, tuşlarda dinamik iç ışık ve parıltı, basılan tuşun parlaması/ripple'ı o tuşun anlık RGB rengini kullanır.

RGB kapatılınca klavye Aşama 3'teki klasik temasına (Nitro Red / Blood Moon / Carbon) tam olarak geri döner; Aşama 1-3 işlevleri (diller, Shift/Caps, uzun basma, ses, titreşim, animasyon) değişmedi.

### Performans / pil
- Kare döngüsü **yalnızca gerektiğinde** çalışır: klavye ekranda görünürken VE efekt animasyonluysa (ya da bir dalga yaşıyorsa). Static ve Işık Dalgası efektleri boştayken **hiç döngü çalıştırmaz**. Klavye gizlenince / ayrılınca / ekran kapanınca döngü durur.
- 30 kare/sn; kare aralığında uyanıp vsync'e bağlanır (her vsync'te uyanmaz).
- **Performans modu** (ayarlardan): 15 kare/sn, dış parıltı çizilmez, üst şerit yarı çözünürlük. **Android pil tasarrufu** açıkken otomatik devreye girer; düşük RAM'li (`isLowRamDevice`) cihazlarda varsayılan olarak açık gelir.
- Çizim sırasında nesne üretilmez; tek bir Drawable tüm tuşları çizer; renk hesabı tuş başına birkaç aritmetik işlemdir.

### Mimari (yeni)
`rgb/RgbSettings` (ayar + efektler) · `RgbThemes` (paletler, RGB açıkken temel tema) · `RgbMath` (HSV, gradyan, nefes/nabız eğrileri) · `RgbLighting` (saf Kotlin hesaplama çekirdeği: zaman + konum → renk) · `RgbLightDrawable` (çizim + kare döngüsü) · `RgbPreviewView` (ayar önizlemesi).

### Testler
`./gradlew testDebugUnitTest` → önceki testler + `RgbMathTest`, `RgbSettingsTest`, `RgbLightingTest` (tüm tema × efekt × hız birleşimleri geçerli opak renk üretir, statik efektte döngü gerekmez, dalga yayılır ve söner, parlaklık sınırı aşılmaz, Color Cycle tek renk, Rainbow akar, vb.).
Cihazda elle kontrol: her temayı ve her efekti seç → klavyeyi aç; tuşlara bas (dalga/parlama); ayarlardan RGB'yi kapat → klasik görünüm; performans modunu aç → daha az parıltı.
