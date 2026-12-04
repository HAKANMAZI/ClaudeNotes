# TrackNote v4 — Android projesi

Bu klasör TrackNote'un **Android Studio'da açılabilen tam Android projesidir**
(Capacitor 6). `fis_takip/v4` klasöründeki uygulamanın aynısıdır; tek fark,
oradaki Android projesi her derlemede GitHub Actions'ta sıfırdan üretilirken
burada **kalıcı olarak depoda** durmasıdır.

## Nasıl çalışır?
TrackNote "hibrit" bir uygulamadır: arayüz ve mantık HTML/JavaScript ile
yazılmıştır, Android tarafı bunu yerel bir uygulama kabuğunda çalıştırır.

| Katman | Dosya | Görevi |
|---|---|---|
| Arayüz + mantık | `www/index.html` | Takvim, finans, günlük, notlar, hatırlatma, özgürlük, varlıklar, ayarlar |
| Android kabuğu | `android/app/src/main/java/com/hakanmazi/fistakip/MainActivity.java` | Sayfayı WebView'da açar |
| İzinler | `android/app/src/main/AndroidManifest.xml` | İnternet, kamera, bildirim, alarm |
| Simge / ad | `android/app/src/main/res/` | TrackNote simgesi, uygulama adı |
| Yerel eklentiler | `package.json` | Bildirim/alarm, dosya kaydetme, paylaş |
| İmza | `imza.keystore` | Sabit imza: güncellemeler eskisinin üstüne kurulur |

## Bilgisayarda derleme
```bash
cd fis_takip/v4-android
npm ci                    # Capacitor ve eklentileri kurar
npx cap sync android      # www/index.html'i Android projesine kopyalar
npx cap open android      # Android Studio'da açar (Run ▶ ile telefona kurulur)
# ya da komut satırından:
cd android && ./gradlew assembleDebug   # APK: app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions
`.github/workflows/fis-takip-v4-android.yml` bu klasörde bir değişiklik olunca
projeyi derler ve APK'yı **Actions → çalıştırma → Artifacts** altına koyar.
Telefona kurulacak sabit link yine:
https://github.com/HAKANMAZI/ClaudeNotes/releases/download/fis-takip-v4/fis-takip-tr.apk
