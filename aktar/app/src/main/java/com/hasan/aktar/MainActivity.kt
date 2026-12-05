package com.hasan.aktar

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * Aktar — ana ekran.
 *
 * Kural: Wi-Fi YA DA Bluetooth açık olması yeterli.
 *  • Aynı Wi-Fi'daysanız → WifiAktarim (Bluetooth'a hiç gerek yok)
 *  • Bluetooth açıksa    → YakinAktarim (Wi-Fi ağı olmadan da çalışır)
 *  • İkisi de açıksa      → ikisi birden aranır, listede Wi-Fi tercih edilir
 */
class MainActivity : Activity(), Dinleyici {

    companion object {
        private const val KOD_DOSYA_SEC = 11
        private const val KOD_IZIN = 12
    }

    private enum class Mod { BOS, GONDER, AL }

    private lateinit var wifiYolu: WifiAktarim
    private lateinit var btYolu: YakinAktarim

    private var mod = Mod.BOS
    private var bekleyenMod = Mod.BOS
    private var secilenler = listOf<Dosya>()
    private val cihazListesi = linkedMapOf<String, Cihaz>()  // ad -> cihaz
    private var baslangic = 0L

    // Arayüz parçaları
    private lateinit var durumYazi: TextView
    private lateinit var hizYazi: TextView
    private lateinit var cubuk: ProgressBar
    private lateinit var cihazKutusu: LinearLayout
    private lateinit var gecmis: TextView
    private lateinit var btnGonder: Button
    private lateinit var btnAl: Button
    private lateinit var btnDur: Button

    // Karşı tarafta görünecek ad (ör. "Galaxy A54")
    private val cihazAdi: String by lazy {
        Settings.Global.getString(contentResolver, "device_name")
            ?: "${Build.MANUFACTURER} ${Build.MODEL}"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wifiYolu = WifiAktarim(this, this)
        btYolu = YakinAktarim(this, this)
        arayuzKur()
        paylasimiAl(intent)  // Galeriden "Paylaş > Aktar" ile açıldıysa
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        paylasimiAl(intent)
    }

    override fun onDestroy() {
        hepsiniDurdur()
        super.onDestroy()
    }

