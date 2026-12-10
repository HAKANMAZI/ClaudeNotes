package com.hasan.tanis

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlin.math.pow
import kotlin.random.Random

/**
 * TANIŞ MOTORU
 *
 * 1) BLE ile her telefon kısa bir "jeton" yayar, diğerleri sinyal gücünden (RSSI)
 *    yaklaşık mesafeyi hesaplar.  → 5-10 metre filtresi buradan.
 * 2) Google Nearby ile her telefon "jeton + meslek" yayınlar ve diğerlerini bulur.
 *    İnternet gerekmez: Bluetooth / Wi-Fi Direct / aynı Wi-Fi kullanır.
 * 3) Bir kişi sınır mesafeye girince bildirim: "Yakınında bir Avukat var".
 * 4) Nearby bağlantısı İKİ TARAF da kabul edince açılır → sohbet.
 *    Ad ve not ancak bağlantıdan sonra paylaşılır; önce sadece meslek görünür.
 */
object Motor {
    private const val SERVIS = "com.hasan.tanis.SERVIS"
    private val BLE_UUID: ParcelUuid = ParcelUuid.fromString("0000A7A7-0000-1000-8000-00805F9B34FB")
    private const val OLCUM_1M = -59.0   // 1 metredeki tahmini sinyal gücü
    private const val ORTAM = 2.5        // iç mekân / kalabalık için zayıflama katsayısı

    data class Kisi(val uc: String, val jeton: String, var meslek: String,
                    var ad: String = "", var not: String = "")
    data class Mesaj(val benden: Boolean, val yazi: String, val sistem: Boolean = false,
                     val zaman: Long = System.currentTimeMillis())

    private lateinit var ctx: Context
    private val ui = Handler(Looper.getMainLooper())

    var calisiyor = false; private set
    var durum = ""; private set
    var limitMetre = 10
    var acikSohbet: String? = null

    private var jeton = ""
    private var jetonBayt = ByteArray(4)

    val kisiler = linkedMapOf<String, Kisi>()            // uç -> kişi
    private val rssi = mutableMapOf<String, Double>()     // jeton -> ortalama sinyal
    private val rssiZaman = mutableMapOf<String, Long>()
    private val bildirilen = mutableSetOf<String>()       // bildirimi gitmiş jetonlar
    val onaylanan = mutableSetOf<String>()                // ben "Tanış" dedim
    val bekleyen = mutableSetOf<String>()                 // karşı taraf istedi, beni bekliyor
    val reddeden = mutableSetOf<String>()
    val bagli = mutableSetOf<String>()
    private val istekte = mutableSetOf<String>()
    private val deneme = mutableMapOf<String, Int>()
    val sohbetler = mutableMapOf<String, MutableList<Mesaj>>()

    // ---------- Ekranları haberdar etme ----------
    private val dinleyiciler = mutableSetOf<() -> Unit>()
    fun dinle(f: () -> Unit) { dinleyiciler += f }
    fun birak(f: () -> Unit) { dinleyiciler -= f }
    private fun haberVer() = ui.post { dinleyiciler.toList().forEach { it() } }

    fun sohbet(uc: String) = sohbetler.getOrPut(uc) { mutableListOf() }

    /** Yaklaşık mesafe (metre). Son 15 sn'de sinyal yoksa null. */
    fun mesafe(k: Kisi): Double? {
        val r = rssi[k.jeton] ?: return null
        if (System.currentTimeMillis() - (rssiZaman[k.jeton] ?: 0) > 15_000) return null
        return 10.0.pow((OLCUM_1M - r) / (10 * ORTAM))
    }

    // ================= BAŞLAT / DURDUR =================

    fun baslat(c: Context) {
        if (calisiyor) return
        ctx = c.applicationContext
        Random.nextBytes(jetonBayt)   // her oturumda yeni jeton → iz sürülemez
        jeton = jetonBayt.joinToString("") { "%02x".format(it) }
        calisiyor = true
        durum = "Etrafındakiler aranıyor…"
        bleBaslat()
        nearbyBaslat()
        ui.postDelayed(denetle, 2000)
        haberVer()
    }

