package com.hasan.fistara

// Fiş metnini kurallarla (regex) ayrıştırır. Yapay zeka yok.
// İki düzeni de tanır:
//   EKMEK %1            *15,00            (ad ve fiyat aynı satırda)
//   1 8683262445097 BASKENT SUT ...       (ad üstte,
//     1 ADET  ₺449,00  1  ₺0,00  ₺449,00   fiyat alt satırda)
data class Urun(val ad: String, val miktar: String, val fiyat: Double, val para: String,
                val tutarli: Boolean = false)   // fiyat = miktar × birim fiyat mı
data class FisSonuc(
    val urunler: List<Urun>, val toplam: Double?, val kdv: Double?,
    val tarih: String?, val para: String, val metin: String = "",
    val tarihler: List<String> = emptyList()
) {
    val urunToplami get() = urunler.sumOf { it.fiyat }
    val tutuyor get() = toplam != null && kotlin.math.abs(urunToplami - toplam) < 0.05
    // Toplam tutuyorsa en iyi sonuç; değilse fiyatlı ve adı okunan ürünü çok olan
    val puan get() = (if (tutuyor) 1000 else 0) + (urunler.count { it.fiyat > 0 } + urunler.count { it.tutarli }) * 10 +
            urunler.count { it.ad != FisAyristirici.OKUNAMADI }
}

object FisAyristirici {
    const val OKUNAMADI = "(ad okunamadı)"

    // Denemelerden en iyisini seç: toplam tutan; yoksa puanı yüksek ve diğerleriyle en çok uyuşan
    fun sec(sonuclar: List<FisSonuc>): FisSonuc {
        sonuclar.firstOrNull { it.tutuyor }?.let { return tarihOyla(it, sonuclar) }
        fun ortak(r: FisSonuc) = r.urunler.sumOf { u ->
            sonuclar.count { o -> o !== r && o.urunler.any { kotlin.math.abs(it.fiyat - u.fiyat) < 0.005 } }
        }
        val enIyi = sonuclar.maxWith(compareBy<FisSonuc>({ it.puan }, { ortak(it) }))
        return oyla(tarihOyla(enIyi, sonuclar), sonuclar)
    }

    private fun tarihOyla(r: FisSonuc, sonuclar: List<FisSonuc>): FisSonuc {
        val t = sonuclar.flatMap { it.tarihler }
        return if (t.isEmpty()) r else r.copy(tarih = t.groupingBy { it }.eachCount().maxBy { it.value }.key)
    }

    // Toplam okunamadıysa: her ürünün fiyatını denemeler arasında oyla
    fun oyla(enIyi: FisSonuc, sonuclar: List<FisSonuc>): FisSonuc {
        fun kel(ad: String) = ad.split(" ").filter { it.length >= 3 && "okunamad" !in it }.toSet()
        fun ayni(a: String, b: String): Boolean {          // en az 2 ortak kelime (tek kelimeyse 1)
            val k1 = kel(a); val k2 = kel(b)
            val gerek = minOf(2, k1.size, k2.size)
            return gerek > 0 && (k1 intersect k2).size >= gerek
        }
        return enIyi.copy(urunler = enIyi.urunler.map { u ->
            val f = sonuclar.flatMap { it.urunler }.filter { ayni(it.ad, u.ad) && it.fiyat > 0 }.map { it.fiyat }
            if (f.isEmpty()) u
            else u.copy(fiyat = f.toSet().maxWith(compareBy<Double>({ x -> f.count { it == x } }, { it == u.fiyat })))
        })
    }

