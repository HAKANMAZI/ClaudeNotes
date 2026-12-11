package com.hasan.tanis

import android.content.Context

/**
 * Kullanıcının kendi bilgileri ve tercihleri (telefonda saklanır).
 * Meslek serbest yazı değil, listeden seçilir: böylece "meslek → meslek"
 * filtresi kesin çalışır ve Bluetooth yayınına tek bayt olarak sığar.
 */
object Profil {
    // En fazla 40 meslek (filtre 5 baytlık bit maskesiyle yayınlanıyor)
    val MESLEKLER = listOf(
        "Doktor", "Hemşire", "Eczacı", "Diş Hekimi", "Psikolog", "Veteriner",
        "Avukat", "Hakim / Savcı", "Öğretmen", "Akademisyen", "Öğrenci",
        "Yazılımcı", "Veri Tabanı Uzmanı", "Veri Bilimci", "Siber Güvenlik",
        "Mühendis", "Mimar", "Tasarımcı", "Muhasebeci", "Finans / Bankacı",
        "Satış", "Pazarlama", "İnsan Kaynakları", "Yönetici", "Girişimci",
        "Yatırımcı", "Esnaf", "Gazeteci", "Fotoğrafçı", "Sanatçı",
        "Aşçı", "Teknisyen", "Elektrikçi", "Şoför", "Polis", "Asker",
        "Sporcu / Antrenör", "Emlakçı", "Emekli", "Diğer"
    )

    // Bildirim mesafeleri (metre)
    val MESAFELER = listOf(5, 10, 20, 50, 100, 250, 500, 1000)

    private fun p(c: Context) = c.getSharedPreferences("profil", Context.MODE_PRIVATE)

    fun ad(c: Context) = p(c).getString("ad", "") ?: ""
    fun not(c: Context) = p(c).getString("not", "") ?: ""
    fun meslek(c: Context) = p(c).getInt("meslek", -1)          // -1 = seçilmedi
    fun mesafe(c: Context) = p(c).getInt("mesafe", 10)

    /** Aradığım meslekler. Boş küme = herkes. */
    fun arananlar(c: Context): Set<Int> =
        (p(c).getString("aranan", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet()

    fun adNotKaydet(c: Context, ad: String, not: String) = p(c).edit()
        .putString("ad", ad.trim().replace("|", " ").take(40))
        .putString("not", not.trim().replace("|", " ").take(120)).apply()

    fun meslekKaydet(c: Context, i: Int) = p(c).edit().putInt("meslek", i).apply()
    fun mesafeKaydet(c: Context, m: Int) = p(c).edit().putInt("mesafe", m).apply()
    fun arananKaydet(c: Context, s: Set<Int>) =
        p(c).edit().putString("aranan", s.sorted().joinToString(",")).apply()

    fun meslekAdi(i: Int) = MESLEKLER.getOrElse(i) { "Bilinmiyor" }

    // ---- Filtre kümesini 5 bayta çevir (Bluetooth yayını ve internet için) ----
    fun maske(s: Set<Int>): ByteArray {
        val b = ByteArray(5)
        for (i in s) if (i in 0 until 40) b[i / 8] = (b[i / 8].toInt() or (1 shl (i % 8))).toByte()
        return b
    }

    fun maskeCoz(b: ByteArray): Set<Int> {
        val s = mutableSetOf<Int>()
        for (i in 0 until minOf(40, b.size * 8)) if ((b[i / 8].toInt() shr (i % 8)) and 1 == 1) s += i
        return s
    }
}