    // ================= ARAYÜZ =================

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun buyukDugme(yazi: String, renk: String) = Button(this).apply {
        text = yazi
        textSize = 20f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.parseColor(renk))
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
            text = "Aktar"; textSize = 30f; setTypeface(null, Typeface.BOLD)
        })
        kok.addView(TextView(this).apply {
            text = "Biri \"Al\", diğeri \"Gönder\" desin.\n" +
                "Aynı Wi-Fi'da olmanız ya da Bluetooth'un açık olması yeterli."
            textSize = 14f
            setPadding(0, dp(6), 0, dp(6))
        })
        btnGonder = buyukDugme("📤  Dosya / Video Gönder", "#1E88E5")
        btnAl = buyukDugme("📥  Dosya Al", "#43A047")
        btnDur = buyukDugme("Durdur", "#9E9E9E").apply { visibility = View.GONE }
        btnGonder.setOnClickListener { dosyaSec() }
        btnAl.setOnClickListener { izinIsteVeBasla(Mod.AL) }
        btnDur.setOnClickListener { hepsiniDurdur(); sifirla("Durduruldu.") }

        durumYazi = TextView(this).apply {
            textSize = 17f; setTypeface(null, Typeface.BOLD); setPadding(0, dp(18), 0, dp(4))
        }
        cubuk = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; visibility = View.GONE
        }
        hizYazi = TextView(this).apply { textSize = 14f }
        cihazKutusu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        gecmis = TextView(this).apply { textSize = 13f; setPadding(0, dp(16), 0, 0) }

        listOf(btnGonder, btnAl, durumYazi, cubuk, hizYazi, cihazKutusu, btnDur, gecmis)
            .forEach { kok.addView(it) }
        setContentView(ScrollView(this).apply { addView(kok) })
        sifirla("Hazır.")
    }

    private fun sifirla(mesaj: String) {
        mod = Mod.BOS
        baslangic = 0
        durumYazi.text = mesaj
        cubuk.visibility = View.GONE
        hizYazi.text = ""
        cihazListesi.clear()
        cihazKutusu.removeAllViews()
        btnDur.visibility = View.GONE
        btnGonder.isEnabled = true
        btnAl.isEnabled = true
    }

    private fun mesgul() {
        btnGonder.isEnabled = false
        btnAl.isEnabled = false
        btnDur.visibility = View.VISIBLE
    }

    // ================= İZİNLER =================
    // Bluetooth yolu için izin istenir. Verilmezse Wi-Fi yolu yine çalışır.

    private fun btIzinleri(): List<String> {
        val l = mutableListOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,  // Nearby bunu her sürümde istiyor
            Manifest.permission.ACCESS_FINE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= 31) {
            l += Manifest.permission.BLUETOOTH_SCAN
            l += Manifest.permission.BLUETOOTH_ADVERTISE
            l += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= 33) l += Manifest.permission.NEARBY_WIFI_DEVICES
        return l
    }

    private fun eksikIzinler() =
        btIzinleri().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    private fun btAcikMi(): Boolean = try {
        getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true
    } catch (_: Exception) { false }

    private fun izinIsteVeBasla(m: Mod) {
        bekleyenMod = m
        // Bluetooth kapalıysa izin sormaya gerek yok, doğrudan Wi-Fi ile başla
        val eksik = eksikIzinler()
        if (btAcikMi() && eksik.isNotEmpty()) requestPermissions(eksik.toTypedArray(), KOD_IZIN)
        else basla(m)
    }

    override fun onRequestPermissionsResult(kod: Int, izinler: Array<out String>, sonuc: IntArray) {
        super.onRequestPermissionsResult(kod, izinler, sonuc)
        if (kod == KOD_IZIN) basla(bekleyenMod)  // izin verilmese de Wi-Fi ile devam
    }

    // ================= BAŞLAT: hangi yollar açık? =================

    private fun basla(m: Mod) {
        hepsiniDurdur()
        val wifiVar = wifiYolu.wifiVarMi()
        val btVar = btAcikMi() && eksikIzinler().isEmpty()

        if (!wifiVar && !btVar) {
            sifirla("Wi-Fi'a bağlanın ya da Bluetooth'u açın.")
            AlertDialog.Builder(this)
                .setTitle("Bağlantı yok")
                .setMessage("İki telefon aynı Wi-Fi ağında olsun ya da Bluetooth açık olsun.")
                .setPositiveButton("Tamam", null).show()
            return
        }

        mod = m
        mesgul()
        val yollar = listOfNotNull(if (wifiVar) "Wi-Fi" else null, if (btVar) "Bluetooth" else null)
            .joinToString(" + ")

        if (m == Mod.AL) {
            if (wifiVar) wifiYolu.almayaBasla(cihazAdi)
            if (btVar) btYolu.almayaBasla(cihazAdi) { ok ->
                if (!ok) kayit("ℹ️ Bluetooth ile görünür olunamadı, Wi-Fi kullanılıyor")
            }
            durumYazi.text = "Görünürsünüz ($yollar): \"$cihazAdi\"\n" +
                "Gönderen telefonda \"Gönder\"e basın."
        } else {
            if (wifiVar) wifiYolu.aramayaBasla()
            if (btVar) btYolu.aramayaBasla { ok ->
                if (!ok) kayit("ℹ️ Bluetooth araması başlamadı, Wi-Fi kullanılıyor")
            }
            durumYazi.text = "${secilenler.size} dosya seçildi.\nYakındaki telefonlar aranıyor ($yollar)…"
        }
    }

    private fun hepsiniDurdur() {
        wifiYolu.durdur()
        btYolu.durdur()
    }

    // ================= DOSYA SEÇME =================

    private fun dosyaSec() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)  // çoklu seçim
        }, KOD_DOSYA_SEC)
    }

    @Deprecated("Activity API")
    override fun onActivityResult(kod: Int, sonuc: Int, data: Intent?) {
        super.onActivityResult(kod, sonuc, data)
        if (kod != KOD_DOSYA_SEC || sonuc != RESULT_OK || data == null) return
        val uriler = mutableListOf<Uri>()
        val coklu = data.clipData
        if (coklu != null) for (i in 0 until coklu.itemCount) uriler += coklu.getItemAt(i).uri
        else data.data?.let { uriler += it }
        dosyalariHazirla(uriler)
    }

    @Suppress("DEPRECATION")
    private fun paylasimiAl(i: Intent?) {
        val uriler = when (i?.action) {
            Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE ->
                i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.toList() ?: emptyList()
            else -> emptyList()
        }
        if (uriler.isNotEmpty()) dosyalariHazirla(uriler)
    }

    // Her dosyanın adını ve boyutunu öğren
    private fun dosyalariHazirla(uriler: List<Uri>) {
        secilenler = uriler.mapNotNull { uri ->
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
                if (boyut < 0) contentResolver.openFileDescriptor(uri, "r")?.use { boyut = it.statSize }
            } catch (_: Exception) {}
            if (boyut >= 0) Dosya(uri, ad, boyut) else null
        }
        if (secilenler.isEmpty()) sifirla("Seçilen dosya açılamadı.")
        else izinIsteVeBasla(Mod.GONDER)
    }

    // ================= CİHAZ LİSTESİ =================

    private fun listeyiCiz() {
        cihazKutusu.removeAllViews()
        for (c in cihazListesi.values) {
            val etiket = if (c.yol == Yol.WIFI) "📶 Wi-Fi" else "🔵 Bluetooth"
            cihazKutusu.addView(Button(this).apply {
                text = "📱  ${c.ad}\n$etiket"
                textSize = 17f
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener { cihazaGonder(c) }
            })
        }
    }

    private fun cihazaGonder(c: Cihaz) {
        cihazKutusu.removeAllViews()
        durumYazi.text = "${c.ad} cihazına bağlanılıyor…"
        if (c.yol == Yol.WIFI) wifiYolu.gonder(c.id, cihazAdi, secilenler)
        else btYolu.baglan(c.id, cihazAdi, secilenler)
    }

    // ================= Dinleyici: aktarımdan gelen olaylar =================

    override fun durum(mesaj: String) { durumYazi.text = mesaj }

    override fun cihazBulundu(c: Cihaz) {
        if (mod != Mod.GONDER) return
        val eski = cihazListesi[c.ad]
        // Aynı telefon iki yoldan da görünürse Wi-Fi'ı tercih et (daha hızlı)
        if (eski == null || (eski.yol == Yol.BLUETOOTH && c.yol == Yol.WIFI)) {
            cihazListesi[c.ad] = c
            listeyiCiz()
        }
    }

    override fun cihazKayboldu(id: String) {
        if (cihazListesi.values.removeAll { it.id == id }) listeyiCiz()
    }

    override fun onayIste(kimden: String, aciklama: String, cevap: (Boolean) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle("Dosya geliyor")
            .setMessage("\"$kimden\"\n$aciklama")
            .setCancelable(false)
            .setPositiveButton("Kabul et") { _, _ -> cevap(true) }
            .setNegativeButton("Reddet") { _, _ -> cevap(false) }
            .show()
    }

    override fun ilerleme(gecen: Long, toplam: Long) {
        if (baslangic == 0L) baslangic = System.currentTimeMillis()
        cubuk.visibility = View.VISIBLE
        if (toplam > 0) cubuk.progress = ((gecen * 1000) / toplam).toInt().coerceIn(0, 1000)
        val sn = (System.currentTimeMillis() - baslangic) / 1000.0
        val hiz = if (sn > 0) gecen / 1048576.0 / sn else 0.0
        hizYazi.text = "${Akis.boyutYazi(gecen)} / ${Akis.boyutYazi(toplam)}  •  " +
            String.format("%.1f MB/sn", hiz)
    }

    override fun kayit(satir: String) { gecmis.text = "$satir\n${gecmis.text}" }

    override fun bitti(mesaj: String) {
        val hiz = hizYazi.text
        sifirla(mesaj)
        // Bağlantıyı hemen koparma; son baytlar karşıya ulaşsın
        durumYazi.postDelayed({ if (mod == Mod.BOS) hepsiniDurdur() }, 1500)
        hizYazi.text = hiz
    }

    override fun hata(mesaj: String) {
        hepsiniDurdur()
        sifirla(mesaj)
    }
}