    private const val BUYUK = "A-ZÇĞİÖŞÜ"
    private val TUTAR = Regex("""(?<![\d,.])(\d{1,3}(?:\.\d{3})+,\d{2}|\d+,\d{2})(?!\d)""")
    private val MIKTAR = Regex("""(\d+(?:[.,]\d+)?)\s*(ADET|AD|KG|GR|LT|PK)\b""", RegexOption.IGNORE_CASE)
    private val TOPLAM = Regex("""GENEL\s*TOPLAM|\bTOPLAM\b|\bTOTAL\b|\bTUTAR|KRED[İI]\s*KART|BR[ÜU]T|NAK[İI]T""", RegexOption.IGNORE_CASE)
    private val KDV = Regex("""KDV\s*TUTAR|TOPKDV|TOP\s*KDV""", RegexOption.IGNORE_CASE)
    private val ATLA = Regex(
        """KDV|K[O0D][VWY]\b|K[O0D][VWY]\s*%|^\W*K[O0D][VWY]|MATRAH|NAK[İI]T|KRED[İI]|KART|PARA\s*[ÜU]ST|ECR|BANK|F[İI]Ş\s*NO|FAT\s*NO|""" +
        """ETTN|VKN|MERS[İI]S|TAR[İI]H|SAAT|Miktar|Fiyat|Yalnız|[İI]ND[İI]R""",
        RegexOption.IGNORE_CASE
    )
    // Sadece geçerli tarih (14-17-2026 gibi yanlış okunanlar atlanır)
    private val TARIH = Regex("""\b(0[1-9]|[12]\d|3[01])[./-](0[1-9]|1[0-2])[./-](20\d{2})\b""")
    // Metro tipi: 2926282017360 0208515 *MUZ ANAMUR ... (barkoddan sonraki ilk büyük harfli kelime)
    private val BARKODLU = Regex("""\d[\d)(]{3,}.*?[*«#»\s]([$BUYUK]{3,}(?:\s.*)?)$""")
    // 1 8683262445097 BASKENT ... (sıra no bazen yanlış okunur)
    private val BASLIK = Regex("""^\W*(?:\S{1,3}\s+){0,2}\d{2,14}\s+(?!ADET|KG|AD\b|GR|LT)([$BUYUK].*)$""")
    private val KELIME = Regex("""[($BUYUK\d][$BUYUK\d.,\-()/%]*""")
    private val PARA_ISARET = listOf(
        "USD|\\$" to "USD", "EUR|€" to "EUR", "GBP|£" to "GBP", "IQD|DİNAR" to "IQD"
    )

    // ₺ işareti çoğu zaman 4/6/8/0 okunur: 4852,35 -> 852,35
    private fun liraHaric(x: Double): Double? {
        val t = String.format(java.util.Locale.US, "%.2f", x)
        return if (t.length >= 6 && t[0] in "4680") t.substring(1).toDoubleOrNull() else null
    }

    // Fiyat kesik okunduysa (566,33 -> 6,33): satırdaki diğer tutar × KDV'nin son haneleri mi?
    private fun kesikOnar(fiyat: Double, tutarlar: List<String>): Double {
        fun yazi(x: Double) = String.format(java.util.Locale.US, "%.2f", x)
        val fs = yazi(fiyat)
        val digerleri = tutarlar.dropLast(1).map { sayiya(it) }
        if (digerleri.isEmpty() || fiyat >= digerleri.max() / 5) return fiyat    // makul, dokunma
        for (d in digerleri) for (k in KDV_ORANLARI) for (e in listOf(-0.01, 0.0, 0.01)) {
            val bs = yazi(Math.round(d * k * 100) / 100.0 + e)
            if (bs.length > fs.length && bs.endsWith(fs)) return bs.toDouble()
        }
        return fiyat
    }

