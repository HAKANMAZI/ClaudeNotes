package com.hasan.tanis

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sohbet ekranı: mavi başlık (ad · meslek), balon mesajlar, altta yazma kutusu.
 * Benim mesajlarım sağda mavi, karşı tarafınki solda beyaz, sistem notları ortada gri.
 */
class SohbetActivity : AppCompatActivity() {

    private lateinit var j: String
    private lateinit var baslik: TextView
    private lateinit var altBaslik: TextView
    private lateinit var kaydirma: ScrollView
    private lateinit var mesajlar: LinearLayout
    private lateinit var kutu: TextInputEditText
    private lateinit var btnGonder: MaterialButton
    private lateinit var btnBitir: MaterialButton
    private val yenile: () -> Unit = { ekraniYenile() }
    private val saat = SimpleDateFormat("HH:mm", Locale("tr"))

    private fun dp(x: Int) = Ui.dp(this, x)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        j = intent.getStringExtra("j") ?: run { finish(); return }
        arayuzKur()
    }

    override fun onResume() {
        super.onResume()
        Motor.acikSohbet = j
        Motor.dinle(yenile)
        Bildirim.kapat(this, j)
        ekraniYenile()
    }

    override fun onPause() {
        Motor.acikSohbet = null
        Motor.birak(yenile)
        super.onPause()
    }

    private fun arayuzKur() {
        val kok = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ---- Başlık ----
        val ust = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.ANA); setPadding(dp(8), dp(12), dp(12), dp(12))
        }
        ust.addView(TextView(this).apply {
            text = "‹"; textSize = 30f; setTextColor(Ui.BEYAZ); setPadding(dp(8), 0, dp(12), dp(4))
            setOnClickListener { finish() }
        })
        val yazilar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        baslik = TextView(this).apply { textSize = 18f; setTypeface(null, Typeface.BOLD); setTextColor(Ui.BEYAZ) }
        altBaslik = TextView(this).apply { textSize = 13f; setTextColor(0xCCFFFFFF.toInt()) }
        yazilar.addView(baslik); yazilar.addView(altBaslik)
        ust.addView(yazilar)
        btnBitir = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Bitir"; isAllCaps = false; setTextColor(Ui.BEYAZ); strokeColor = android.content.res.ColorStateList.valueOf(Ui.BEYAZ)
            setOnClickListener { Motor.bitir(j) }
        }
        ust.addView(btnBitir)
        kok.addView(ust)

        // ---- Mesajlar ----
        mesajlar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        kaydirma = ScrollView(this).apply {
            addView(mesajlar)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        kok.addView(kaydirma)

        // ---- Yazma alanı ----
        val alt = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.BEYAZ); setPadding(dp(12), dp(8), dp(8), dp(8))
        }
        kutu = TextInputEditText(this).apply {
            hint = "Mesaj yaz"
            background = Ui.yuvarlak(0xFFF1F3F7.toInt(), dp(22).toFloat())
            setPadding(dp(16), dp(10), dp(16), dp(10))
            imeOptions = EditorInfo.IME_ACTION_SEND
            setSingleLine(true)
            setOnEditorActionListener { _, _, _ -> gonder(); true }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnGonder = MaterialButton(this).apply {
            text = "Gönder"; isAllCaps = false; cornerRadius = dp(22)
            setBackgroundColor(Ui.ANA)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48))
                .apply { leftMargin = dp(8) }
            setOnClickListener { gonder() }
        }
        alt.addView(kutu); alt.addView(btnGonder)
        kok.addView(alt)
        setContentView(kok)
    }

    private fun gonder() {
        val y = kutu.text.toString().trim()
        if (y.isNotEmpty()) { Motor.gonder(j, y); kutu.setText("") }
    }

    private fun ekraniYenile() {
        val k = Motor.kisiler[j]
        val meslek = Profil.meslekAdi(k?.meslek ?: -1)
        baslik.text = if (k != null && k.ad.isNotBlank()) k.ad else meslek
        altBaslik.text = when {
            k == null -> ""
            k.ad.isNotBlank() && k.not.isNotBlank() -> "$meslek · ${k.not}"
            else -> meslek
        }
        val acik = j in Motor.bagli
        kutu.isEnabled = acik; btnGonder.isEnabled = acik; btnBitir.isEnabled = acik
        if (!acik) kutu.hint = "Sohbet kapalı"

        mesajlar.removeAllViews()
        for (m in Motor.sohbet(j)) mesajlar.addView(balon(m))
        kaydirma.post { kaydirma.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun balon(m: Motor.Mesaj): TextView = TextView(this).apply {
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        if (m.sistem) {
            text = m.yazi; textSize = 12f; setTextColor(Ui.IKINCIL)
            lp.gravity = Gravity.CENTER_HORIZONTAL
        } else {
            text = "${m.yazi}\n${saat.format(Date(m.zaman))}"
            textSize = 15f
            maxWidth = (resources.displayMetrics.widthPixels * 0.75).toInt()
            setPadding(dp(14), dp(9), dp(14), dp(9))
            if (m.benden) {
                setTextColor(Ui.BEYAZ); background = Ui.yuvarlak(Ui.ANA, dp(18).toFloat())
                lp.gravity = Gravity.END
            } else {
                setTextColor(Ui.YAZI); background = Ui.yuvarlak(Ui.BEYAZ, dp(18).toFloat(), Ui.CIZGI, this@SohbetActivity)
                lp.gravity = Gravity.START
            }
        }
        layoutParams = lp
    }
}
