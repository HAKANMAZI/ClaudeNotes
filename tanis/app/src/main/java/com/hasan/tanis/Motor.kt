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
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import org.json.JSONObject
import java.security.PublicKey
import javax.crypto.spec.SecretKeySpec
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * TANIŞ MOTORU — iki yoldan kişi bulur:
 *
 *  A) BLUETOOTH (5-20 m, internetsiz)
 *     Her telefon küçük bir yayın yapar: jeton + meslek + aradığı meslekler.
 *     Sinyal gücünden (RSSI) yaklaşık mesafe hesaplanır.
 *
 *  B) KONUM + İNTERNET (50 m - 1 km)
 *     Dünya 0,02 derecelik hücrelere bölünür (~2 km). Her telefon kendi
 *     hücresine "buradayım" yayınlar, kendi hücresini + 8 komşusunu dinler.
 *     Mesafe iki GPS noktası arasından hesaplanır.
 *
 *  Aynı kişi iki yoldan da görülebilir: ikisi de aynı "jeton"u kullanır, tek kişi sayılır.
 *  Tanışma isteği, kabul ve sohbet internet kanalından, uçtan uca şifreli gider.
 */
object Motor {
    private const val KOK = "tanis/v2"
    private val BLE_UUID: ParcelUuid = ParcelUuid.fromString("0000A7A7-0000-1000-8000-00805F9B34FB")
    private const val OLCUM_1M = -59.0   // 1 metredeki tahmini sinyal gücü
    private const val ORTAM = 2.5        // iç mekân / kalabalık zayıflama katsayısı
    private const val HUCRE = 0.02       // derece (~2 km)

    /** Bir kişi. Ad ve not sadece iki taraf onaylayınca dolar. */
    class Kisi(val jeton: String) {
        var meslek = -1
        var arar: Set<Int> = emptySet()
        var lat = 0.0; var lon = 0.0; var konumZaman = 0L
        var rssi: Double? = null; var rssiZaman = 0L
        var anahtar: PublicKey? = null
        var sir: SecretKeySpec? = null
        var ad = ""; var not = ""
        var sonGorulme = 0L
    }

    data class Olcum(val metre: Double, val bluetooth: Boolean)
    data class Mesaj(val benden: Boolean, val yazi: String, val sistem: Boolean = false,
                     val zaman: Long = System.currentTimeMillis())

    private lateinit var ctx: Context
    private val ui = Handler(Looper.getMainLooper())

    var calisiyor = false; private set
    var internet = false; private set
    var bluetooth = false; private set
    var konumVar = false; private set
    var limitMetre = 10
    var acikSohbet: String? = null

    private var jeton = ""
    private var benLat = 0.0
    private var benLon = 0.0

    val kisiler = linkedMapOf<String, Kisi>()       // jeton -> kişi
    val onaylanan = mutableSetOf<String>()           // ben "Tanış" dedim
    val bekleyen = mutableSetOf<String>()            // o istedi, benim cevabımı bekliyor
    val reddeden = mutableSetOf<String>()
    val bagli = mutableSetOf<String>()               // sohbet açık
    private val bildirilen = mutableSetOf<String>()
    val sohbetler = mutableMapOf<String, MutableList<Mesaj>>()

    private var ag: Ag? = null

    // ---------- Ekranları haberdar etme ----------
    private val dinleyiciler = mutableSetOf<() -> Unit>()
    fun dinle(f: () -> Unit) { dinleyiciler += f }
    fun birak(f: () -> Unit) { dinleyiciler -= f }
    private fun haberVer() = ui.post { dinleyiciler.toList().forEach { it() } }

    fun sohbet(j: String) = sohbetler.getOrPut(j) { mutableListOf() }
    private fun benimKutum() = "$KOK/u/$jeton"

    // ================= FİLTRE ve MESAFE =================

    /** Bu kişinin mesleği benim aradıklarım arasında mı? (boş liste = herkes) */
    fun eslesir(k: Kisi): Boolean {
        if (k.meslek < 0) return false
        val aranan = Profil.arananlar(ctx)
        return aranan.isEmpty() || k.meslek in aranan
    }

    /** O da benim mesleğimi arıyor mu? → "Seni de arıyor" rozeti */
    fun beniArar(k: Kisi): Boolean = k.arar.isEmpty() || Profil.meslek(ctx) in k.arar

