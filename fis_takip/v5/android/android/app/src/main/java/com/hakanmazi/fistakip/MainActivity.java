package com.hakanmazi.fistakip;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

/**
 * TrackNote ana ekranı.
 *
 * Arayüz ve tüm mantık app/src/main/assets/public/index.html dosyasındadır
 * (kaynağı: ../www/index.html). BridgeActivity bu sayfayı Android WebView
 * içinde açar ve Capacitor eklentilerini (bildirim/alarm, dosya, paylaş, HTTP)
 * JavaScript'e bağlar. Durum ve gezinme çubukları için boşluğu Capacitor'ın
 * SystemBars eklentisi kendisi bırakır.
 *
 * Kayıtlar telefonun içinde (IndexedDB) tutulur.
 */
public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        // Uygulamaya özel eklenti: TrackNote Pro satın alma (Google Play ödeme sistemi)
        registerPlugin(ProPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
