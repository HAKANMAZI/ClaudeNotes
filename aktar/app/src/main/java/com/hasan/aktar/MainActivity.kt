package com.hasan.aktar

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.concurrent.Executors

/**
 * Aktar: iki Android telefon arasında hızlı dosya/video gönderme.
 * Google Nearby Connections: cihazı Bluetooth ile bulur, aktarımı
 * Wi-Fi Direct / aynı Wi-Fi üzerinden yüksek hızda yapar. İnternet gerekmez.
 */
class MainActivity : Activity() {

    companion object {
        private const val SERVIS = "com.hasan.aktar.SERVIS"
        private const val KOD_DOSYA_SEC = 11
        private const val KOD_IZIN = 12
    }

    private enum class Mod { BOS, GONDER, AL }

    private lateinit var istemci: ConnectionsClient
    private val ui = Handler(Looper.getMainLooper())
    private val arkaPlan = Executors.newSingleThreadExecutor()

    private var mod = Mod.BOS
    private var bekleyenMod = Mod.BOS
    private val secilenler = mutableListOf<Uri>()

    // Gönderen tarafı
    private val gidenDosyalar = mutableMapOf<Long, Long>()   // payloadId -> boyut
    private val gidenBitti = mutableSetOf<Long>()
    private val gidenIlerleme = mutableMapOf<Long, Long>()

    // Alan tarafı
    private val gelenAdlar = mutableMapOf<Long, String>()
    private val gelenBoyut = mutableMapOf<Long, Long>()
    private val gelenDosyalar = mutableMapOf<Long, Payload>()
    private val gelenHazir = mutableMapOf<Long, Uri>()
    private val gelenIlerleme = mutableMapOf<Long, Long>()
    private var toplamGelecek = 0L
    private var kaydedilen = 0

    private val bulunanlar = mutableMapOf<String, String>()  // endpointId -> ad
    private var bagliUc: String? = null
    private var baslangic = 0L

    // Arayüz
    private lateinit var durum: TextView
    private lateinit var hiz: TextView
    private lateinit var cubuk: ProgressBar
    private lateinit var cihazlar: LinearLayout
    private lateinit var gecmis: TextView
    private lateinit var btnGonder: Button
    private lateinit var btnAl: Button
    private lateinit var btnDur: Button

    private val cihazAdi: String by lazy {
        Settings.Global.getString(contentResolver, "device_name")
            ?: "${Build.MANUFACTURER} ${Build.MODEL}"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        istemci = Nearby.getConnectionsClient(this)
        arayuzKur()
        paylasimiAl(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        paylasimiAl(intent)
    }

    override fun onDestroy() {
        hepsiniDurdur()
        super.onDestroy()
    }

    // ---------- Arayüz ----------

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun buyukDugme(yazi: String, renk: Int): Button = Button(this).apply {
        text = yazi
        textSize = 20f
        setTextColor(Color.WHITE)
        setBackgroundColor(renk)
        isAllCaps = false
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(72)
        ).apply { topMargin = dp(12) }
    }

    private fun arayuzKur() {
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
        }
        kok.addView(TextView(this).apply {
            text = "Aktar"
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
        })
        kok.addView(TextView(this).apply {
            text = "İki telefonda da Aktar açık olsun. Biri \"Al\", diğeri \"Gönder\" desin. " +
                "İnternet gerekmez; Bluetooth ile bulur, Wi-Fi ile hızlı aktarır."
            textSize = 14f
            setPadding(0, dp(6), 0, dp(6))
        })

        btnGonder = buyukDugme("📤  Dosya / Video Gönder", Color.parseColor("#1E88E5"))
        btnAl = buyukDugme("📥  Dosya Al", Color.parseColor("#43A047"))
        btnDur = buyukDugme("Durdur", Color.parseColor("#9E9E9E")).apply { visibility = View.GONE }
        btnGonder.setOnClickListener { dosyaSec() }
        btnAl.setOnClickListener { izinliBasla(Mod.AL) }
        btnDur.setOnClickListener { hepsiniDurdur(); sifirla("Durduruldu.") }
        kok.addView(btnGonder)
        kok.addView(btnAl)