    // Kesik fiyat (6,33): fişte en az 2 kez geçen bir tutarın (566,33) son haneleriyse onu kullan
    private fun genelOnar(urunler: List<Urun>, metin: String): List<Urun> {
        fun yazi(x: Double) = String.format(java.util.Locale.US, "%.2f", x)
        val tum = metin.lines().flatMap { l -> TUTAR.findAll(duzelt(l)).map { sayiya(it.groupValues[1]) }.toList() }
        if (tum.isEmpty()) return urunler
        val tavan = tum.max()
        val sonuc = urunler.toMutableList()
        for (i in sonuc.indices) {
            val fs = yazi(sonuc[i].fiyat)
            if (fs.length > 5) continue                      // sadece kısa fiyatlar
            val aday = tum.toSet().filter { t -> tum.count { it == t } >= 2 && yazi(t).length > fs.length && yazi(t).endsWith(fs) }
            if (aday.isEmpty()) continue
            val yeni = aday.maxBy { t -> tum.count { it == t } }
            if (sonuc.sumOf { it.fiyat } - sonuc[i].fiyat + yeni <= tavan + 0.05) sonuc[i] = sonuc[i].copy(fiyat = yeni)
        }
        return sonuc
    }

    // Metro gibi fişlerde satır tutarı KDV dahil
    private val KDV_ORANLARI = listOf(1.0, 1.01, 1.10, 1.20)

    private fun miktarTutarli(miktar: String, birim: Double, fiyat: Double): Boolean {
        val q = miktar.replace(",", ".").toDoubleOrNull() ?: return false
        return KDV_ORANLARI.any { k -> kotlin.math.abs(fiyat - q * birim * k) <= maxOf(0.05, q * birim * 0.005) }
    }

    // Satır tutarı ≈ miktar × birim fiyat (× KDV) olmalı. Tutmazsa ₺→4 ya da kesik okumayı onar.
    private fun miktarKontrol(miktar: String, birim: Double, fiyat: Double): Double {
        val q = miktar.replace(",", ".").toDoubleOrNull() ?: return fiyat
        fun yazi(x: Double) = String.format(java.util.Locale.US, "%.2f", x)
        for (b in listOfNotNull(birim, liraHaric(birim))) for (k in KDV_ORANLARI) {
            val beklenen = Math.round(q * b * k * 100) / 100.0
            val tol = maxOf(0.05, beklenen * 0.005)
            if (kotlin.math.abs(fiyat - beklenen) <= tol) return fiyat
            val lh = liraHaric(fiyat)
            if (lh != null && kotlin.math.abs(lh - beklenen) <= tol) return lh
            val fs = yazi(fiyat)                       // kesik okuma: 6,33 -> 566,33
            for (d in listOf(-0.01, 0.0, 0.01)) {
                val bs = yazi(beklenen + d)
                if (fs.length >= 4 && bs.length > fs.length && bs.endsWith(fs)) return bs.toDouble()
            }
        }
        return fiyat
    }

    // Uzun fiş parça parça çekilince: yeni parçadaki ürünleri ekle, örtüşenleri atla
    fun birlestir(eski: FisSonuc, yeni: FisSonuc): FisSonuc {
        fun kel(ad: String) = ad.split(" ").filter { it.length >= 3 && "okunamad" !in it }.toSet()
        val eklenecek = yeni.urunler.filter { y ->
            eski.urunler.none { e ->
                kotlin.math.abs(e.fiyat - y.fiyat) < 0.01 &&
                    (e.ad == y.ad || (kel(e.ad) intersect kel(y.ad)).size >= minOf(2, kel(e.ad).size, kel(y.ad).size))
            }
        }
        val birlesik = eski.copy(
            urunler = eski.urunler + eklenecek,
            toplam = yeni.toplam ?: eski.toplam, kdv = yeni.kdv ?: eski.kdv,
            tarih = eski.tarih ?: yeni.tarih, metin = eski.metin + "\n----- devamı -----\n" + yeni.metin
        )
        return birlesik
    }

    private fun yakin(a: Double, b: Double) = kotlin.math.abs(a - b) < 0.05

