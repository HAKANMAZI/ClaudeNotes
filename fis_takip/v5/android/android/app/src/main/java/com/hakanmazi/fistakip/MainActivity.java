package com.hakanmazi.fistakip;

import com.getcapacitor.BridgeActivity;

/**
 * TrackNote ana ekranı.
 *
 * Uygulamanın arayüzü ve tüm mantığı app/src/main/assets/public/index.html
 * dosyasındadır (kaynağı: ../www/index.html). BridgeActivity bu sayfayı
 * Android WebView içinde açar ve Capacitor eklentilerini (bildirim/alarm,
 * dosya, paylaş) JavaScript'e bağlar.
 *
 * Kayıtlar telefonun içindeki veritabanında (IndexedDB) tutulur; internete
 * yalnızca fiş okuma için Claude API'sine bağlanılır.
 */
public class MainActivity extends BridgeActivity {}