        durum = TextView(this).apply {
            textSize = 17f
            setPadding(0, dp(18), 0, dp(4))
            setTypeface(null, Typeface.BOLD)
        }
        cubuk = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            visibility = View.GONE
        }
        hiz = TextView(this).apply { textSize = 14f }
        cihazlar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gecmis = TextView(this).apply {
            textSize = 13f
            setPadding(0, dp(16), 0, 0)
        }
        kok.addView(durum)
        kok.addView(cubuk)
        kok.addView(hiz)
        kok.addView(cihazlar)
        kok.addView(btnDur)
        kok.addView(gecmis)

        setContentView(ScrollView(this).apply { addView(kok) })
        sifirla("Hazır.")
    }

    private fun sifirla(mesaj: String) {
        mod = Mod.BOS
        durum.text = mesaj
        cubuk.visibility = View.GONE
        hiz.text = ""
        cihazlar.removeAllViews()
        btnDur.visibility = View.GONE
        btnGonder.isEnabled = true
        btnAl.isEnabled = true
    }

    private fun mesgul() {
        btnGonder.isEnabled = false
        btnAl.isEnabled = false
        btnDur.visibility = View.VISIBLE
    }

    private fun gecmiseEkle(satir: String) {
        gecmis.text = "$satir\n${gecmis.text}"
    }

    // ---------- İzinler ----------

    private fun gerekenIzinler(): Array<String> {
        val l = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            l += Manifest.permission.BLUETOOTH_SCAN
            l += Manifest.permission.BLUETOOTH_ADVERTISE
            l += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= 33) {
            l += Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            l += Manifest.permission.ACCESS_FINE_LOCATION
        }
        return l.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()
    }

    private fun izinliBasla(m: Mod) {
        val eksik = gerekenIzinler()
        if (eksik.isEmpty()) {
            if (m == Mod.AL) almayaBasla() else aramayaBasla()
        } else {
            bekleyenMod = m
            requestPermissions(eksik, KOD_IZIN)
        }
    }

    override fun onRequestPermissionsResult(code: Int, izinler: Array<out String>, sonuc: IntArray) {
        super.onRequestPermissionsResult(code, izinler, sonuc)
        if (code != KOD_IZIN) return
        if (sonuc.all { it == PackageManager.PERMISSION_GRANTED }) {
            if (bekleyenMod == Mod.AL) almayaBasla() else aramayaBasla()
        } else {
            AlertDialog.Builder(this)
                .setTitle("İzin gerekli")
                .setMessage("Yakındaki cihazları bulmak için Bluetooth / Yakındaki cihazlar izni gerekiyor.")
                .setPositiveButton("Ayarlar") { _, _ ->
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)))
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
    }

    // ---------- Dosya seçme ----------

    private fun dosyaSec() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(i, KOD_DOSYA_SEC)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(code: Int, sonuc: Int, data: Intent?) {
        super.onActivityResult(code, sonuc, data)
        if (code != KOD_DOSYA_SEC || sonuc != RESULT_OK || data == null) return
        secilenler.clear()
        val coklu = data.clipData
        if (coklu != null) {
            for (k in 0 until coklu.itemCount) secilenler += coklu.getItemAt(k).uri
        } else data.data?.let { secilenler += it }
        if (secilenler.isNotEmpty()) izinliBasla(Mod.GONDER)
    }

    @Suppress("DEPRECATION")
    private fun paylasimiAl(i: Intent?) {
        if (i == null) return
        val liste = when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE ->
                i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.toList() ?: emptyList()
            else -> emptyList()
        }
        if (liste.isEmpty()) return
        hepsiniDurdur()
        secilenler.clear()
        secilenler += liste
        izinliBasla(Mod.GONDER)
    }

    private fun adVeBoyut(uri: Uri): Pair<String, Long> {
        var ad = "dosya"
        var boyut = -1L
        try {
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val a = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val b = c.getColumnIndex(OpenableColumns.SIZE)
                    if (a >= 0) c.getString(a)?.let { ad = it }
                    if (b >= 0 && !c.isNull(b)) boyut = c.getLong(b)
                }
            }
        } catch (_: Exception) { }
        return ad to boyut
    }

    // ---------- Bağlantı ----------

    private val baglantiCb = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(uc: String, bilgi: ConnectionInfo) {
            @Suppress("DEPRECATION")
            val kod = bilgi.authenticationToken
            if (mod == Mod.GONDER) {
                durum.text = "Bağlanıyor… Kod: $kod\nKarşı telefonda onaylayın."
                istemci.acceptConnection(uc, yukCb)
            } else {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Dosya geliyor")
                    .setMessage("\"${bilgi.endpointName}\" size dosya göndermek istiyor.\n\nKod: $kod")
                    .setCancelable(false)
                    .setPositiveButton("Kabul et") { _, _ -> istemci.acceptConnection(uc, yukCb) }
                    .setNegativeButton("Reddet") { _, _ -> istemci.rejectConnection(uc) }
                    .show()
            }
        }

        override fun onConnectionResult(uc: String, sonuc: ConnectionResolution) {
            if (sonuc.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                bagliUc = uc
                if (mod == Mod.GONDER) {
                    istemci.stopDiscovery()
                    gonder(uc)
                } else {
                    istemci.stopAdvertising()
                    durum.text = "Bağlandı, dosyalar alınıyor…"
                }
            } else {
                durum.text = "Bağlantı kurulamadı. Tekrar deneyin."
            }
        }

        override fun onDisconnected(uc: String) {
            bagliUc = null
            if (mod != Mod.AL) return
            if (gelenAdlar.isEmpty()) { hepsiniDurdur(); sifirla("Bağlantı koptu.") }
            else {
                // Gönderen işini bitirdi; kayıtlar arka planda tamamlanır
                hepsiniDurdur()
                mod = Mod.BOS
                btnGonder.isEnabled = true
                btnAl.isEnabled = true
                btnDur.visibility = View.GONE
                if (kaydedilen < gelenAdlar.size) durum.text = "Kaydediliyor…"
            }
        }
    }

    private val bulmaCb = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(uc: String, bilgi: DiscoveredEndpointInfo) {
            bulunanlar[uc] = bilgi.endpointName
            cihazListesiniCiz()
        }

        override fun onEndpointLost(uc: String) {
            bulunanlar.remove(uc)
            cihazListesiniCiz()
        }
    }

    private fun cihazListesiniCiz() {
        cihazlar.removeAllViews()
        for ((uc, ad) in bulunanlar) {
            cihazlar.addView(Button(this).apply {
                text = "📱  $ad"
                textSize = 18f
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener {
                    durum.text = "$ad cihazına bağlanılıyor…"
                    cihazlar.removeAllViews()
                    istemci.requestConnection(cihazAdi, uc, baglantiCb)
                        .addOnFailureListener { hataGoster("Bağlanamadı", it) }
                }
            })
        }
    }

    private fun almayaBasla() {
        hepsiniDurdur()
        mod = Mod.AL
        gelenAdlar.clear(); gelenBoyut.clear(); gelenDosyalar.clear()
        gelenHazir.clear(); gelenIlerleme.clear()
        toplamGelecek = 0; kaydedilen = 0
        mesgul()
        val ayar = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        istemci.startAdvertising(cihazAdi, SERVIS, baglantiCb, ayar)
            .addOnSuccessListener {
                durum.text = "Görünürsünüz: \"$cihazAdi\"\nGönderen telefonda \"Gönder\"e basın."
            }
            .addOnFailureListener { hataGoster("Alma başlatılamadı", it) }
    }

    private fun aramayaBasla() {
        hepsiniDurdur()
        mod = Mod.GONDER
        bulunanlar.clear()
        gidenDosyalar.clear(); gidenBitti.clear(); gidenIlerleme.clear()
        mesgul()
        durum.text = "${secilenler.size} dosya seçildi.\nYakındaki telefonlar aranıyor…"
        val ayar = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()
        istemci.startDiscovery(SERVIS, bulmaCb, ayar)
            .addOnFailureListener { hataGoster("Arama başlatılamadı", it) }
    }

    private fun hepsiniDurdur() {
        try {
            istemci.stopAdvertising()
            istemci.stopDiscovery()
            istemci.stopAllEndpoints()
        } catch (_: Exception) { }
        bagliUc = null
    }

    private fun hataGoster(baslik: String, e: Exception) {
        sifirla("$baslik.")
        AlertDialog.Builder(this)
            .setTitle(baslik)
            .setMessage("Bluetooth, Wi-Fi ve Konum açık olsun, sonra tekrar deneyin.\n\n(${e.message})")
            .setPositiveButton("Tamam", null)
            .show()
    }

    // ---------- Gönderme ----------

    private fun gonder(uc: String) {
        baslangic = System.currentTimeMillis()
        cubuk.progress = 0
        cubuk.visibility = View.VISIBLE
        val yukler = mutableListOf<Payload>()
        for (uri in secilenler) {
            try {
                val pfd = contentResolver.openFileDescriptor(uri, "r") ?: continue
                val (ad, boyut) = adVeBoyut(uri)
                val yuk = Payload.fromFile(pfd)
                val gercekBoyut = if (boyut > 0) boyut else pfd.statSize
                gidenDosyalar[yuk.id] = gercekBoyut
                // Önce tüm dosya adları gider, alıcı ne geleceğini bilsin
                val bilgi = "${yuk.id}|$gercekBoyut|$ad".toByteArray(Charsets.UTF_8)
                istemci.sendPayload(uc, Payload.fromBytes(bilgi))
                yukler += yuk
            } catch (e: Exception) {
                gecmiseEkle("⚠️ Açılamadı: ${uri.lastPathSegment}")
            }
        }
        for (yuk in yukler) istemci.sendPayload(uc, yuk)
        val gonderilen = yukler.size
        durum.text = "Gönderiliyor: $gonderilen dosya"
        if (gonderilen == 0) sifirla("Gönderilecek dosya açılamadı.")
    }

    // ---------- Yük (payload) geri çağrıları ----------

    private val yukCb = object : PayloadCallback() {
        override fun onPayloadReceived(uc: String, yuk: Payload) {
            when (yuk.type) {
                Payload.Type.BYTES -> {
                    val metin = String(yuk.asBytes() ?: return, Charsets.UTF_8)
                    val p = metin.split("|", limit = 3)
                    if (p.size < 3) return
                    val id = p[0].toLongOrNull() ?: return
                    val boyut = p[1].toLongOrNull() ?: 0L
                    gelenAdlar[id] = p[2]
                    gelenBoyut[id] = boyut
                    toplamGelecek += maxOf(boyut, 0L)
                    if (baslangic == 0L || cubuk.visibility != View.VISIBLE) {
                        baslangic = System.currentTimeMillis()
                        cubuk.progress = 0
                        cubuk.visibility = View.VISIBLE
                    }
                    durum.text = "Alınıyor: ${gelenAdlar.size} dosya"
                    gelenHazir.remove(id)?.let { kaydet(id, it) }
                }
                Payload.Type.FILE -> gelenDosyalar[yuk.id] = yuk
                else -> { }
            }
        }

        override fun onPayloadTransferUpdate(uc: String, g: PayloadTransferUpdate) {
            val id = g.payloadId
            if (mod == Mod.GONDER) {
                if (!gidenDosyalar.containsKey(id)) return
                gidenIlerleme[id] = g.bytesTransferred
                ilerlemeYaz(gidenIlerleme.values.sum(), gidenDosyalar.values.sum())
                if (g.status == PayloadTransferUpdate.Status.SUCCESS) {
                    gidenBitti += id
                    if (gidenBitti.size == gidenDosyalar.size) {
                        gecmiseEkle("✅ ${gidenDosyalar.size} dosya gönderildi (${sure()})")
                        ui.postDelayed({ hepsiniDurdur(); sifirla("Gönderim tamamlandı ✅") }, 1500)
                    }
                } else if (g.status == PayloadTransferUpdate.Status.FAILURE ||
                    g.status == PayloadTransferUpdate.Status.CANCELED) {
                    gecmiseEkle("❌ Bir dosya gönderilemedi")
                }
            } else if (mod == Mod.AL) {
                if (!gelenDosyalar.containsKey(id)) return
                gelenIlerleme[id] = g.bytesTransferred
                ilerlemeYaz(gelenIlerleme.values.sum(), maxOf(toplamGelecek, g.totalBytes))
                if (g.status == PayloadTransferUpdate.Status.SUCCESS) {
                    val uri = gelenDosyalar[id]?.asFile()?.asUri() ?: return
                    if (gelenAdlar.containsKey(id)) kaydet(id, uri) else gelenHazir[id] = uri
                } else if (g.status == PayloadTransferUpdate.Status.FAILURE ||
                    g.status == PayloadTransferUpdate.Status.CANCELED) {
                    gecmiseEkle("❌ ${gelenAdlar[id] ?: "Dosya"} alınamadı")
                }
            }
        }
    }

    private fun sure(): String {
        val sn = (System.currentTimeMillis() - baslangic) / 1000.0
        return String.format("%.1f sn", sn)
    }

    private fun boyutYazi(b: Long): String = when {
        b >= 1L shl 30 -> String.format("%.2f GB", b / 1073741824.0)
        b >= 1L shl 20 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1L shl 10 -> String.format("%.0f KB", b / 1024.0)
        else -> "$b B"
    }

    private fun ilerlemeYaz(gecen: Long, toplam: Long) {
        if (toplam > 0) cubuk.progress = ((gecen * 1000) / toplam).toInt().coerceIn(0, 1000)
        val sn = (System.currentTimeMillis() - baslangic) / 1000.0
        val mbs = if (sn > 0) gecen / 1048576.0 / sn else 0.0
        hiz.text = "${boyutYazi(gecen)} / ${boyutYazi(toplam)}   •   ${String.format("%.1f", mbs)} MB/sn"
    }

    // ---------- Kaydetme: İndirilenler/Aktar ----------

    private fun kaydet(id: Long, kaynak: Uri) {
        val ad = gelenAdlar[id] ?: "dosya_$id"
        arkaPlan.execute {
            try {
                val uzanti = ad.substringAfterLast('.', "").lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(uzanti)
                    ?: "application/octet-stream"
                val degerler = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, ad)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "Download/Aktar")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val hedef = contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, degerler
                ) ?: throw Exception("Kayıt yeri açılamadı")
                contentResolver.openInputStream(kaynak).use { giris ->
                    contentResolver.openOutputStream(hedef).use { cikis ->
                        if (giris == null || cikis == null) throw Exception("Akış açılamadı")
                        giris.copyTo(cikis, 1 shl 20)
                    }
                }
                degerler.clear()
                degerler.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(hedef, degerler, null, null)
                try { contentResolver.delete(kaynak, null, null) } catch (_: Exception) { }
                ui.post {
                    kaydedilen++
                    gecmiseEkle("✅ $ad  →  İndirilenler/Aktar")
                    if (kaydedilen >= gelenAdlar.size && gelenHazir.isEmpty()) {
                        cubuk.progress = 1000
                        durum.text = "Alındı: $kaydedilen dosya (${sure()}) ✅\nİndirilenler/Aktar klasöründe."
                    }
                }
            } catch (e: Exception) {
                ui.post { gecmiseEkle("❌ $ad kaydedilemedi: ${e.message}") }
            }
        }
    }
}