    // Ürün toplamı fiş toplamını tutmuyorsa: ₺→4 hatasını ya da çöp satırı (KDV tablosu vb.) düzelt
    private fun onar(r: FisSonuc, toplamlar: List<Double>): FisSonuc {
        val us = r.urunler
        val adaylar = toplamlar.flatMap { listOfNotNull(it, liraHaric(it)) }.distinct()
            .sortedByDescending { a -> toplamlar.count { b -> yakin(a, b) || liraHaric(b)?.let { yakin(a, it) } == true } }
        // değişiklik: (satır, yeni fiyat; null = satırı sil)
        val degisik = us.indices.flatMap { i -> listOfNotNull(i to null, liraHaric(us[i].fiyat)?.let { i to it }) }
        fun uygula(d: List<Pair<Int, Double?>>) = us.mapIndexedNotNull { k, u ->
            val c = d.firstOrNull { it.first == k }
            when { c == null -> u; c.second == null -> null; else -> u.copy(fiyat = c.second!!) }
        }
        fun fark(d: Pair<Int, Double?>) = (d.second ?: 0.0) - us[d.first].fiyat
        val S = us.sumOf { it.fiyat }
        for (T in adaylar) {
            if (T <= 0) continue
            val yeni: List<Urun>? = when {
                yakin(S, T) -> us
                else -> degisik.firstOrNull { yakin(S + fark(it), T) }?.let { uygula(listOf(it)) }
                    ?: run {
                        for (a in degisik.indices) for (b in a + 1 until degisik.size) {
                            val x = degisik[a]; val y = degisik[b]
                            if (x.first != y.first && yakin(S + fark(x) + fark(y), T)) return@run uygula(listOf(x, y))
                        }
                        null
                    }
            }
            if (yeni != null) {
                var kdv = r.kdv
                if (kdv != null && kdv > T * 0.17) kdv = liraHaric(kdv) ?: kdv
                return r.copy(urunler = yeni, toplam = T, kdv = kdv)
            }
        }
        return r
    }

    fun sayiya(s: String) = s.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0

    // OCR'ın sık yaptığı hataları düzelt
    private fun duzelt(s: String): String = s
        .replace(Regex("""(?<=\d)[Il|](?=\d)|(?<=[^\w])[Iil](?=\d)"""), "1")
        .replace(Regex("""(?<=[vVuUbLtyY(&£])[iIl](?=\d)"""), "1")   // vi35,00 -> v135,00
        .replace(Regex("""(?<![\w,])[oO],(?=\d{2})"""), "0,")        // vo,00 -> v0,00
        .replace(Regex("""(?<![\d,])[)D\]]\s*[,.](\d{3})\s*K[G6]"""), "0,$1KG")   // ),708KG -> 0,708KG
        .replace(Regex("""(?<=\d),\s(?=\d{2}\b)"""), ",")             // 156, 07 -> 156,07
        .replace(Regex("""(?<=\d)K6\b"""), "KG")

    private fun paraBul(metin: String): String {
        val oy = mutableMapOf("TRY" to Regex("""TL\b|₺|Türk Lira""", RegexOption.IGNORE_CASE).findAll(metin).count())
        for ((ad, kod) in PARA_ISARET)
            oy[kod] = Regex("""(?:$ad)\s*\d+[.,]\d{2}|\d+[.,]\d{2}\s*(?:$ad)""").findAll(metin).count()
        val en = oy.maxBy { it.value }
        return if (en.value >= 2) en.key else "TRY"
    }

    // Sadece büyük harf/rakam kelimeleri al, kenardaki çöpleri at
    private fun kelimeler(t: String): MutableList<String> {
        val kel = MIKTAR.replace(t, " ").split(Regex("\\s+"))
            .map { it.trim('|', '©', '<', '>', '—', '-', '_', '*', ',', '.', ';', ':', '\'', '"', '“', '”') }
            .filter { it.isNotEmpty() && KELIME.matches(it) && !Regex("""\d{6,}""").matches(it) }
            .toMutableList()
        while (kel.isNotEmpty() && (kel.last().all { it.isDigit() } ||
                (kel.last().length <= 2 && !Regex("""\d+[A-Z]+""").matches(kel.last()))))
            kel.removeAt(kel.size - 1)
        while (kel.isNotEmpty() && kel.first().length <= 1) kel.removeAt(0)
        return kel
    }

