# TrackNote iOS (v5) — kurulum ve App Store rehberi

Android sürümüyle (v5.1.1) aynı web uygulaması; iPhone kabuğu Capacitor 8. Proje: `fis_takip/v5-ios/app/ios/App`.

## 1) Telefona denemek için (App Store hesabı olmadan)
- GitHub > Releases > `fis-takip-v5-ios` > **TrackNote-unsigned.ipa** indir.
- Bilgisayarda **Sideloadly** (veya AltStore) ile kendi Apple Kimliğinle imzalayıp iPhone'a kur. Ücretsiz Apple Kimliğiyle imza yedi gün geçerlidir.
- Bu sürümde Pro satın alma çalışmaz (ürün App Store'da yok). Pro'yu açmak için Ayarlar > Pro > **İnceleme kodu** (`TN-INCELEME-2026`, otuz gün).

## 2) App Store / TestFlight için gerekenler
1. **Apple Developer Program** üyeliği (yıllık ücretli).
2. Bir **Mac + Xcode** (veya Xcode Cloud / Codemagic gibi bulut Mac). `ios/App/App.xcodeproj` dosyasını aç, Signing & Capabilities'te kendi Team'ini seç. Paket kimliği: `com.hakanmazi.fistakip` (Apple'da yoksa değiştir).
3. App Store Connect > Uygulamalar > yeni uygulama. Ad, simge (1024), ekran görüntüleri, gizlilik politikası adresi (`GIZLILIK.md` bağlantısı).
4. **Uygulama İçi Satın Alımlar:** "Tüketilmeyen" ürün, Ürün Kimliği **`tracknote_pro`**, fiyat 149,99 TL (veya Apple fiyat basamağı).
5. Xcode > Product > Archive > Distribute App > App Store Connect > TestFlight'ta dene > incelemeye gönder.
6. **Uygulama İncelemesi notu** (İngilizce): "No account needed. Pro features are an in-app purchase. To unlock for review: Settings > TrackNote Pro > Review code > TN-INCELEME-2026 > Apply."
7. Gizlilik: veri toplanmaz; kullanıcı kendi API anahtarıyla seçtiği yapay zekâ sağlayıcısına fiş gönderebilir.

## 3) Android'den farklar
- Pro: Google Play yerine StoreKit 2 (`TNPro` eklentisi, `App/MainViewController.swift`).
- Bildirim: iOS en fazla 64 bekleyen yerel bildirim tutar; uygulama en yakın 60 alarmı kurar.
- Android'e özgü ayarlar (tam zamanlı alarm, geri tuşu, klavye ayarı) yok.
- Web kodu: `app/www/index.html` = `fis_takip/v5-android/artifact/index.html` + `shim.js` (iPhone metin düzeltmeleriyle).
