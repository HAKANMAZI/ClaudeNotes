package com.hakanmazi.fistakip;

import android.content.pm.PackageManager;
import android.os.Build;
import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * TRACKNOTE PRO — tek seferlik satın alma (Google Play ödeme sistemi)
 *
 * Play Console > Para kazanma > Uygulama içi ürünler'de kimliği "tracknote_pro"
 * olan tek seferlik (tüketilmeyen) bir ürün oluşturulmalı.
 *
 * Uygulama Google Play'den kurulmadıysa (ör. GitHub'daki APK) play=false döner;
 * bu durumda web tarafı Pro'yu açık kabul eder.
 *
 * JavaScript: Capacitor.Plugins.TNPro.durum() / satinAl() / geriYukle()
 */
@CapacitorPlugin(name = "TNPro")
public class ProPlugin extends Plugin implements PurchasesUpdatedListener {
    private static final String URUN = "tracknote_pro";
    private BillingClient istemci;
    private ProductDetails urun;
    private boolean pro = false;
    private boolean hazir = false;
    private PluginCall bekleyen;
    private final List<Runnable> bagliIse = new ArrayList<>();

    @Override
    public void load() {
        istemci = BillingClient.newBuilder(getContext())
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build();
        if (playdenMi()) baglan(null);
    }

    /** Uygulama Google Play Store'dan mı kuruldu? */
    private boolean playdenMi() {
        try {
            PackageManager pm = getContext().getPackageManager();
            String paket = getContext().getPackageName(), kuran;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) kuran = pm.getInstallSourceInfo(paket).getInstallingPackageName();
            else kuran = pm.getInstallerPackageName(paket);
            return "com.android.vending".equals(kuran);
        } catch (Exception e) { return false; }
    }

    private synchronized void baglan(Runnable sonra) {
        if (istemci.isReady()) { if (sonra != null) sonra.run(); return; }
        if (sonra != null) bagliIse.add(sonra);
        istemci.startConnection(new BillingClientStateListener() {
            @Override public void onBillingSetupFinished(BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    hazir = true;
                    urunuGetir(() -> alimlariKontrol(() -> calistir()));
                } else calistir();
            }
            @Override public void onBillingServiceDisconnected() { hazir = false; }
        });
    }

    private synchronized void calistir() {
        List<Runnable> l = new ArrayList<>(bagliIse); bagliIse.clear();
        for (Runnable x : l) x.run();
    }

    private void urunuGetir(Runnable sonra) {
        QueryProductDetailsParams p = QueryProductDetailsParams.newBuilder()
            .setProductList(Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
                .setProductId(URUN).setProductType(BillingClient.ProductType.INAPP).build()))
            .build();
        istemci.queryProductDetailsAsync(p, (r, sonuc) -> {
            List<ProductDetails> l = sonuc.getProductDetailsList();
            if (l != null && !l.isEmpty()) urun = l.get(0);
            if (sonra != null) sonra.run();
        });
    }

    /** Daha önce alınmış Pro var mı? (telefon değişse de aynı Google hesabında geri gelir) */
    private void alimlariKontrol(Runnable sonra) {
        istemci.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(), (r, liste) -> {
            boolean var = false;
            if (liste != null) for (Purchase a : liste) if (a.getProducts().contains(URUN) && a.getPurchaseState() == Purchase.PurchaseState.PURCHASED) { var = true; onayla(a); }
            pro = var;
            if (sonra != null) sonra.run();
        });
    }

    private void onayla(Purchase a) {
        if (a.isAcknowledged()) return;
        istemci.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(a.getPurchaseToken()).build(), r -> { });
    }

    private JSObject durumJs() {
        JSObject o = new JSObject();
        o.put("play", playdenMi());
        o.put("pro", pro);
        o.put("hazir", hazir);
        String f = "";
        if (urun != null && urun.getOneTimePurchaseOfferDetails() != null) f = urun.getOneTimePurchaseOfferDetails().getFormattedPrice();
        o.put("fiyat", f);
        return o;
    }

    @PluginMethod
    public void durum(PluginCall call) {
        if (!playdenMi()) { call.resolve(durumJs()); return; }
        baglan(() -> call.resolve(durumJs()));
    }

    @PluginMethod
    public void geriYukle(PluginCall call) {
        if (!playdenMi()) { call.resolve(durumJs()); return; }
        baglan(() -> alimlariKontrol(() -> call.resolve(durumJs())));
    }

    @PluginMethod
    public void satinAl(PluginCall call) {
        if (!playdenMi()) { call.reject("Satın alma yalnızca Google Play'den kurulan uygulamada çalışır."); return; }
        baglan(() -> {
            if (urun == null) { call.reject("Ürün bulunamadı (Play Console'da tracknote_pro tanımlı mı?)"); return; }
            bekleyen = call;
            call.setKeepAlive(true);
            BillingFlowParams p = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(
                    BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(urun).build()))
                .build();
            getActivity().runOnUiThread(() -> {
                BillingResult r = istemci.launchBillingFlow(getActivity(), p);
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) bitir(null, "Ödeme ekranı açılamadı (" + r.getResponseCode() + ")");
            });
        });
    }

    /** Google Play ödeme ekranından dönüş */
    @Override
    public void onPurchasesUpdated(BillingResult r, List<Purchase> alimlar) {
        int k = r.getResponseCode();
        if (k == BillingClient.BillingResponseCode.OK && alimlar != null) {
            boolean bekliyor = false;
            for (Purchase a : alimlar) {
                if (!a.getProducts().contains(URUN)) continue;
                if (a.getPurchaseState() == Purchase.PurchaseState.PURCHASED) { pro = true; onayla(a); }
                else if (a.getPurchaseState() == Purchase.PurchaseState.PENDING) bekliyor = true;
            }
            JSObject o = durumJs(); o.put("bekliyor", bekliyor && !pro);
            bitir(o, null);
        } else if (k == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            pro = true; bitir(durumJs(), null);
        } else if (k == BillingClient.BillingResponseCode.USER_CANCELED) {
            bitir(null, "iptal");
        } else bitir(null, "Ödeme hatası (" + k + ")");
    }

    private void bitir(JSObject o, String hata) {
        PluginCall c = bekleyen; bekleyen = null;
        if (c == null) return;
        c.setKeepAlive(false);
        if (hata != null) c.reject(hata); else c.resolve(o);
    }
}
