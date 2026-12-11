package com.hasan.tanis

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Ana ekran — yukarıdan aşağıya:
 *  1) Mavi başlık: durum (internet / Bluetooth / konum)
 *  2) Profilim: meslek (listeden), ad, kısa not
 *  3) Kimi arıyorsun?: meslek filtresi (boş = herkes)
 *  4) Mesafe: 5 m … 1 km
 *  5) Keşfi başlat / durdur
 *  6) Yakındakiler: sadece filtreye uyanlar, yakından uzağa
 */
class MainActivity : AppCompatActivity() {

    private lateinit var durumYazi: TextView
    private lateinit var isiklar: TextView
    private lateinit var meslekDugme: MaterialButton
    private lateinit var adKutu: TextInputEditText
    private lateinit var notKutu: TextInputEditText
    private lateinit var arananGrup: ChipGroup
    private lateinit var mesafeGrup: ChipGroup
    private lateinit var mesafeNot: TextView
    private lateinit var btnBaslat: MaterialButton
    private lateinit var liste: LinearLayout

    private val ui = Handler(Looper.getMainLooper())
    private val yenile: () -> Unit = { listeyiYenile() }
    private val periyodik = object : Runnable {
        override fun run() { listeyiYenile(); ui.postDelayed(this, 2000) }
    }

