package com.hasan.tanis

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** İki taraf da onayladıktan sonra açılan sohbet ekranı. */
class SohbetActivity : Activity() {

    private lateinit var uc: String
    private lateinit var baslik: TextView
    private lateinit var kaydirma: ScrollView
    private lateinit var mesajlar: LinearLayout
    private lateinit var kutu: EditText
    private lateinit var btnGonder: Button
    private lateinit var btnBitir: Button
    private val yenile: () -> Unit = { ekraniYenile() }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        uc = intent.getStringExtra("uc") ?: run { finish(); return }
        arayuzKur()
    }

    override fun onResume() {
        super.onResume()
        Motor.acikSohbet = uc
        Motor.dinle(yenile)
        Bildirim.kapat(this, uc)
        ekraniYenile()
    }

    override fun onPause() {
        Motor.acikSohbet = null
        Motor.birak(yenile)
        super.onPause()
    }

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    private fun arayuzKur() {
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val ust = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        baslik = TextView(this).apply {
            textSize = 18f; setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnBitir = Button(this).apply {
            text = "Bitir"; isAllCaps = false
            setOnClickListener { Motor.bitir(uc) }
        }
        ust.addView(baslik); ust.addView(btnBitir)
        kok.addView(ust)

        mesajlar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kaydirma = ScrollView(this).apply {
            addView(mesajlar)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        kok.addView(kaydirma)

        val alt = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        kutu = EditText(this).apply {
            hint = "Mesaj yaz…"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnGonder = Button(this).apply {
            text = "Gönder"; isAllCaps = false
            setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#1E88E5"))
            setOnClickListener {
                val y = kutu.text.toString().trim()
                if (y.isNotEmpty()) { Motor.gonder(uc, y); kutu.setText("") }
            }
        }
        alt.addView(kutu); alt.addView(btnGonder)
        kok.addView(alt)
        setContentView(kok)
    }

    private fun ekraniYenile() {
        val k = Motor.kisiler[uc]
        baslik.text = when {
            k == null -> "Sohbet"
            k.ad.isNotBlank() -> "${k.ad} · ${k.meslek}" + if (k.not.isNotBlank()) "\n${k.not}" else ""
            else -> k.meslek
        }
        val acik = uc in Motor.bagli
        kutu.isEnabled = acik; btnGonder.isEnabled = acik; btnBitir.isEnabled = acik

        mesajlar.removeAllViews()
        for (m in Motor.sohbet(uc)) {
            mesajlar.addView(TextView(this).apply {
                text = m.yazi; textSize = if (m.sistem) 13f else 16f
                setPadding(dp(12), dp(8), dp(12), dp(8))
                when {
                    m.sistem -> setTextColor(Color.GRAY)
                    m.benden -> { setBackgroundColor(Color.parseColor("#BBDEFB")) }
                    else -> { setBackgroundColor(Color.parseColor("#EEEEEE")) }
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(6)
                    gravity = when {
                        m.sistem -> Gravity.CENTER_HORIZONTAL
                        m.benden -> Gravity.END
                        else -> Gravity.START
                    }
                }
            })
        }
        kaydirma.post { kaydirma.fullScroll(ScrollView.FOCUS_DOWN) }
    }
}
