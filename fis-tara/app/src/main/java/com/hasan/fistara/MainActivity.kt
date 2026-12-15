package com.hasan.fistara

import android.content.Intent
import android.graphics.*
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private lateinit var durum: TextView
    private lateinit var liste: LinearLayout
    private lateinit var hamMetin: TextView
    private lateinit var resim: ImageView
    private var fotoUri: Uri? = null
    private var sonSonuc: FisSonuc? = null

    private val kamera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) fotoUri?.let { isle(it) } else devami = false
    }
    private val galeri = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { isle(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Başlıkta sürüm: hangi sürümün kurulu olduğu görünsün
        runCatching { title = "Fiş Tara " + packageManager.getPackageInfo(packageName, 0).versionName }
        val dp = resources.displayMetrics.density
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt(), (16 * dp).toInt())
        }
        val butonlar = LinearLayout(this)
        butonlar.addView(Button(this).apply {
            text = "📷 Fiş çek"
            setOnClickListener { fotografCek() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        butonlar.addView(Button(this).apply {
            text = "🖼 Galeriden"
            setOnClickListener { galeri.launch("image/*") }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        butonlar.addView(Button(this).apply {
            text = "↗ Paylaş"
            setOnClickListener { paylas() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        kok.addView(butonlar)

        durum = TextView(this).apply {
            text = "Fişin fotoğrafını çekin. Fiş dik ve tamamı görünsün. İnternet gerekmez."
            textSize = 15f
            setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
        }
        kok.addView(durum)
        resim = ImageView(this).apply { adjustViewBounds = true; visibility = View.GONE }
        kok.addView(resim, LinearLayout.LayoutParams(-1, (160 * dp).toInt()))
        liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kok.addView(liste)
        hamMetin = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.GRAY)
            typeface = Typeface.MONOSPACE
            visibility = View.GONE
        }
        kok.addView(Button(this).apply {
            text = "Ham metni göster / gizle"
            setOnClickListener {
                hamMetin.visibility = if (hamMetin.visibility == View.GONE) View.VISIBLE else View.GONE
            }
        })
        kok.addView(hamMetin)
        setContentView(ScrollView(this).apply { addView(kok) })
    }

    private fun fotografCek() {
        val klasor = File(cacheDir, "foto").apply { mkdirs() }
        val dosya = File(klasor, "fis.jpg")
        val uri = FileProvider.getUriForFile(this, "com.hasan.fistara.dosya", dosya)
        fotoUri = uri
        kamera.launch(uri)
    }

    // tessdata'yı assets'ten telefona bir kez kopyala
    private fun tessHazirla(): String {
        val klasor = File(filesDir, "tessdata").apply { mkdirs() }
        for (ad in listOf("tur.traineddata")) {
            val hedef = File(klasor, ad)
            if (!hedef.exists()) assets.open("tessdata/$ad").use { g ->
                hedef.outputStream().use { g.copyTo(it) }
            }
        }
        return filesDir.absolutePath
    }

    // (kırpma payı, sayfa modu, genişlik, açı): toplam tutana kadar sırayla dene
    private data class Deneme(val pay: Int, val psm: Int, val gen: Int, val aci: Float)
    private val KOLON = TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN
    private val BLOK = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
    private val denemeler = listOf(
        Deneme(3, KOLON, 1500, 0f), Deneme(6, KOLON, 1500, 0f), Deneme(3, BLOK, 1500, 0f),
        Deneme(3, KOLON, 2200, 0f), Deneme(3, KOLON, 1500, 2f), Deneme(3, KOLON, 1500, -2f)
    )

    private var devami = false   // true: yeni foto mevcut fişin devamı

    private fun isle(uri: Uri) {
        val ekle = devami; devami = false
        durum.text = "Okunuyor… (birkaç saniye)"
        liste.removeAllViews()
        thread {
            try {
                val foto = yukle(uri)
                val tess = TessBaseAPI()
                tess.init(tessHazirla(), "tur")
                var enIyi: FisSonuc? = null
                var enIyiResim: Bitmap? = null
                val sonuclar = mutableListOf<FisSonuc>()
                for ((i, d) in denemeler.withIndex()) {
                    runOnUiThread { durum.text = "Okunuyor… (deneme ${i + 1}/${denemeler.size})" }
                    val bmp = Goruntu.hazirla(foto, d.pay, d.gen, d.aci)
                    tess.pageSegMode = d.psm
                    tess.setImage(bmp)
                    val sonuc = FisAyristirici.ayristir(tess.utF8Text ?: "")
                    sonuclar.add(sonuc)
                    if (enIyi == null || sonuc.puan > enIyi.puan) { enIyi = sonuc; enIyiResim = bmp }
                    if (sonuc.tutuyor) break
                }
                enIyi = FisAyristirici.sec(sonuclar)
                tess.recycle()
                File(cacheDir, "foto").deleteRecursively()   // çekilen fotoğrafı yer kaplamasın diye sil
                val onceki = sonSonuc
                val s = if (ekle && onceki != null) FisAyristirici.birlestir(onceki, enIyi!!) else enIyi!!
                val r = enIyiResim!!
                runOnUiThread { goster(r, s.metin, s) }
            } catch (e: Exception) {
                runOnUiThread { durum.text = "Hata: ${e.message}" }
            }
        }
    }

    // Fotoğrafı yükle, küçült, EXIF yönünü düzelt
    private fun yukle(uri: Uri): Bitmap {
        val sec = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, sec) }
        var oran = 1
        while (maxOf(sec.outWidth, sec.outHeight) / oran > 3000) oran *= 2
        val bmp = contentResolver.openInputStream(uri).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = oran })
        }!!
        val derece = contentResolver.openInputStream(uri).use {
            when (ExifInterface(it!!).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        if (derece == 0f) return bmp
        val m = Matrix().apply { postRotate(derece) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun satir(sol: String, sag: String, kalin: Boolean = false): View {
        val dp = resources.displayMetrics.density
        return LinearLayout(this).apply {
            setPadding(0, (6 * dp).toInt(), 0, (6 * dp).toInt())
            addView(TextView(context).apply {
                text = sol; textSize = 16f
                if (kalin) setTypeface(null, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(TextView(context).apply {
                text = sag; textSize = 16f; gravity = Gravity.END
                if (kalin) setTypeface(null, Typeface.BOLD)
            })
        }
    }

    private fun tl(x: Double, para: String) = String.format("%,.2f %s", x, para)

    private fun goster(bmp: Bitmap, metin: String, s: FisSonuc) {
        sonSonuc = s
        resim.setImageBitmap(bmp); resim.visibility = View.VISIBLE   // kırpılmış fiş
        hamMetin.text = metin
        listeyiCiz()
    }

    // Sonucu çiz; satıra dokununca düzelt
    private fun listeyiCiz() {
        val s = sonSonuc ?: return
        durum.text = "${s.urunler.size} ürün bulundu" + (s.tarih?.let { " • $it" } ?: "") +
                "\nYanlış satıra dokunup düzeltebilirsiniz. Uzun fişi parça parça çekin: 📷 Devamını çek."
        liste.removeAllViews()
        s.urunler.forEachIndexed { i, u ->
            liste.addView(satir(if (u.miktar.isNotEmpty()) "${u.ad}\n   ${u.miktar}" else u.ad,
                tl(u.fiyat, u.para)).apply { setOnClickListener { urunDuzelt(i) } })
        }
        liste.addView(LinearLayout(this).apply {
            addView(Button(context).apply { text = "+ Ürün ekle"; setOnClickListener { urunDuzelt(-1) } },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(Button(context).apply {
                text = "📷 Devamını çek"
                setOnClickListener { devami = true; fotografCek() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        })
        liste.addView(View(this).apply { setBackgroundColor(Color.LTGRAY) }, LinearLayout.LayoutParams(-1, 2))
        s.kdv?.let { liste.addView(satir("KDV", tl(it, s.para))) }
        liste.addView(satir("TOPLAM (fişte)", s.toplam?.let { tl(it, s.para) } ?: "okunamadı — dokunun", true)
            .apply { setOnClickListener { toplamDuzelt() } })
        liste.addView(satir("Ürünlerin toplamı", tl(s.urunToplami, s.para)))
        if (s.tutuyor) liste.addView(TextView(this).apply {
            text = "✓ Toplam tutuyor"; setTextColor(Color.rgb(0, 140, 60))
        })
        else if (s.toplam != null)
            liste.addView(TextView(this).apply {
                text = "⚠ Toplamlar tutmuyor; yanlış satıra dokunup düzeltin."
                setTextColor(Color.rgb(200, 90, 0))
            })
    }

    private fun sayi(t: String) = t.trim().replace(" ", "").let {
        if (it.contains(",")) FisAyristirici.sayiya(it) else it.toDoubleOrNull()
    }

    // i = -1 ise yeni ürün
    private fun urunDuzelt(i: Int) {
        val s = sonSonuc ?: return
        val u = s.urunler.getOrNull(i)
        val adKutu = EditText(this).apply { hint = "Ürün adı"; setText(u?.ad ?: "") }
        val fiyatKutu = EditText(this).apply {
            hint = "Fiyat (ör. 156,07)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
            setText(u?.let { "%.2f".format(it.fiyat).replace(".", ",") } ?: "")
        }
        val kutu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(48, 16, 48, 0)
            addView(adKutu); addView(fiyatKutu)
        }
        val d = android.app.AlertDialog.Builder(this)
            .setTitle(if (u == null) "Ürün ekle" else "Ürünü düzelt")
            .setView(kutu)
            .setPositiveButton("Kaydet") { _, _ ->
                val f = sayi(fiyatKutu.text.toString()) ?: return@setPositiveButton
                val yeni = Urun(adKutu.text.toString().trim().ifEmpty { "Ürün" }, u?.miktar ?: "", f, s.para)
                val l = s.urunler.toMutableList()
                if (u == null) l.add(yeni) else l[i] = yeni
                sonSonuc = s.copy(urunler = l); listeyiCiz()
            }
            .setNegativeButton("Vazgeç", null)
        if (u != null) d.setNeutralButton("Sil") { _, _ ->
            sonSonuc = s.copy(urunler = s.urunler.filterIndexed { j, _ -> j != i }); listeyiCiz()
        }
        d.show()
    }

    private fun toplamDuzelt() {
        val s = sonSonuc ?: return
        val kutu = EditText(this).apply {
            hint = "Fişteki toplam"
            keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,")
            setText(s.toplam?.let { "%.2f".format(it).replace(".", ",") } ?: "")
        }
        android.app.AlertDialog.Builder(this).setTitle("Fişteki toplam").setView(kutu)
            .setPositiveButton("Kaydet") { _, _ ->
                sonSonuc = s.copy(toplam = sayi(kutu.text.toString())); listeyiCiz()
            }
            .setNegativeButton("Vazgeç", null).show()
    }

    private fun paylas() {
        val s = sonSonuc ?: return Toast.makeText(this, "Önce bir fiş tarayın", Toast.LENGTH_SHORT).show()
        val csv = buildString {
            appendLine("Ürün;Miktar;Fiyat;Para Birimi")
            s.urunler.forEach { appendLine("${it.ad};${it.miktar};${"%.2f".format(it.fiyat)};${it.para}") }
            s.kdv?.let { appendLine("KDV;;${"%.2f".format(it)};${s.para}") }
            s.toplam?.let { appendLine("TOPLAM;;${"%.2f".format(it)};${s.para}") }
            s.tarih?.let { appendLine("Tarih;$it;") }
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, csv)
        }, "Fişi paylaş"))
    }
}
