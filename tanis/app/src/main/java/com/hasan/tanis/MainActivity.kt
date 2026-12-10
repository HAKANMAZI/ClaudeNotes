package com.hasan.tanis

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

/** Ana ekran: profil, keşfi aç/kapat, yakındakiler listesi. */
class MainActivity : Activity() {

    private lateinit var adKutu: EditText
    private lateinit var meslekKutu: AutoCompleteTextView
    private lateinit var notKutu: EditText
    private lateinit var mesafeGrup: RadioGroup
    private lateinit var btnBaslat: Button
    private lateinit var durumYazi: TextView
    private lateinit var liste: LinearLayout

    private val ui = Handler(Looper.getMainLooper())
    private val yenile: () -> Unit = { ekraniYenile() }
    private val periyodik = object : Runnable {
        override fun run() { ekraniYenile(); ui.postDelayed(this, 2000) }
    }

    private val MESAFELER = listOf(5, 10, 20)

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
        super.onPause()
    }

    // ================= ARAYÜZ =================

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun etiket(y: String) = TextView(this).apply {
        text = y; textSize = 13f; setTextColor(Color.DKGRAY); setPadding(0, dp(10), 0, 0)
    }

    private fun arayuzKur() {
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(20))
        }
        kok.addView(TextView(this).apply {
            text = "🤝 Tanış"; textSize = 30f; setTypeface(null, Typeface.BOLD)
        })
        kok.addView(TextView(this).apply {
            text = "Yakınından geçen biriyle mesleğiniz üzerinden tanışın.\n" +
                "Önce sadece meslek görünür. İkiniz de onaylarsanız sohbet açılır."
            textSize = 14f
        })

        kok.addView(etiket("Mesleğin (zorunlu)"))
        meslekKutu = AutoCompleteTextView(this).apply {
            setAdapter(ArrayAdapter(this@MainActivity,
                android.R.layout.simple_dropdown_item_1line, Profil.MESLEKLER))
            threshold = 1
            hint = "ör. Yazılımcı"
            setText(Profil.meslek(this@MainActivity))
        }
        kok.addView(meslekKutu)

        kok.addView(etiket("Adın (sadece sohbet açılınca görünür)"))
        adKutu = EditText(this).apply {
            setText(Profil.ad(this@MainActivity)); inputType = InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        }
        kok.addView(adKutu)

        kok.addView(etiket("Kısa not (ör. \"İş birliğine açığım\")"))
        notKutu = EditText(this).apply { setText(Profil.not(this@MainActivity)) }
        kok.addView(notKutu)

        kok.addView(etiket("Bildirim mesafesi"))
        mesafeGrup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val kayitli = Profil.mesafe(this)
        MESAFELER.forEachIndexed { i, m ->
            mesafeGrup.addView(RadioButton(this).apply {
                id = 1000 + i; text = "$m m"; textSize = 16f; isChecked = m == kayitli
            })
        }
        mesafeGrup.setOnCheckedChangeListener { _, _ -> Motor.limitMetre = seciliMesafe() }
        kok.addView(mesafeGrup)

        btnBaslat = Button(this).apply {
            textSize = 20f; isAllCaps = false; setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(14) }
            setOnClickListener { if (Motor.calisiyor) durdur() else izinIsteVeBasla() }
        }
        kok.addView(btnBaslat)

        durumYazi = TextView(this).apply { textSize = 14f; setPadding(0, dp(10), 0, dp(6)) }
        kok.addView(durumYazi)

        kok.addView(TextView(this).apply {
            text = "Yakındakiler"; textSize = 20f; setTypeface(null, Typeface.BOLD)
        })
        liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kok.addView(liste)

        setContentView(ScrollView(this).apply { addView(kok) })
        ekraniYenile()
    }

    private fun seciliMesafe(): Int {
        val i = mesafeGrup.checkedRadioButtonId - 1000
        return MESAFELER.getOrElse(i) { 10 }
    }

    private fun ekraniYenile() {
        if (Motor.calisiyor) {
            btnBaslat.text = "⏹  Keşfi Durdur"; btnBaslat.setBackgroundColor(Color.parseColor("#9E9E9E"))
        } else {
            btnBaslat.text = "📡  Keşfi Başlat"; btnBaslat.setBackgroundColor(Color.parseColor("#1E88E5"))
        }
        durumYazi.text = Motor.durum.ifBlank { "Keşif kapalı." }

        liste.removeAllViews()
        val kisiler = Motor.kisiler.values.sortedBy { Motor.mesafe(it) ?: 999.0 }
        if (kisiler.isEmpty()) {
            liste.addView(TextView(this).apply {
                text = if (Motor.calisiyor) "Henüz kimse yok. Uygulama karşı telefonda da açık olmalı."
                       else "Keşfi başlatınca yakındakiler burada görünür."
                setTextColor(Color.GRAY); setPadding(0, dp(8), 0, 0)
            })
        }
        for (k in kisiler) liste.addView(satir(k))
    }

    private fun satir(k: Motor.Kisi): LinearLayout {
        val m = Motor.mesafe(k)
        val icerde = m != null && m <= Motor.limitMetre
        val satir = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.parseColor(if (icerde) "#E3F2FD" else "#F5F5F5"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        val baslik = buildString {
            append("👤 ").append(k.meslek)
            if (k.ad.isNotBlank()) append(" · ").append(k.ad)
            append("\n")
            append(if (m == null) "mesafe ölçülüyor…" else "≈ ${m.roundToInt()} m")
        }
        satir.addView(TextView(this).apply {
            text = baslik; textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })

        val (yazi, renk, etkin) = when (k.uc) {
            in Motor.bagli -> Triple("💬 Sohbet", "#43A047", true)
            in Motor.bekleyen -> Triple("✅ Kabul et", "#FB8C00", true)
            in Motor.onaylanan -> Triple("⏳ Bekleniyor", "#BDBDBD", false)
            in Motor.reddeden -> Triple("Kabul etmedi", "#BDBDBD", false)
            else -> Triple("🤝 Tanış", "#1E88E5", true)
        }
        satir.addView(Button(this).apply {
            text = yazi; isAllCaps = false; isEnabled = etkin
            setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor(renk))
            setOnClickListener {
                if (k.uc in Motor.bagli) {
                    startActivity(Intent(this@MainActivity, SohbetActivity::class.java).putExtra("uc", k.uc))
                } else Motor.tanis(k.uc)
            }
        })
        return satir
    }

    // ================= İZİNLER ve BAŞLATMA =================

    private fun gerekenIzinler(): Array<String> {
        val l = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 31) {
            l += Manifest.permission.BLUETOOTH_SCAN
            l += Manifest.permission.BLUETOOTH_ADVERTISE
            l += Manifest.permission.BLUETOOTH_CONNECT
        }
        if (Build.VERSION.SDK_INT >= 33) {
            l += Manifest.permission.NEARBY_WIFI_DEVICES
            l += Manifest.permission.POST_NOTIFICATIONS
        }
        return l.toTypedArray()
    }

    private fun izinIsteVeBasla() {
        if (meslekKutu.text.isBlank()) {
            Toast.makeText(this, "Önce mesleğini yaz.", Toast.LENGTH_SHORT).show(); return
        }
        Profil.kaydet(this, adKutu.text.toString(), meslekKutu.text.toString(),
            notKutu.text.toString(), seciliMesafe())
        val eksik = gerekenIzinler().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (eksik.isEmpty()) baslat() else requestPermissions(eksik.toTypedArray(), 7)
    }

    override fun onRequestPermissionsResult(kod: Int, izinler: Array<out String>, sonuc: IntArray) {
        super.onRequestPermissionsResult(kod, izinler, sonuc)
        val zorunlu = gerekenIzinler().filter { it != Manifest.permission.POST_NOTIFICATIONS }
        if (zorunlu.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) baslat()
        else Toast.makeText(this, "Yakındakileri bulmak için izinler gerekli.", Toast.LENGTH_LONG).show()
    }

    private fun baslat() {
        val bt = getSystemService(BluetoothManager::class.java)?.adapter
        if (bt == null || !bt.isEnabled) {
            Toast.makeText(this, "Bluetooth'u açın.", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); return
        }
        val konum = getSystemService(LocationManager::class.java)
        if (konum != null && !konum.isLocationEnabled) {
            Toast.makeText(this, "Konumu açın (Bluetooth taraması için gerekli).", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); return
        }
        Motor.limitMetre = seciliMesafe()
        startForegroundService(Intent(this, KesifServisi::class.java))
    }

    private fun durdur() {
        startService(Intent(this, KesifServisi::class.java).setAction(KesifServisi.DUR))
    }
}
