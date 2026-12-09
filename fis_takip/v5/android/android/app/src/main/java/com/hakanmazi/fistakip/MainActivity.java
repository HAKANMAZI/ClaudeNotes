package com.hakanmazi.fistakip;

import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import androidx.activity.OnBackPressedCallback;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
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
        // Klavye açılınca sayfayı klavyenin üstüne kadar küçült: yazılan satır klavyenin altında kalmasın.
        // (Android 15+ kenardan kenara çizimde adjustResize kendiliğinden çalışmaz; klavye boşluğunu biz bırakırız.)
        View wv = getBridge().getWebView();
        if (wv != null && wv.getParent() instanceof View) {
            View kap = (View) wv.getParent();
            ViewCompat.setOnApplyWindowInsetsListener(kap, (v, ins) -> {
                int ime = ins.isVisible(WindowInsetsCompat.Type.ime()) ? ins.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
                if (v.getPaddingBottom() != ime) v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), ime);
                return ins;
            });
        }
        // Geri tuşu: sayfada açık pencere varsa onu kapatır (sayfa geçmişinde bir adım geri),
        // yoksa Android'in normal davranışı (uygulamayı arka plana alır).
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView w = getBridge() != null ? getBridge().getWebView() : null;
                if (w != null && w.canGoBack()) {
                    w.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });
    }
}
