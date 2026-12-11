# TrackNote — Google Play'e yükleme rehberi

## 1) Yükleme dosyası (AAB)
- GitHub > Settings > Secrets and variables > Actions'ta şu dört gizli değer olmalı (Kızılelma Radyo için eklediklerinin aynısı kullanılabilir):
  `UPLOAD_KEYSTORE_BASE64`, `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD`
- Varsa her derlemede Releases > `fis-takip-v5` altında **TrackNote-Play.aab** çıkar. Play Console'a bu dosya yüklenir.
- Her yeni yüklemede `android/app/build.gradle` içindeki `versionCode` bir artırılmalı (şu an 57, sürüm 5.0.7).
- Uygulama kimliği: `com.hakanmazi.fistakip` · Hedef SDK 36 (Android 16) · En düşük SDK 24 (Android 7)

## 2) Mağaza bilgileri (hazır metin)
- **Uygulama adı:** TrackNote – Bütçe, Günlük ve Alışkanlık
- **Kısa açıklama (80):** Fiş okuyan bütçe, takvim, günlük, hatırlatma ve alışkanlık takibi tek uygulamada.
- **Uzun açıklama:**
  TrackNote hayatını tek takvimde toplar.
  🧾 Fiş fotoğrafını çek, yapay zekâ kalemleri yazsın (kendi Claude, ChatGPT, Gemini anahtarınla)
  🗓️ Harcama, finans, günlük, toplantı ve notlar takvimde; filtreyle istediğini gör
  💰 Gelir, yatırım, infak ve aylık istatistikler
  📔 Ruh hali takvimli günlük, fotoğraf ve video ekleriyle
  ⏰ Hatırlatma ve alarmlar, yıllık/aylık ödeme hatırlatmaları
  ✅ Alışkanlık takibi: seri, yüzde, grafik + 💧 su takipçisi
  🕊️ Finansal özgürlük planı (%4 kuralı) ve 🏠 varlıklarının enflasyona göre değeri (Pro)
  🔒 İsteğe bağlı PIN kilidi · Reklam yok · Veriler yalnızca telefonunda
- **Kategori:** Finans (alternatif: Verimlilik) · **İletişim e-postası:** Play hesabındaki e-posta
- **Gizlilik politikası adresi:** https://github.com/HAKANMAZI/ClaudeNotes/blob/main/fis_takip/v5-android/GIZLILIK.md
- **Görseller (hazır):** `fis_takip/v5-android/play-gorseller/` → `simge-512.png`, `one-cikan-1024x500.png`, `ekran-1..6.png` (1080×1920, örnek verilerle)

## 3) Uygulama içi ürün (Pro)
- Play Console > Para kazanma > Ürünler > **Uygulama içi ürünler** > Ürün oluştur
  - Ürün kimliği: **`tracknote_pro`** (birebir aynı yaz)
  - Ad: TrackNote Pro · Açıklama: Özgürlük planı, Varlıklar, sınırsız görev, tüm formlarda fotoğraf/video/çizim ekleri. Tek seferlik.
  - Fiyat: **149,99 TL** (diğer ülkeler için Play'in otomatik çevirisi)
  - Etkinleştir.
- Ödeme alabilmek için Play Console'da **ödeme profili** gerekir.
- Kendi denemen için: Play Console > Ayarlar > **Lisans testi**'ne kendi Gmail'ini ekle; satın alma ücretsiz test olur.

## 4) Formlar
- **Uygulama erişimi:** Evet (kısıtlı bölüm var: Pro tek seferlik satın alma). Talimat: "Hesap/oturum yok. Pro özellikleri (Özgürlük, Varlıklar, 3'ten fazla görev, ekler) satın almayla açılır. İnceleme için: sağ üst ⚙️ Ayarlar → TrackNote Pro → 🔑 İnceleme kodu → TN-INCELEME-2026 → Uygula (Pro 30 gün açılır)."
- **Reklam içeriyor mu?** Hayır
- **Veri güvenliği:** Veri toplanmaz / paylaşılmaz (her şey cihazda). Not: Kullanıcı isterse fiş fotoğrafı kendi API anahtarıyla seçtiği yapay zekâ sağlayıcısına gönderilir; bu, kullanıcının başlattığı ve geliştiricinin erişmediği bir aktarımdır.
- **İçerik derecelendirmesi:** Herkes / 3+ (anket: şiddet, kumar vb. yok)
- **Hedef kitle:** 18+ (finans içeriği) · **Haber uygulaması:** Hayır · **Devlet uygulaması:** Hayır
- **Finansal özellikler beyanı:** "Kişisel bütçe takibi; para transferi, kredi, yatırım işlemi yok."
- **Tam zamanlı alarm (SCHEDULE_EXACT_ALARM):** Kullanıcının kurduğu hatırlatma/alarmlar için.

## 5) Test ve yayın
- Kişisel hesapta yeni uygulama için önce **kapalı test** (12 testçi, 14 gün) gerekir; sonra üretime erişim başvurusu yapılır (Kızılelma Radyo'daki gibi).
