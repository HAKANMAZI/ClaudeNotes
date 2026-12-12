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
        if (ok) fotoUri?.let { isle(it) }
    }
    private val galeri = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { isle(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
            text = "Fişin fotoğrafını çekin. İnternet gerekmez."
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
        for (ad in listOf("tur.traineddata", "eng.traineddata")) {
            val hedef = File(klasor, ad)
            if (!hedef.exists()) assets.open("tessdata/$ad").use { g ->
                hedef.outputStream().use { g.copyTo(it) }
            }
        }
        return filesDir.absolutePath
    }

    private fun isle(uri: Uri) {
        durum.text = "Okunuyor… (birkaç saniye)"
        liste.removeAllViews()
        thread {
            try {
                val bmp = onIsle(yukle(uri))
                val tess = TessBaseAPI()
                tess.init(tessHazirla(), "tur+eng")
                tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
                tess.setImage(bmp)
                val metin = tess.utF8Text ?: ""
                tess.recycle()
                val sonuc = FisAyristirici.ayristir(metin)
                runOnUiThread { goster(bmp, metin, sonuc) }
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

    // Gri ton + kontrast: Tesseract daha iyi okur
    private fun onIsle(kaynak: Bitmap): Bitmap {
        val hedefGen = 1600
        val olcek = hedefGen.toFloat() / kaynak.width
        val b = Bitmap.createScaledBitmap(kaynak, hedefGen, (kaynak.height * olcek).toInt(), true)
        val sonuc = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val k = 1.6f; val t = -0.3f * 255
        val cm = ColorMatrix().apply { setSaturation(0f) }
        cm.postConcat(ColorMatrix(floatArrayOf(
            k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f
        )))
        Canvas(sonuc).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
        return sonuc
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
        resim.setImageBitmap(bmp); resim.visibility = View.VISIBLE
        hamMetin.text = metin
        durum.text = "${s.urunler.size} ürün bulundu" + (s.tarih?.let { " • $it" } ?: "")
        liste.removeAllViews()
        for (u in s.urunler) liste.addView(satir(u.ad, tl(u.fiyat, u.para)))
        val urunToplam = s.urunler.sumOf { it.fiyat }
        liste.addView(View(this).apply { setBackgroundColor(Color.LTGRAY) }, LinearLayout.LayoutParams(-1, 2))
        s.kdv?.let { liste.addView(satir("KDV", tl(it, s.para))) }
        liste.addView(satir("TOPLAM (fişte)", s.toplam?.let { tl(it, s.para) } ?: "—", true))
        liste.addView(satir("Ürünlerin toplamı", tl(urunToplam, s.para)))
        if (s.toplam != null && kotlin.math.abs(s.toplam - urunToplam) > 0.05)
            liste.addView(TextView(this).apply {
                text = "⚠ Toplamlar tutmuyor; bir satır yanlış okunmuş olabilir. Ham metne bakın."
                setTextColor(Color.rgb(200, 90, 0))
            })
    }

    private fun paylas() {
        val s = sonSonuc ?: return Toast.makeText(this, "Önce bir fiş tarayın", Toast.LENGTH_SHORT).show()
        val csv = buildString {
            appendLine("Ürün;Fiyat;Para Birimi")
            s.urunler.forEach { appendLine("${it.ad};${"%.2f".format(it.fiyat)};${it.para}") }
            s.kdv?.let { appendLine("KDV;${"%.2f".format(it)};${s.para}") }
            s.toplam?.let { appendLine("TOPLAM;${"%.2f".format(it)};${s.para}") }
            s.tarih?.let { appendLine("Tarih;$it;") }
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_TEXT, csv)
        }, "Fişi paylaş"))
    }
}