    @SuppressLint("MissingPermission")
    fun durdur() {
        if (!calisiyor) return
        calisiyor = false
        ui.removeCallbacks(denetle)
        try { yayinci?.stopAdvertising(yayinCb) } catch (_: Exception) {}
        try { tarayici?.stopScan(taramaCb) } catch (_: Exception) {}
        try {
            istemci.stopAdvertising(); istemci.stopDiscovery(); istemci.stopAllEndpoints()
        } catch (_: Exception) {}
        kisiler.clear(); rssi.clear(); rssiZaman.clear(); bildirilen.clear()
        onaylanan.clear(); bekleyen.clear(); reddeden.clear(); bagli.clear()
        istekte.clear(); deneme.clear()
        durum = "Durduruldu."
        haberVer()
    }

    // ================= 1) BLE: MESAFE ÖLÇÜMÜ =================

    private var yayinci: BluetoothLeAdvertiser? = null
    private var tarayici: BluetoothLeScanner? = null

    private val yayinCb = object : AdvertiseCallback() {}

    private val taramaCb = object : ScanCallback() {
        override fun onScanResult(tip: Int, r: ScanResult) {
            val v = r.scanRecord?.getServiceData(BLE_UUID) ?: return
            if (v.size < 4) return
            val j = v.copyOf(4).joinToString("") { "%02x".format(it) }
            if (j == jeton) return
            ui.post {
                val eski = rssi[j]
                // Sinyal titrek olduğu için yumuşatılmış ortalama
                rssi[j] = if (eski == null) r.rssi.toDouble() else eski * 0.7 + r.rssi * 0.3
                rssiZaman[j] = System.currentTimeMillis()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun bleBaslat() {
        val adaptor = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (adaptor == null || !adaptor.isEnabled) {
            durum = "Bluetooth kapalı! Mesafe ölçülemez."
            return
        }
        try {
            yayinci = adaptor.bluetoothLeAdvertiser
            val ayar = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(false)
                .build()
            val veri = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceData(BLE_UUID, jetonBayt)
                .build()
            yayinci?.startAdvertising(ayar, veri, yayinCb)
        } catch (_: Exception) {}
        try {
            tarayici = adaptor.bluetoothLeScanner
            // Boş maske: bizim UUID'li her yayını yakala (ekran kapalıyken de çalışır)
            val filtre = ScanFilter.Builder()
                .setServiceData(BLE_UUID, ByteArray(4), ByteArray(4))
                .build()
            val ayar = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            tarayici?.startScan(listOf(filtre), ayar, taramaCb)
        } catch (_: Exception) {}
    }

    // ================= 2) NEARBY: BULMA + BAĞLANTI =================

    private val istemci by lazy { Nearby.getConnectionsClient(ctx) }

    /** Karşı tarafa görünen ad: sadece jeton + meslek (isim yok). */
    private fun benimAdim() = "T1|$jeton|${Profil.meslek(ctx)}"

    private fun nearbyBaslat() {
        val strateji = Strategy.P2P_CLUSTER   // herkes hem yayınlar hem arar
        istemci.startAdvertising(benimAdim(), SERVIS, baglantiCb,
            AdvertisingOptions.Builder().setStrategy(strateji).build())
            .addOnFailureListener { durum = "Yayın başlatılamadı: ${it.message}"; haberVer() }
        istemci.startDiscovery(SERVIS, bulmaCb,
            DiscoveryOptions.Builder().setStrategy(strateji).build())
            .addOnFailureListener { durum = "Arama başlatılamadı: ${it.message}"; haberVer() }
    }

    private fun kisiEkle(uc: String, isim: String): Kisi? {
        val p = isim.split("|", limit = 3)
        if (p.size < 3 || p[0] != "T1") return null
        return kisiler.getOrPut(uc) { Kisi(uc, p[1], p[2]) }
    }

    private val bulmaCb = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(uc: String, bilgi: DiscoveredEndpointInfo) {
            if (bilgi.serviceId != SERVIS) return
            kisiEkle(uc, bilgi.endpointName)
            haberVer()
        }
        override fun onEndpointLost(uc: String) {
            if (uc !in bagli) kisiler.remove(uc)
            haberVer()
        }
    }

    /** Her 2 sn: sınır mesafeye giren yeni biri var mı? */
    private val denetle = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            for (k in kisiler.values) {
                if (k.uc in bagli || k.jeton in bildirilen) continue
                val m = mesafe(k) ?: continue
                if (m <= limitMetre) {
                    bildirilen += k.jeton
                    Bildirim.yakinda(ctx, k, m)
                }
            }
            val yakin = kisiler.values.count { (mesafe(it) ?: 99.0) <= limitMetre }
            durum = if (kisiler.isEmpty()) "Etrafındakiler aranıyor…"
                    else "Çevrede ${kisiler.size} kişi, $limitMetre m içinde $yakin kişi."
            haberVer()
            ui.postDelayed(this, 2000)
        }
    }