    fun ayristir(hamMetin: String): FisSonuc {
        val para = paraBul(hamMetin)
        val urunler = mutableListOf<Urun>()
        val toplamlar = mutableListOf<Double>()
        var kdv: Double? = null
        var tarih: String? = null
        val tarihler = mutableListOf<String>()
        var ad = mutableListOf<String>()      // fiyatı alt satırda olan ürün adı

        for (ham in hamMetin.lines()) {
            val satir = duzelt(ham).trim()
            if (satir.isEmpty()) continue
            TARIH.findAll(satir).forEach { tarihler.add(it.groupValues.drop(1).joinToString(".")) }
            if (tarih == null) TARIH.find(satir)?.let { tarih = it.groupValues.drop(1).joinToString(".") }
            val tutarlar = TUTAR.findAll(satir).map { it.groupValues[1] }.toList()
            if (KDV.containsMatchIn(satir) && tutarlar.isNotEmpty()) {
                kdv = sayiya(tutarlar.last()); ad = mutableListOf(); continue
            }
            if (TOPLAM.containsMatchIn(satir) && tutarlar.isNotEmpty()) {
                toplamlar.add(sayiya(tutarlar.last())); ad = mutableListOf(); continue
            }
            if (ATLA.containsMatchIn(satir)) {
                if (tutarlar.isNotEmpty()) ad = mutableListOf()
                continue
            }
            val miktar = MIKTAR.find(satir)
            val baslik = BASLIK.find(satir) ?: if (tutarlar.isEmpty()) BARKODLU.find(satir) else null
            if (baslik != null) {                         // yeni ürün başlığı
                ad = kelimeler(baslik.groupValues[1])
                if (tutarlar.isEmpty()) continue
            } else if (ad.isNotEmpty() && tutarlar.isNotEmpty()) {
                // başlığın altındaki fiyat satırı
            } else if (tutarlar.isEmpty() || (miktar == null && tutarlar.size < 2 &&
                        kelimeler(satir.substring(0, satir.indexOf(tutarlar[0]))).isEmpty())) {
                if (ad.isNotEmpty()) ad.addAll(kelimeler(satir))   // ad devamı (ör. YAGLI)
                continue
            }
            val on = kelimeler(satir.substring(0, satir.indexOf(tutarlar[0])))
            var isim = (if (ad.isNotEmpty()) ad else on).joinToString(" ")
            ad = mutableListOf()
            if (isim.length < 2) continue
            if (!Regex("""[$BUYUK]{3}""").containsMatchIn(isim) ||
                Regex("""(ADET|AD|KG|GR|LT|PK|\W|\s)+""").matches(isim)) isim = OKUNAMADI
            var fiyat = sayiya(tutarlar.last())
            if (fiyat == 0.0 && miktar == null) continue
            if (fiyat == 0.0 && miktar != null) {          // satır tutarı okunamadı: miktar x birim
                fiyat = Math.round(sayiya(miktar.groupValues[1].let { if ("," in it) it else "$it,0" }) *
                        sayiya(tutarlar[0]) * 100) / 100.0
            }
            var tutarli = false
            if (tutarlar.size >= 2) fiyat = kesikOnar(fiyat, tutarlar)
            if (miktar != null && tutarlar.size >= 2) {
                fiyat = miktarKontrol(miktar.groupValues[1], sayiya(tutarlar[0]), fiyat)
                tutarli = miktarTutarli(miktar.groupValues[1], sayiya(tutarlar[0]), fiyat)
            }
            urunler.add(Urun(isim, miktar?.value ?: "", fiyat, para, tutarli))
        }
        // TUTAR, GENEL TOPLAM... birden çok satır: en çok tekrarlananı al
        val toplam = toplamlar.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        return onar(FisSonuc(genelOnar(urunler, hamMetin), toplam, kdv, tarih, para, hamMetin, tarihler), toplamlar)
    }
}
