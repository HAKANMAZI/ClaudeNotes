package com.hasan.tanis

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import kotlin.math.roundToInt

/** Ortak renkler ve küçük görünüm yardımcıları. */
object Ui {
    val ANA = 0xFF1565C0.toInt()
    val ANA_ACIK = 0xFFD6E4FF.toInt()
    val ANA_KOYU = 0xFF0A2A5E.toInt()
    val YAZI = 0xFF1B1F24.toInt()
    val IKINCIL = 0xFF5F6B7A.toInt()
    val CIZGI = 0xFFE1E6EE.toInt()
    val BEYAZ = 0xFFFFFFFF.toInt()
    val YESIL = 0xFF1B5E20.toInt()
    val YESIL_ACIK = 0xFFE3F4E5.toInt()
    val TURUNCU = 0xFFEF6C00.toInt()
    val GRI = 0xFF9AA4B2.toInt()

    fun dp(c: Context, x: Int) = (x * c.resources.displayMetrics.density).toInt()

    fun mesafeYazi(m: Double): String =
        if (m < 1000) "≈${m.roundToInt()} m" else "≈${"%.1f".format(m / 1000)} km"

    fun mesafeEtiket(m: Int) = if (m < 1000) "$m m" else "${m / 1000} km"

    fun yuvarlak(renk: Int, yaricap: Float, cizgi: Int? = null, c: Context? = null) =
        GradientDrawable().apply {
            setColor(renk); cornerRadius = yaricap
            if (cizgi != null && c != null) setStroke(dp(c, 1), cizgi)
        }

    /** Beyaz, köşeleri yuvarlak, ince çizgili kart. İçine eklenecek dikey kutuyu döndürür. */
    fun kart(c: Context, baslik: String?, aciklama: String? = null): Pair<MaterialCardView, LinearLayout> {
        val kart = MaterialCardView(c).apply {
            radius = dp(c, 16).toFloat()
            cardElevation = 0f
            strokeWidth = dp(c, 1); strokeColor = CIZGI
            setCardBackgroundColor(BEYAZ)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(c, 12) }
        }
        val ic = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16))
        }
        if (baslik != null) ic.addView(TextView(c).apply {
            text = baslik; textSize = 16f; setTypeface(null, Typeface.BOLD); setTextColor(YAZI)
        })
        if (aciklama != null) ic.addView(TextView(c).apply {
            text = aciklama; textSize = 13f; setTextColor(IKINCIL); setPadding(0, dp(c, 2), 0, dp(c, 8))
        })
        kart.addView(ic)
        return kart to ic
    }

    /** Seçilebilir çip (seçiliyken mavi). */
    fun secimCipi(c: Context, yazi: String): Chip = Chip(c).apply {
        text = yazi
        isCheckable = true
        isCheckedIconVisible = false
        chipStrokeWidth = dp(c, 1).toFloat()
        val durumlar = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        chipBackgroundColor = ColorStateList(durumlar, intArrayOf(ANA, BEYAZ))
        chipStrokeColor = ColorStateList(durumlar, intArrayOf(ANA, CIZGI))
        setTextColor(ColorStateList(durumlar, intArrayOf(BEYAZ, YAZI)))
    }

    /** Meslek baş harfiyle yuvarlak avatar */
    fun avatar(c: Context, meslek: String): TextView = TextView(c).apply {
        text = meslek.take(1).uppercase()
        textSize = 18f; setTypeface(null, Typeface.BOLD)
        setTextColor(ANA_KOYU); gravity = Gravity.CENTER
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ANA_ACIK) }
        layoutParams = LinearLayout.LayoutParams(dp(c, 44), dp(c, 44))
    }

    /** Küçük renkli rozet ("Seni de arıyor" gibi) */
    fun rozet(c: Context, yazi: String, arka: Int, renk: Int): TextView = TextView(c).apply {
        text = yazi; textSize = 11f; setTextColor(renk)
        setPadding(dp(c, 8), dp(c, 2), dp(c, 8), dp(c, 2))
        background = yuvarlak(arka, dp(c, 10).toFloat())
    }
}
