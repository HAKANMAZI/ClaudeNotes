# Tanış — Yakındaki meslek sahipleriyle tanışma (Android)

İki kişi 5-10 metre yakına gelince birbirine meslek bildirimi gider.
İkisi de **Tanış** derse sohbet açılır. İnternet gerekmez.

- **Mesafe:** Bluetooth (BLE) sinyal gücünden yaklaşık hesap (`Motor.kt`). Sınır: 5 / 10 / 20 m.
- **Bulma + sohbet:** Google Nearby (Bluetooth / Wi-Fi Direct / aynı Wi-Fi).
- **Gizlilik:** Önce sadece meslek görünür. Ad ve not, ikisi de onaylayınca paylaşılır. Her açılışta yeni kimlik.
- Telefon cepteyken de çalışır (ön plan servisi + bildirim).

## Kullanım
1. Mesleğini yaz, mesafeyi seç, **Keşfi Başlat**.
2. Bildirim: "Yakınında bir Avukat var (≈6 m)" → **Tanış** ya da **Geç**.
3. Karşı taraf da kabul ederse sohbet açılır.

Not: Uygulama iki telefonda da kurulu ve açık olmalı. Mesafe yaklaşıktır (duvar, cep, kalabalık etkiler).

## İndir
https://github.com/HAKANMAZI/ClaudeNotes/releases/download/tanis/Tanis.apk
