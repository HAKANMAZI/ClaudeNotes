package com.hasan.aktar

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Cihazın hangi yoldan bulunduğu. */
enum class Yol { WIFI, BLUETOOTH }

/** Listede gösterilen yakındaki telefon. */
data class Cihaz(val id: String, val ad: String, val yol: Yol)

/** Gönderilecek dosya: adresi, adı, boyutu (bayt). */
data class Dosya(val uri: Uri, val ad: String, val boyut: Long)

/**
 * Aktarım sınıflarının ekrana haber verdiği olaylar.
 * Hepsi ana (arayüz) iş parçacığında çağrılır.
 */
interface Dinleyici {
    fun durum(mesaj: String)
    fun cihazBulundu(c: Cihaz)
    fun cihazKayboldu(id: String)
    fun onayIste(kimden: String, aciklama: String, cevap: (Boolean) -> Unit)
    fun ilerleme(gecen: Long, toplam: Long)
    fun kayit(satir: String)
    fun bitti(mesaj: String)
    fun hata(mesaj: String)
}

object Akis {
    private const val TAMPON = 1 shl 16  // 64 KB'lık parçalarla kopyala

    /**
     * Girişten çıkışa tam "boyut" kadar bayt kopyalar.
     * boyut < 0 ise dosya sonuna kadar kopyalar.
     * Her parçada ilerle() ile kaç bayt geçtiğini bildirir.
     */
    fun kopyala(giris: InputStream, cikis: OutputStream, boyut: Long, ilerle: (Long) -> Unit) {
        val t = ByteArray(TAMPON)
        var kalan = if (boyut >= 0) boyut else Long.MAX_VALUE
        while (kalan > 0) {
            val n = giris.read(t, 0, minOf(t.size.toLong(), kalan).toInt())
            if (n < 0) {
                if (boyut >= 0) throw EOFException("Dosya yarım geldi")
                break
            }
            cikis.write(t, 0, n)
            kalan -= n
            ilerle(n.toLong())
        }
    }

    /**
     * Gelen dosyayı telefonda İndirilenler/Aktar klasörüne yazar.
     * MediaStore kullanıldığı için depolama izni gerekmez.
     */
    fun indirilenlereKaydet(
        ctx: Context, ad: String, giris: InputStream, boyut: Long, ilerle: (Long) -> Unit
    ) {
        val r = ctx.contentResolver
        val uzanti = ad.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(uzanti)
            ?: "application/octet-stream"
        val bilgi = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, ad)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Aktar")
            put(MediaStore.Downloads.IS_PENDING, 1)  // yazılırken gizli kalsın
        }
        val hedef = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, bilgi)
            ?: throw IOException("Kayıt yeri açılamadı")
        try {
            r.openOutputStream(hedef)!!.use { kopyala(giris, it, boyut, ilerle) }
            bilgi.clear()
            bilgi.put(MediaStore.Downloads.IS_PENDING, 0)  // bitti, görünür yap
            r.update(hedef, bilgi, null, null)
        } catch (e: Exception) {
            r.delete(hedef, null, null)  // yarım dosya kalmasın
            throw e
        }
    }

    fun boyutYazi(b: Long): String = when {
        b >= 1L shl 30 -> String.format("%.2f GB", b / 1073741824.0)
        b >= 1L shl 20 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1L shl 10 -> String.format("%.0f KB", b / 1024.0)
        else -> "$b B"
    }
}