    /** Yakında Bluetooth ölçümü daha doğru; yoksa GPS. */
    fun mesafe(k: Kisi): Olcum? {
        val simdi = System.currentTimeMillis()
        val r = k.rssi
        if (r != null && simdi - k.rssiZaman < 15_000)
            return Olcum(10.0.pow((OLCUM_1M - r) / (10 * ORTAM)), true)
        if (konumVar && k.konumZaman > 0 && simdi - k.konumZaman < 90_000)
            return Olcum(haversine(benLat, benLon, k.lat, k.lon), false)
        return null
    }

    /** İki GPS noktası arası metre (dünya küre kabulü) */
    private fun haversine(a1: Double, o1: Double, a2: Double, o2: Double): Double {
        val r = 6_371_000.0
        val da = Math.toRadians(a2 - a1); val dO = Math.toRadians(o2 - o1)
        val h = sin(da / 2).pow(2) + cos(Math.toRadians(a1)) * cos(Math.toRadians(a2)) * sin(dO / 2).pow(2)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }

    // ================= BAŞLAT / DURDUR =================

    fun baslat(c: Context) {
        if (calisiyor) return
        ctx = c.applicationContext
        jeton = ByteArray(4).also { Random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        Kripto.yeni()
        calisiyor = true
        bleBaslat()
        konumBaslat()
        ag = Ag(::agMesaji) { b -> internet = b; if (b) varligiYayinla(); haberVer() }
            .also { it.baslat(jeton, benimKutum()) }
        ui.postDelayed(denetle, 2000)
        ui.postDelayed(yayinDongusu, 3000)
        haberVer()
    }

    @SuppressLint("MissingPermission")
    fun durdur() {
        if (!calisiyor) return
        calisiyor = false
        ui.removeCallbacks(denetle); ui.removeCallbacks(yayinDongusu)
        bagli.toList().forEach { dogrudan(it, "bitir") }
        try { yayinci?.stopAdvertising(yayinCb) } catch (_: Exception) {}
        try { tarayici?.stopScan(taramaCb) } catch (_: Exception) {}
        try { konumIstemci?.removeLocationUpdates(konumCb) } catch (_: Exception) {}
        ui.postDelayed({ ag?.kapat(); ag = null }, 500)   // "bitir" mesajı gitsin
        internet = false; bluetooth = false; konumVar = false
        kisiler.clear(); onaylanan.clear(); bekleyen.clear(); reddeden.clear()
        bagli.clear(); bildirilen.clear()
        haberVer()
    }

    // ================= A) BLUETOOTH =================

    private var yayinci: BluetoothLeAdvertiser? = null
    private var tarayici: BluetoothLeScanner? = null
    private val yayinCb = object : AdvertiseCallback() {}

    /** Yayın içeriği (10 bayt): jeton(4) + meslek(1) + aradığım meslekler(5) */
    private fun bleVerisi(): ByteArray {
        val j = jeton.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return j + byteArrayOf(Profil.meslek(ctx).toByte()) + Profil.maske(Profil.arananlar(ctx))
    }

    private val taramaCb = object : ScanCallback() {
        override fun onScanResult(tip: Int, r: ScanResult) {
            val v = r.scanRecord?.getServiceData(BLE_UUID) ?: return
            if (v.size < 10) return
            val j = v.copyOfRange(0, 4).joinToString("") { "%02x".format(it) }
            val meslek = v[4].toInt()
            val arar = Profil.maskeCoz(v.copyOfRange(5, 10))
            ui.post {
                if (!calisiyor || j == jeton) return@post
                val k = kisiler.getOrPut(j) { Kisi(j) }
                k.meslek = meslek; k.arar = arar
                val eski = k.rssi
                // Sinyal titrek: yumuşatılmış ortalama
                k.rssi = if (eski == null) r.rssi.toDouble() else eski * 0.7 + r.rssi * 0.3
                k.rssiZaman = System.currentTimeMillis()
                k.sonGorulme = k.rssiZaman
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun bleBaslat() {
        val adaptor = ctx.getSystemService(BluetoothManager::class.java)?.adapter
        if (adaptor == null || !adaptor.isEnabled) { bluetooth = false; return }
        bluetooth = true
        try {
            yayinci = adaptor.bluetoothLeAdvertiser
            val ayar = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(false).build()
            val veri = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceData(BLE_UUID, bleVerisi()).build()
            yayinci?.startAdvertising(ayar, veri, yayinCb)
        } catch (_: Exception) {}
        try {
            tarayici = adaptor.bluetoothLeScanner
            val filtre = ScanFilter.Builder()
                .setServiceData(BLE_UUID, ByteArray(4), ByteArray(4)).build()   // boş maske: hepsini al
            val ayar = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
            tarayici?.startScan(listOf(filtre), ayar, taramaCb)
        } catch (_: Exception) {}
    }

    // ================= B) KONUM + İNTERNET =================

    private var konumIstemci: FusedLocationProviderClient? = null

    private val konumCb = object : LocationCallback() {
        override fun onLocationResult(s: LocationResult) {
            val l = s.lastLocation ?: return
            benLat = l.latitude; benLon = l.longitude
            val ilk = !konumVar
            konumVar = true
            ag?.hucreler(komsuHucreler(), benimKutum())
            if (ilk) varligiYayinla()
        }
    }

    @SuppressLint("MissingPermission")
    private fun konumBaslat() {
        try {
            konumIstemci = LocationServices.getFusedLocationProviderClient(ctx)
            val istek = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000)
                .setMinUpdateIntervalMillis(5_000).build()
            konumIstemci?.requestLocationUpdates(istek, konumCb, Looper.getMainLooper())
        } catch (_: Exception) {}
    }

    private fun hucre(a: Double, o: Double) = "${floor(a / HUCRE).toInt()}_${floor(o / HUCRE).toInt()}"

    /** Kendi hücrem + 8 komşu = en az ~1,7 km her yöne → 1 km sınırı rahat kapsanır */
    private fun komsuHucreler(): Set<String> {
        val i = floor(benLat / HUCRE).toInt(); val j = floor(benLon / HUCRE).toInt()
        val s = mutableSetOf<String>()
        for (di in -1..1) for (dj in -1..1) s += "$KOK/h/${i + di}_${j + dj}"
        return s
    }

    /** Konumu ~10 m'ye yuvarlayıp kendi hücreme "buradayım" de (15 sn'de bir). */
    private fun varligiYayinla() {
        if (!konumVar || !internet) return
        val o = JSONObject()
            .put("j", jeton)
            .put("m", Profil.meslek(ctx))
            .put("a", Profil.maske(Profil.arananlar(ctx)).joinToString("") { "%02x".format(it) })
            .put("la", (benLat * 10_000).roundToLong() / 10_000.0)
            .put("lo", (benLon * 10_000).roundToLong() / 10_000.0)
            .put("k", Kripto.acikAnahtar())
        ag?.yayinla("$KOK/h/${hucre(benLat, benLon)}", o.toString())
    }

    private val yayinDongusu = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            varligiYayinla()
            ui.postDelayed(this, 15_000)
        }
    }

    private fun anahtarAyarla(k: Kisi, s: String?) {
        if (k.anahtar != null || s.isNullOrEmpty()) return
        val p = Kripto.anahtarCoz(s) ?: return
        k.anahtar = p
        k.sir = Kripto.ortakAnahtar(p)
    }

    private fun maskeHex(s: String): Set<Int> = try {
        Profil.maskeCoz(s.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
    } catch (_: Exception) { emptySet() }

    /** İnternetten gelen her şey buradan geçer. */
    private fun agMesaji(konu: String, veri: String) {
        if (!calisiyor) return
        val o = try { JSONObject(veri) } catch (_: Exception) { return }
        if (konu.startsWith("$KOK/h/")) {
            // ---- Biri "buradayım" dedi ----
            val j = o.optString("j"); if (j.isEmpty() || j == jeton) return
            val k = kisiler.getOrPut(j) { Kisi(j) }
            k.meslek = o.optInt("m", -1)
            k.arar = maskeHex(o.optString("a"))
            k.lat = o.optDouble("la"); k.lon = o.optDouble("lo")
            k.konumZaman = System.currentTimeMillis(); k.sonGorulme = k.konumZaman
            anahtarAyarla(k, o.optString("k"))
            return
        }
        if (konu != benimKutum()) return
        // ---- Bana özel mesaj ----
        val f = o.optString("f"); if (f.isEmpty() || f == jeton) return
        val k = kisiler.getOrPut(f) { Kisi(f) }
        if (o.has("m")) k.meslek = o.optInt("m", k.meslek)
        k.sonGorulme = System.currentTimeMillis()
        anahtarAyarla(k, o.optString("k"))
        val d = o.optString("d")
        when (o.optString("t")) {
            "istek" -> when {
                f in bagli -> {}
                f in onaylanan -> { dogrudan(f, "kabul"); sohbetAc(f) }   // ikimiz de istedik
                else -> { bekleyen += f; reddeden -= f; Bildirim.istek(ctx, k) }
            }
            "kabul" -> if (f in onaylanan && f !in bagli) sohbetAc(f)
            "red" -> { reddeden += f; onaylanan -= f }
            "profil" -> k.sir?.let { s -> Kripto.coz(s, d)?.split("|", limit = 2)?.let {
                k.ad = it.getOrElse(0) { "" }; k.not = it.getOrElse(1) { "" } } }
            "msj" -> if (f in bagli) k.sir?.let { s ->
                val yazi = Kripto.coz(s, d) ?: return@let
                sohbet(f) += Mesaj(false, yazi)
                if (acikSohbet != f) Bildirim.mesaj(ctx, k, yazi)
            }
            "bitir" -> if (bagli.remove(f)) {
                sohbet(f) += Mesaj(false, "Karşı taraf sohbeti bitirdi.", sistem = true)
                onaylanan -= f
            }
        }
        haberVer()
    }

    /** Kişiye özel kutusuna mesaj at. Hassas içerik (d) şifrelenir. */
    private fun dogrudan(j: String, tur: String, acik: String? = null) {
        val o = JSONObject().put("t", tur).put("f", jeton)
            .put("m", Profil.meslek(ctx)).put("k", Kripto.acikAnahtar())
        if (acik != null) {
            val s = kisiler[j]?.sir ?: return
            o.put("d", Kripto.sifrele(s, acik))
        }
        ag?.yayinla("$KOK/u/$j", o.toString(), 1)
    }

    // ================= KARŞILIKLI ONAY =================

    /** "Tanış" ya da "Kabul et". İki taraf da derse sohbet açılır. */
    fun tanis(j: String): String? {
        if (!calisiyor) return null
        if (!internet) return "Tanışmak için internet gerekli."
        onaylanan += j; reddeden -= j
        Bildirim.kapat(ctx, j)
        if (j in bekleyen) { dogrudan(j, "kabul"); sohbetAc(j) }
        else dogrudan(j, "istek")
        haberVer()
        return null
    }

    fun reddet(j: String) {
        Bildirim.kapat(ctx, j)
        if (bekleyen.remove(j)) dogrudan(j, "red")
        haberVer()
    }

    private fun sohbetAc(j: String) {
        if (!bagli.add(j)) return
        bekleyen -= j
        sohbet(j) += Mesaj(false, "Sohbet açıldı. Mesajlar uçtan uca şifreli.", sistem = true)
        dogrudan(j, "profil", "${Profil.ad(ctx)}|${Profil.not(ctx)}")
        kisiler[j]?.let { Bildirim.baglandi(ctx, it) }
        haberVer()
    }

    fun gonder(j: String, yazi: String) {
        if (j !in bagli || yazi.isBlank()) return
        dogrudan(j, "msj", yazi)
        sohbet(j) += Mesaj(true, yazi)
        haberVer()
    }

    fun bitir(j: String) {
        dogrudan(j, "bitir")
        if (bagli.remove(j)) sohbet(j) += Mesaj(false, "Sohbeti bitirdin.", sistem = true)
        onaylanan -= j
        haberVer()
    }

    // ================= 2 SANİYEDE BİR DENETİM =================

    private val denetle = object : Runnable {
        override fun run() {
            if (!calisiyor) return
            val simdi = System.currentTimeMillis()
            // 2 dakikadır görünmeyeni listeden çıkar (sohbet açıksa kalsın)
            kisiler.entries.removeAll { (j, k) -> j !in bagli && simdi - k.sonGorulme > 120_000 }
            for (k in kisiler.values) {
                if (k.jeton in bagli || k.jeton in bildirilen || !eslesir(k)) continue
                val m = mesafe(k) ?: continue
                if (m.metre <= limitMetre) {
                    bildirilen += k.jeton
                    Bildirim.yakinda(ctx, k, m)
                }
            }
            haberVer()
            ui.postDelayed(this, 2000)
        }
    }
}
