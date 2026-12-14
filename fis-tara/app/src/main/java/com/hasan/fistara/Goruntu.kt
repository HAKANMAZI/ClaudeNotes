package com.hasan.fistara

import android.graphics.*
import kotlin.math.abs

// Fişi fotoğrafta bulur, kırpar, gri tona çevirip büyütür.
// Fikir: 200 piksele küçültünce arka plan deseni kaybolur, fişteki yazılar kalır.
object Goruntu {
    private const val K = 200

    private fun gri(b: Bitmap): FloatArray {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        return FloatArray(p.size) { val c = p[it]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c) }
    }

    private fun bulanik(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val o = FloatArray(a.size)
        for (y in 0 until h) for (x in 0 until w) {
            var t = 0f; var n = 0
            for (dy in -r..r) for (dx in -r..r) {
                val yy = y + dy; val xx = x + dx
                if (yy in 0 until h && xx in 0 until w) { t += a[yy * w + xx]; n++ }
            }
            o[y * w + x] = t / n
        }
        return o
    }

    private fun bloklar(p: FloatArray, esik: Float): List<IntArray> {
        val l = mutableListOf<IntArray>(); var bas = -1
        for (i in 0..p.size) {
            val v = if (i < p.size) p[i] else 0f
            if (v > esik && bas < 0) bas = i
            if (v <= esik && bas >= 0) { l.add(intArrayOf(bas, i)); bas = -1 }
        }
        return l
    }

    // Yazılı blokları bul; en yoğun bloğa, kâğıt kadar parlak komşuları ekle
    private fun aralik(sapma: FloatArray, parlak: FloatArray, esik: Float): IntArray {
        val parca = bloklar(sapma, esik)
        if (parca.isEmpty()) return intArrayOf(0, sapma.size)
        val en = parca.maxBy { q -> (q[0] until q[1]).sumOf { sapma[it].toDouble() } }
        var x1 = en[0]; var x2 = en[1]
        val kagit = (x1 until x2).map { parlak[it] }.average()
        for (p in parca.sortedBy { abs(it[0] - en[0]) }) {
            val (a, b) = if (p[0] >= x2) x2 to p[0] else p[1] to x1
            val boslukKagit = b <= a || abs((a until b).map { parlak[it] }.average() - kagit) < 20
            val blokKagit = abs((p[0] until p[1]).map { parlak[it] }.average() - kagit) < 25  // tahta/metal değil
            if (boslukKagit && blokKagit) { x1 = minOf(x1, p[0]); x2 = maxOf(x2, p[1]) }
        }
        // Kâğıt gibi parlak kaldıkça kenarlara doğru genişlet (yazısız kâğıt kesilmesin)
        while (x1 > 0 && parlak[x1 - 1] >= kagit - 25) x1--
        while (x2 < parlak.size && parlak[x2] >= kagit - 25) x2++
        return intArrayOf(x1, x2)
    }

    // Alan ortalamasıyla küçült (OpenCV INTER_AREA gibi). Basit küçültme
    // arka plandaki tahta/metal desenini yok etmez ve kırpma yanlış olur.
    private fun alanKucult(b: Bitmap, w: Int, h: Int): FloatArray {
        val W = b.width; val H = b.height
        val top = FloatArray(w * h); val say = IntArray(w * h)
        val satir = IntArray(W)
        val xHedef = IntArray(W) { minOf(w - 1, it * w / W) }
        for (y in 0 until H) {
            b.getPixels(satir, 0, W, 0, y, W, 1)
            val yy = minOf(h - 1, y * h / H) * w
            for (x in 0 until W) {
                val c = satir[x]
                top[yy + xHedef[x]] += 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
                say[yy + xHedef[x]]++
            }
        }
        return FloatArray(w * h) { if (say[it] > 0) top[it] / say[it] else 0f }
    }

    fun fisiBul(b: Bitmap, pay: Int): Rect {
        val h = maxOf(1, b.height * K / b.width)
        val s = alanKucult(b, K, h)
        val parlak = bulanik(s, K, h, 4)
        val b2 = bulanik(s, K, h, 2)
        val sapma = FloatArray(s.size) { abs(s[it] - b2[it]) }
        val sut = FloatArray(K) { x -> (0 until h).sumOf { sapma[it * K + x].toDouble() }.toFloat() / h }
        val sutP = FloatArray(K) { x -> (0 until h).sumOf { parlak[it * K + x].toDouble() }.toFloat() / h }
        val (x1, x2) = aralik(sut, sutP, sut.max() * 0.4f).let { it[0] to it[1] }
        val genis = maxOf(1, x2 - x1)
        val ham = FloatArray(h) { y -> (x1 until x2).sumOf { sapma[y * K + it].toDouble() }.toFloat() / genis }
        val sat = FloatArray(h) { y -> (maxOf(0, y - 4)..minOf(h - 1, y + 4)).map { ham[it] }.average().toFloat() }
        val satP = FloatArray(h) { y -> (x1 until x2).sumOf { parlak[y * K + it].toDouble() }.toFloat() / genis }
        val (y1, y2) = aralik(sat, satP, sat.max() * 0.25f).let { it[0] to it[1] }
        val k = b.width.toFloat() / K
        return Rect(
            (maxOf(0, x1 - pay) * k).toInt(), (maxOf(0, y1 - pay) * k).toInt(),
            (minOf(K, x2 + pay) * k).toInt().coerceAtMost(b.width),
            (minOf(h, y2 + pay) * k).toInt().coerceAtMost(b.height)
        )
    }

    // Kırp, kenar çöpünü azalt, büyüt, gerekirse hafif döndür, gri ton
    fun hazirla(b: Bitmap, pay: Int, gen: Int = 1500, aci: Float = 0f): Bitmap {
        val r = fisiBul(b, pay)
        val ic = r.width() / 40
        val kirp = Bitmap.createBitmap(b, r.left + ic, r.top, maxOf(1, r.width() - 2 * ic), maxOf(1, r.height()))
        val olcek = gen.toFloat() / kirp.width
        val buyuk = Bitmap.createScaledBitmap(kirp, gen, maxOf(1, (kirp.height * olcek).toInt()), true)
        val sonuc = Bitmap.createBitmap(buyuk.width, buyuk.height, Bitmap.Config.ARGB_8888)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val c = Canvas(sonuc)
        c.drawColor(Color.WHITE)
        if (aci != 0f) c.rotate(-aci, buyuk.width / 2f, buyuk.height / 2f)   // OpenCV ile aynı yön
        c.drawBitmap(buyuk, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
        return sonuc
    }
}
