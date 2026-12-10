package com.hasan.tanis

import android.content.Context

/** Kullanıcının kendi bilgileri (telefonda saklanır). */
object Profil {
    private fun p(c: Context) = c.getSharedPreferences("profil", Context.MODE_PRIVATE)

    fun ad(c: Context) = p(c).getString("ad", "") ?: ""
    fun meslek(c: Context) = p(c).getString("meslek", "") ?: ""
    fun not(c: Context) = p(c).getString("not", "") ?: ""
    fun mesafe(c: Context) = p(c).getInt("mesafe", 10)

    fun kaydet(c: Context, ad: String, meslek: String, not: String, mesafe: Int) {
        p(c).edit()
            .putString("ad", ad.trim().replace("|", " "))
            .putString("meslek", meslek.trim().replace("|", " ").take(40))
            .putString("not", not.trim().replace("|", " ").take(120))
            .putInt("mesafe", mesafe)
            .apply()
    }

    val MESLEKLER = listOf(
        "Doktor", "Hemşire", "Eczacı", "Diş Hekimi", "Avukat", "Öğretmen",
        "Akademisyen", "Mühendis", "Yazılımcı", "Veri Tabanı Uzmanı", "Mimar",
        "Muhasebeci", "Bankacı", "Satış Uzmanı", "Pazarlamacı", "Tasarımcı",
        "Gazeteci", "Esnaf", "Girişimci", "Polis", "Asker", "Şoför", "Aşçı",
        "Teknisyen", "Elektrikçi", "Psikolog", "Öğrenci", "Emekli"
    )
}
