package com.hasan.fistara

// Fiş metnini kurallarla (regex) ayrıştırır. Yapay zeka yok.
data class Urun(val ad: String, val fiyat: Double, val para: String)
data class FisSonuc(
    val urunler: List<Urun>, val toplam: Double?, val kdv: Double?,
    val tarih: String?, val para: String
)

object FisAyristirici {
    private val PARA = mapOf(
        "₺" to "TRY", "TL" to "TRY", "TRY" to "TRY", "$" to "USD", "USD" to "USD",
        "€" to "EUR", "EUR" to "EUR", "£" to "GBP", "GBP" to "GBP", "IQD" to "IQD"
    )
    private const val SEMBOL = """(₺|TL|TRY|\$|USD|€|EUR|£|GBP|IQD)"""
    private const val SAYI = """(\d{1,3}(?:[.\s]\d{3})*,\d{2}|\d+[.,]\d{2})"""
    private val FIYAT = Regex("""(?:$SEMBOL\s*)?[*#xX]?\s*$SAYI\s*$SEMBOL?\s*$""")
    private val ATLA = Regex(
        """TOPKDV|KDV|TOPLAM|TOTAL|ARA\s*TOP|NAK[İI]T|KRED[İI]|KART|PARA\s*ÜST|""" +
        """F[İI]Ş\s*NO|Z\s*NO|EKÜ|VERG[İI]|TAR[İI]H|SAAT|[İI]ND[İI]R""",
        RegexOption.IGNORE_CASE
    )
    private val TOPLAM = Regex("""\b(GENEL\s*)?TOPLAM\b|\bTOTAL\b""", RegexOption.IGNORE_CASE)
    private val KDV = Regex("""TOPKDV|TOP\s*KDV|KDV\s*TOP""", RegexOption.IGNORE_CASE)
    private val TARIH = Regex("""\b(\d{2}[./-]\d{2}[./-]\d{4})\b""")
    private val KDV_ORANI = Regex("""\s[%*#$&]?\s*\d{1,2}$""")
    private val HARF = Regex("""[^A-Za-zÇĞİÖŞÜçğıöşü]""")

    fun sayiya(s: String): Double {
        var t = s.replace(" ", "")
        if (t.contains(",")) t = t.replace(".", "").replace(",", ".")  // 1.234,56
        return t.toDoubleOrNull() ?: 0.0
    }

    fun ayristir(metin: String): FisSonuc {
        val urunler = mutableListOf<Pair<String, Pair<Double, String?>>>()
        var toplam: Double? = null
        var kdv: Double? = null
        var tarih: String? = null
        var para: String? = null

        for (ham in metin.lines()) {
            val satir = ham.trim()
            if (satir.isEmpty()) continue
            if (tarih == null) TARIH.find(satir)?.let { tarih = it.groupValues[1] }
            val m = FIYAT.find(satir) ?: continue
            val sembol = m.groupValues[1].ifEmpty { m.groupValues[3] }.ifEmpty { null }
            val tutar = sayiya(m.groupValues[2])
            if (sembol != null && para == null) para = PARA[sembol]
            when {
                KDV.containsMatchIn(satir) -> kdv = tutar
                TOPLAM.containsMatchIn(satir) -> toplam = tutar
                !ATLA.containsMatchIn(satir) -> {
                    val ad = satir.substring(0, m.range.first).trim()
                        .replace(KDV_ORANI, "").trim(' ', '.', ':', '-', '*')
                    if (ad.replace(HARF, "").length >= 2)
                        urunler.add(ad to (tutar to sembol?.let { PARA[it] }))
                }
            }
        }
        val anaPara = para ?: "TRY"
        return FisSonuc(
            urunler.map { Urun(it.first, it.second.first, it.second.second ?: anaPara) },
            toplam, kdv, tarih, anaPara
        )
    }
}