    // ================= 3) KARŞILIKLI ONAY =================

    /** Ben "Tanış" dedim. Karşı taraf da kabul ederse sohbet açılır. */
    fun tanis(uc: String) {
        if (!calisiyor) return
        onaylanan += uc
        reddeden -= uc
        Bildirim.kapat(ctx, uc)
        if (uc in bekleyen) { istemci.acceptConnection(uc, yukCb); haberVer(); return }
        if (uc in bagli || uc in istekte) return
        istekte += uc
        istemci.requestConnection(benimAdim(), uc, baglantiCb)
            .addOnFailureListener { e ->
                istekte -= uc
                val kod = (e as? ApiException)?.statusCode
                val n = (deneme[uc] ?: 0) + 1
                deneme[uc] = n
                // İkisi aynı anda istediyse çakışabilir → biraz bekleyip yeniden dene
                if (kod != ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT &&
                    n < 3 && calisiyor && uc !in bagli && uc !in bekleyen) {
                    ui.postDelayed({ if (uc !in bagli && uc !in bekleyen) tanis(uc) },
                        1000L + Random.nextLong(2000))
                }
                haberVer()
            }
        haberVer()
    }

    fun reddet(uc: String) {
        Bildirim.kapat(ctx, uc)
        if (uc in bekleyen) {
            bekleyen -= uc
            try { istemci.rejectConnection(uc) } catch (_: Exception) {}
        }
        haberVer()
    }

    private val baglantiCb = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(uc: String, bilgi: ConnectionInfo) {
            val k = kisiEkle(uc, bilgi.endpointName)
            if (k == null) { istemci.rejectConnection(uc); return }
            if (!bilgi.isIncomingConnection || uc in onaylanan) {
                // İsteği ben attım ya da zaten "Tanış" demiştim → kabul
                istemci.acceptConnection(uc, yukCb)
            } else {
                bekleyen += uc
                Bildirim.istek(ctx, k)
            }
            haberVer()
        }

        override fun onConnectionResult(uc: String, s: ConnectionResolution) {
            istekte -= uc
            bekleyen -= uc
            if (s.status.isSuccess) {
                bagli += uc
                sohbet(uc) += Mesaj(false, "Sohbet açıldı. İkiniz de onayladınız.", sistem = true)
                yolla(uc, "P|${Profil.ad(ctx)}|${Profil.not(ctx)}")
                kisiler[uc]?.let { Bildirim.baglandi(ctx, it) }
            } else if (s.status.statusCode == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) {
                reddeden += uc
                onaylanan -= uc
            }
            haberVer()
        }

        override fun onDisconnected(uc: String) {
            if (bagli.remove(uc)) sohbet(uc) += Mesaj(false, "Bağlantı koptu.", sistem = true)
            onaylanan -= uc
            haberVer()
        }
    }

    // ================= 4) SOHBET =================

    private fun yolla(uc: String, ham: String) {
        istemci.sendPayload(uc, Payload.fromBytes(ham.toByteArray(Charsets.UTF_8)))
    }

    fun gonder(uc: String, yazi: String) {
        if (uc !in bagli || yazi.isBlank()) return
        yolla(uc, "M|$yazi")
        sohbet(uc) += Mesaj(true, yazi)
        haberVer()
    }

    fun bitir(uc: String) {
        try { istemci.disconnectFromEndpoint(uc) } catch (_: Exception) {}
        if (bagli.remove(uc)) sohbet(uc) += Mesaj(false, "Sohbeti bitirdin.", sistem = true)
        onaylanan -= uc
        haberVer()
    }

    private val yukCb = object : PayloadCallback() {
        override fun onPayloadReceived(uc: String, yuk: Payload) {
            val s = String(yuk.asBytes() ?: return, Charsets.UTF_8)
            val k = kisiler[uc]
            when {
                s.startsWith("P|") -> {
                    val p = s.split("|", limit = 3)
                    k?.ad = p.getOrElse(1) { "" }
                    k?.not = p.getOrElse(2) { "" }
                }
                s.startsWith("M|") -> {
                    val yazi = s.substring(2)
                    sohbet(uc) += Mesaj(false, yazi)
                    if (acikSohbet != uc && k != null) Bildirim.mesaj(ctx, k, yazi)
                }
            }
            haberVer()
        }
        override fun onPayloadTransferUpdate(uc: String, g: PayloadTransferUpdate) {}
    }
}
