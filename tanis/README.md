# Tanış v2 — Yakındaki meslek sahipleriyle tanışma (Android)

Seçtiğin mesafede, aradığın meslekten biri olunca bildirim gelir.
İkiniz de **Tanış** derseniz sohbet açılır.

## Mesafe
| Seçenek | Nasıl ölçülür | Gereken |
|---|---|---|
| 5 / 10 / 20 m | Bluetooth sinyal gücü (`Motor.kt` A bölümü) | Bluetooth |
| 50 / 100 / 250 / 500 m / 1 km | GPS + internet (`Motor.kt` B bölümü, `Ag.kt`) | Konum + internet |

## Meslek filtresi
- Mesleğini listeden seçersin (`Profil.kt`).
- "Kimi arıyorsun?" ile meslek seçersin; sadece onlardan bildirim gelir. Boş = herkes.
- Karşı taraf da senin mesleğini arıyorsa **Seni de arıyor** rozeti çıkar.

## Gizlilik
- Önce sadece meslek görünür; ad ve not onaydan sonra.
- Konum ~10 m'ye yuvarlanır, her açılışta yeni kimlik.
- Ad, not ve mesajlar uçtan uca şifreli (`Kripto.kt`, ECDH + AES-GCM).
- Sunucu: ücretsiz açık MQTT sunucusu (broker.hivemq.com). Google Play'e çıkarken kendi sunucumuza geçilmeli.

## Dosyalar
`Motor.kt` bulma + onay + sohbet · `Ag.kt` internet · `Kripto.kt` şifreleme · `Profil.kt` tercihler · `MainActivity.kt` ana ekran · `SohbetActivity.kt` sohbet · `Bildirim.kt` bildirimler · `Ui.kt` renkler ve kartlar

## İndir
https://github.com/HAKANMAZI/ClaudeNotes/releases/download/tanis/Tanis.apk