    private fun dp(x: Int) = Ui.dp(this, x)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        arayuzKur()
    }

    override fun onResume() {
        super.onResume()
        Motor.dinle(yenile)
        ui.post(periyodik)
    }

    override fun onPause() {
        Motor.birak(yenile)
        ui.removeCallbacks(periyodik)
        Profil.adNotKaydet(this, adKutu.text.toString(), notKutu.text.toString())
        super.onPause()
    }

    // ================= ARAYÜZ =================

    private fun arayuzKur() {
        val kok = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ---- 1) Başlık ----
        val baslik = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.ANA)
            setPadding(dp(20), dp(20), dp(20), dp(18))
        }
        baslik.addView(TextView(this).apply {
            text = "Tanış"; textSize = 28f; setTypeface(null, Typeface.BOLD); setTextColor(Ui.BEYAZ)
        })
        baslik.addView(TextView(this).apply {
            text = "Yakınındaki meslek sahipleriyle tanış"; textSize = 14f; setTextColor(0xCCFFFFFF.toInt())
        })
        durumYazi = TextView(this).apply {
            textSize = 14f; setTextColor(Ui.BEYAZ); setPadding(0, dp(12), 0, 0)
        }
        isiklar = TextView(this).apply { textSize = 12f; setTextColor(0xCCFFFFFF.toInt()) }
        baslik.addView(durumYazi); baslik.addView(isiklar)
        kok.addView(baslik)

        val icerik = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }

        // ---- 2) Profilim ----
        val (k1, p1) = Ui.kart(this, "Profilim", "Önce sadece meslek görünür. Ad ve not, ikiniz de onaylayınca paylaşılır.")
        meslekDugme = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            isAllCaps = false; textSize = 15f; gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setOnClickListener { meslekSec() }
        }
        p1.addView(meslekDugme)
        adKutu = TextInputEditText(this).apply { setText(Profil.ad(this@MainActivity)) }
        notKutu = TextInputEditText(this).apply { setText(Profil.not(this@MainActivity)) }
        p1.addView(alan("Adın", adKutu))
        p1.addView(alan("Kısa not (ör. İş birliğine açığım)", notKutu))
        icerik.addView(k1)

        // ---- 3) Kimi arıyorsun? (meslek → meslek filtresi) ----
        val (k2, p2) = Ui.kart(this, "Kimi arıyorsun?", "Sadece seçtiğin mesleklerden bildirim alırsın. Boş bırakırsan herkes.")
        arananGrup = ChipGroup(this)
        p2.addView(arananGrup)
        icerik.addView(k2)

        // ---- 4) Mesafe ----
        val (k3, p3) = Ui.kart(this, "Bildirim mesafesi", null)
        mesafeGrup = ChipGroup(this).apply { isSingleSelection = true; isSelectionRequired = true }
        val kayitli = Profil.mesafe(this)
        for (m in Profil.MESAFELER) {
            val cip = Ui.secimCipi(this, Ui.mesafeEtiket(m)).apply {
                id = View.generateViewId(); tag = m; isChecked = m == kayitli
            }
            mesafeGrup.addView(cip)
        }
        mesafeGrup.setOnCheckedStateChangeListener { g, _ ->
            val m = g.findViewById<Chip>(g.checkedChipId)?.tag as? Int ?: return@setOnCheckedStateChangeListener
            Profil.mesafeKaydet(this, m); Motor.limitMetre = m; mesafeNotuYaz()
        }
        mesafeNot = TextView(this).apply { textSize = 12f; setTextColor(Ui.IKINCIL); setPadding(0, dp(6), 0, 0) }
        p3.addView(mesafeGrup); p3.addView(mesafeNot)
        icerik.addView(k3)

        // ---- 5) Başlat ----
        btnBaslat = MaterialButton(this).apply {
            isAllCaps = false; textSize = 17f; cornerRadius = dp(28)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56))
                .apply { topMargin = dp(16) }
            setOnClickListener { if (Motor.calisiyor) durdur() else izinIsteVeBasla() }
        }
        icerik.addView(btnBaslat)

        // ---- 6) Yakındakiler ----
        icerik.addView(TextView(this).apply {
            text = "Yakındakiler"; textSize = 20f; setTypeface(null, Typeface.BOLD); setTextColor(Ui.YAZI)
            setPadding(dp(4), dp(22), 0, dp(2))
        })
        liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        icerik.addView(liste)

        kok.addView(ScrollView(this).apply {
            addView(icerik)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        })
        setContentView(kok)

        meslekDugmesiYaz(); arananCipleri(); mesafeNotuYaz(); listeyiYenile()
    }

    private fun alan(ipucu: String, kutu: TextInputEditText) =
        TextInputLayout(this, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = ipucu
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            addView(kutu)
            kutu.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    Profil.adNotKaydet(this@MainActivity, adKutu.text.toString(), notKutu.text.toString())
                }
            })
        }

    // ---------- Meslek seçimi (tek) ----------
    private fun meslekDugmesiYaz() {
        val m = Profil.meslek(this)
        meslekDugme.text = if (m < 0) "Mesleğini seç  ▾" else "Mesleğim: ${Profil.meslekAdi(m)}  ▾"
    }

    private fun meslekSec() {
        if (Motor.calisiyor) { uyari("Değiştirmek için önce keşfi durdur."); return }
        MaterialAlertDialogBuilder(this)
            .setTitle("Mesleğin")
            .setSingleChoiceItems(Profil.MESLEKLER.toTypedArray(), Profil.meslek(this)) { d, i ->
                Profil.meslekKaydet(this, i); meslekDugmesiYaz(); d.dismiss()
            }.show()
    }

    // ---------- Aranan meslekler (çoklu) ----------
    private fun arananCipleri() {
        arananGrup.removeAllViews()
        val secili = Profil.arananlar(this)
        if (secili.isEmpty()) arananGrup.addView(Chip(this).apply { text = "Herkes"; isClickable = false })
        for (i in secili.sorted()) {
            arananGrup.addView(Chip(this).apply {
                text = Profil.meslekAdi(i)
                isCloseIconVisible = true
                setOnCloseIconClickListener {
                    if (Motor.calisiyor) { uyari("Değiştirmek için önce keşfi durdur."); return@setOnCloseIconClickListener }
                    Profil.arananKaydet(this@MainActivity, secili - i); arananCipleri()
                }
            })
        }
        arananGrup.addView(Chip(this).apply {
            text = "+ Meslek ekle"; setTextColor(Ui.ANA)
            setOnClickListener { arananSec() }
        })
    }

    private fun arananSec() {
        if (Motor.calisiyor) { uyari("Değiştirmek için önce keşfi durdur."); return }
        val secim = BooleanArray(Profil.MESLEKLER.size) { it in Profil.arananlar(this) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Hangi meslekleri arıyorsun?")
            .setMultiChoiceItems(Profil.MESLEKLER.toTypedArray(), secim) { _, i, v -> secim[i] = v }
            .setPositiveButton("Kaydet") { _, _ ->
                Profil.arananKaydet(this, secim.indices.filter { secim[it] }.toSet()); arananCipleri()
            }
            .setNeutralButton("Herkes") { _, _ -> Profil.arananKaydet(this, emptySet()); arananCipleri() }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun mesafeNotuYaz() {
        mesafeNot.text = if (Profil.mesafe(this) <= 20)
            "Bluetooth ile ölçülür, internet gerekmez. Tanışmak ve yazışmak için internet gerekir."
        else "Konum (GPS) ile ölçülür, internet gerekir. Karşı tarafta da uygulama açık olmalı."
    }

    // ---------- Liste ----------
    private fun listeyiYenile() {
        if (Motor.calisiyor) {
            btnBaslat.text = "Keşfi durdur"
            btnBaslat.setBackgroundColor(Ui.GRI)
        } else {
            btnBaslat.text = "Keşfi başlat"
            btnBaslat.setBackgroundColor(Ui.ANA)
        }
        val gorunen = Motor.kisiler.values.filter { Motor.eslesir(it) }
            .sortedBy { Motor.mesafe(it)?.metre ?: Double.MAX_VALUE }
        val yakin = gorunen.count { (Motor.mesafe(it)?.metre ?: Double.MAX_VALUE) <= Motor.limitMetre }

        durumYazi.text = when {
            !Motor.calisiyor -> "Keşif kapalı"
            gorunen.isEmpty() -> "Etrafındakiler aranıyor…"
            else -> "${Ui.mesafeEtiket(Motor.limitMetre)} içinde $yakin kişi"
        }
        isiklar.text = if (!Motor.calisiyor) "" else
            "İnternet: ${if (Motor.internet) "bağlı" else "yok"}   ·   " +
            "Bluetooth: ${if (Motor.bluetooth) "açık" else "kapalı"}   ·   " +
            "Konum: ${if (Motor.konumVar) "var" else "bekleniyor"}"

        liste.removeAllViews()
        if (gorunen.isEmpty()) {
            liste.addView(TextView(this).apply {
                text = if (Motor.calisiyor) "Henüz kimse yok. Karşı telefonda da Tanış açık olmalı."
                       else "Keşfi başlatınca yakındakiler burada görünür."
                textSize = 14f; setTextColor(Ui.IKINCIL); gravity = Gravity.CENTER
                setPadding(dp(16), dp(28), dp(16), dp(28))
            })
            return
        }
        for (k in gorunen) liste.addView(kisiKarti(k))
    }

    private fun kisiKarti(k: Motor.Kisi): View {
        val (kart, ic) = Ui.kart(this, null)
        ic.setPadding(dp(14), dp(12), dp(12), dp(12))
        val satir = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val meslek = Profil.meslekAdi(k.meslek)
        satir.addView(Ui.avatar(this, meslek))

        val orta = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        orta.addView(TextView(this).apply {
            text = if (k.ad.isNotBlank()) "$meslek · ${k.ad}" else meslek
            textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(Ui.YAZI)
        })
        val m = Motor.mesafe(k)
        val disarida = m == null || m.metre > Motor.limitMetre
        orta.addView(TextView(this).apply {
            text = when {
                m == null -> "Mesafe ölçülüyor…"
                m.bluetooth -> "${Ui.mesafeYazi(m.metre)} · Bluetooth"
                else -> "${Ui.mesafeYazi(m.metre)} · Konum"
            } + if (disarida && m != null) " · sınır dışında" else ""
            textSize = 13f; setTextColor(Ui.IKINCIL)
        })
        if (Motor.beniArar(k)) orta.addView(Ui.rozet(this, "Seni de arıyor", Ui.YESIL_ACIK, Ui.YESIL).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
        })
        satir.addView(orta)

        // Duruma göre düğme
        val j = k.jeton
        val (yazi, renk, etkin) = when (j) {
            in Motor.bagli -> Triple("Sohbet", Ui.YESIL, true)
            in Motor.bekleyen -> Triple("Kabul et", Ui.TURUNCU, true)
            in Motor.onaylanan -> Triple("Bekleniyor", Ui.GRI, false)
            in Motor.reddeden -> Triple("Kabul etmedi", Ui.GRI, false)
            else -> Triple("Tanış", Ui.ANA, true)
        }
        satir.addView(MaterialButton(this).apply {
            text = yazi; isAllCaps = false; isEnabled = etkin; cornerRadius = dp(20)
            setBackgroundColor(renk); setTextColor(Ui.BEYAZ)
            setOnClickListener {
                if (j in Motor.bagli)
                    startActivity(Intent(this@MainActivity, SohbetActivity::class.java).putExtra("j", j))
                else Motor.tanis(j)?.let { uyari(it) }
            }
        })
        ic.addView(satir)
        if (k.not.isNotBlank()) ic.addView(TextView(this).apply {
            text = "“${k.not}”"; textSize = 13f; setTextColor(Ui.IKINCIL); setPadding(dp(56), dp(6), 0, 0)
        })
        if (disarida) kart.alpha = 0.6f
        return kart
    }

    private fun uyari(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // ================= İZİNLER ve BAŞLATMA =================

    private fun gerekenIzinler(): Array<String> {
        val l = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) {
            l += Manifest.permission.BLUETOOTH_SCAN
            l += Manifest.permission.BLUETOOTH_ADVERTISE
        }
        if (Build.VERSION.SDK_INT >= 33) l += Manifest.permission.POST_NOTIFICATIONS
        return l.toTypedArray()
    }

    private fun izinIsteVeBasla() {
        if (Profil.meslek(this) < 0) { uyari("Önce mesleğini seç."); meslekSec(); return }
        Profil.adNotKaydet(this, adKutu.text.toString(), notKutu.text.toString())
        val eksik = gerekenIzinler().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (eksik.isEmpty()) baslat() else requestPermissions(eksik.toTypedArray(), 7)
    }

    override fun onRequestPermissionsResult(kod: Int, izinler: Array<out String>, sonuc: IntArray) {
        super.onRequestPermissionsResult(kod, izinler, sonuc)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) baslat()
        else uyari("Yakındakileri bulmak için konum izni gerekli.")
    }

    private fun baslat() {
        val konum = getSystemService(LocationManager::class.java)
        if (konum != null && !konum.isLocationEnabled) {
            uyari("Konumu açın.")
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return
        }
        val bt = getSystemService(BluetoothManager::class.java)?.adapter
        if (bt == null || !bt.isEnabled)
            uyari("Bluetooth kapalı: yakın mesafe (5-20 m) ölçülemez, konumla devam ediliyor.")
        Motor.limitMetre = Profil.mesafe(this)
        startForegroundService(Intent(this, KesifServisi::class.java))
    }

    private fun durdur() {
        startService(Intent(this, KesifServisi::class.java).setAction(KesifServisi.DUR))
    }
}
