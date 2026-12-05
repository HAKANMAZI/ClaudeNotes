package com.hasan.aktar

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.concurrent.Executors

/**
 * BLUETOOTH İLE AKTARIM (Wi-Fi ağı yoksa; örn. dışarıda, iki telefon yan yana).
 *
 * Google Nearby Connections kullanır: telefonu Bluetooth ile bulur,
 * sonra mümkünse Wi-Fi Direct'e geçip hızlı aktarır. İnternet gerekmez.
 * Sadece Bluetooth açıksa ve izinler verildiyse çalıştırılır.
 */
class YakinAktarim(private val ctx: Context, private val d: Dinleyici) {

    companion object {
        private const val SERVIS = "com.hasan.aktar.SERVIS"
        // En hızlı mod: bire bir bağlantı
        private val STRATEJI = Strategy.P2P_POINT_TO_POINT
    }

    private val istemci = Nearby.getConnectionsClient(ctx)
    private val ui = Handler(Looper.getMainLooper())
    private val isci = Executors.newSingleThreadExecutor()
    private var gonderenMi = false
    private var gonderilecek: List<Dosya> = emptyList()

    // Gönderen: dosya kimliği -> boyut / geçen bayt
    private val giden = mutableMapOf<Long, Long>()
    private val gidenGecen = mutableMapOf<Long, Long>()
    private val gidenBitti = mutableSetOf<Long>()

    // Alan: önce dosya adı (küçük mesaj), sonra dosyanın kendisi gelir
    private val gelenAd = mutableMapOf<Long, String>()
    private val gelenBoyut = mutableMapOf<Long, Long>()
    private val gelenYuk = mutableMapOf<Long, Payload>()
    private val gelenGecen = mutableMapOf<Long, Long>()
    private val adiBekleyen = mutableMapOf<Long, Uri>()
    private var kaydedilen = 0

    // ================= BAŞLATMA =================

    fun almayaBasla(kendiAd: String, sonuc: (Boolean) -> Unit) {
        gonderenMi = false
        gelenAd.clear(); gelenBoyut.clear(); gelenYuk.clear()
        gelenGecen.clear(); adiBekleyen.clear(); kaydedilen = 0
        val ayar = AdvertisingOptions.Builder().setStrategy(STRATEJI).build()
        istemci.startAdvertising(kendiAd, SERVIS, baglantiCb, ayar)
            .addOnSuccessListener { sonuc(true) }
            .addOnFailureListener { sonuc(false) }
    }

    fun aramayaBasla(sonuc: (Boolean) -> Unit) {
        gonderenMi = true
        giden.clear(); gidenGecen.clear(); gidenBitti.clear()
        val ayar = DiscoveryOptions.Builder().setStrategy(STRATEJI).build()
        istemci.startDiscovery(SERVIS, bulmaCb, ayar)
            .addOnSuccessListener { sonuc(true) }
            .addOnFailureListener { sonuc(false) }
    }

    fun baglan(id: String, kendiAd: String, dosyalar: List<Dosya>) {
        gonderilecek = dosyalar
        d.durum("Bluetooth ile bağlanılıyor…")
        istemci.requestConnection(kendiAd, id.removePrefix("bt:"), baglantiCb)
            .addOnFailureListener { d.hata("Bağlanamadı: ${it.message}") }
    }

    fun durdur() {
        try {
            istemci.stopAdvertising()
            istemci.stopDiscovery()
            istemci.stopAllEndpoints()
        } catch (_: Exception) {}
    }

    // ================= BULMA ve BAĞLANTI =================

    private val bulmaCb = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(uc: String, bilgi: DiscoveredEndpointInfo) {
            d.cihazBulundu(Cihaz("bt:$uc", bilgi.endpointName, Yol.BLUETOOTH))
        }
        override fun onEndpointLost(uc: String) = d.cihazKayboldu("bt:$uc")
    }

    private val baglantiCb = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(uc: String, bilgi: ConnectionInfo) {
            if (gonderenMi) {
                istemci.acceptConnection(uc, yukCb)  // isteği biz attık, kabul
            } else {
                d.onayIste(bilgi.endpointName, "Bluetooth ile dosya göndermek istiyor") { evet ->
                    if (evet) istemci.acceptConnection(uc, yukCb) else istemci.rejectConnection(uc)
                }
            }
        }

        override fun onConnectionResult(uc: String, sonuc: ConnectionResolution) {
            if (sonuc.status.statusCode != ConnectionsStatusCodes.STATUS_OK) {
                d.hata("Bağlantı kurulamadı.")
                return
            }
            if (gonderenMi) {
                istemci.stopDiscovery()
                gonder(uc)
            } else {
                istemci.stopAdvertising()
                d.durum("Bluetooth ile alınıyor…")
            }
        }

        override fun onDisconnected(uc: String) {}
    }

    // ================= GÖNDERME =================

    private fun gonder(uc: String) {
        val dosyaYukleri = mutableListOf<Payload>()
        for (f in gonderilecek) {
            val pfd = try { ctx.contentResolver.openFileDescriptor(f.uri, "r") } catch (_: Exception) { null }
                ?: continue
            val yuk = Payload.fromFile(pfd)
            giden[yuk.id] = f.boyut
            // Önce "kimlik|boyut|ad" bilgisini küçük mesajla yolla
            istemci.sendPayload(uc, Payload.fromBytes("${yuk.id}|${f.boyut}|${f.ad}".toByteArray()))
            dosyaYukleri += yuk
        }
        for (y in dosyaYukleri) istemci.sendPayload(uc, y)
        d.durum("Bluetooth ile gönderiliyor: ${dosyaYukleri.size} dosya")
    }

    // ================= GELEN / GİDEN VERİ =================

    private val yukCb = object : PayloadCallback() {
        override fun onPayloadReceived(uc: String, yuk: Payload) {
            if (yuk.type == Payload.Type.BYTES) {
                // Dosya bilgisi mesajı
                val p = String(yuk.asBytes() ?: return).split("|", limit = 3)
                val id = p.getOrNull(0)?.toLongOrNull() ?: return
                gelenAd[id] = p.getOrElse(2) { "dosya_$id" }
                gelenBoyut[id] = p.getOrNull(1)?.toLongOrNull() ?: 0L
                adiBekleyen.remove(id)?.let { kaydet(id, it) }
            } else if (yuk.type == Payload.Type.FILE) {
                gelenYuk[yuk.id] = yuk
            }
        }

        override fun onPayloadTransferUpdate(uc: String, g: PayloadTransferUpdate) {
            val id = g.payloadId
            val basarili = g.status == PayloadTransferUpdate.Status.SUCCESS
            val hatali = g.status == PayloadTransferUpdate.Status.FAILURE ||
                g.status == PayloadTransferUpdate.Status.CANCELED

            if (gonderenMi) {
                if (id !in giden) return
                gidenGecen[id] = g.bytesTransferred
                d.ilerleme(gidenGecen.values.sum(), giden.values.sum())
                if (basarili) {
                    gidenBitti += id
                    if (gidenBitti.size == giden.size) {
                        d.bitti("Gönderim tamamlandı ✅")
                        ui.postDelayed({ durdur() }, 1500)
                    }
                }
                if (hatali) d.kayit("❌ Bir dosya gönderilemedi")
            } else {
                if (id !in gelenYuk) return
                gelenGecen[id] = g.bytesTransferred
                d.ilerleme(gelenGecen.values.sum(), gelenBoyut.values.sum())
                if (basarili) {
                    val uri = gelenYuk[id]?.asFile()?.asUri() ?: return
                    if (id in gelenAd) kaydet(id, uri) else adiBekleyen[id] = uri
                }
                if (hatali) d.kayit("❌ ${gelenAd[id] ?: "Dosya"} alınamadı")
            }
        }
    }

    // Nearby dosyayı geçici yere indirir; biz İndirilenler/Aktar'a taşırız
    private fun kaydet(id: Long, kaynak: Uri) {
        val ad = gelenAd[id] ?: "dosya_$id"
        isci.execute {
            try {
                ctx.contentResolver.openInputStream(kaynak)!!.use {
                    Akis.indirilenlereKaydet(ctx, ad, it, -1) {}
                }
                try { ctx.contentResolver.delete(kaynak, null, null) } catch (_: Exception) {}
                ui.post {
                    kaydedilen++
                    d.kayit("✅ $ad  →  İndirilenler/Aktar")
                    if (kaydedilen >= gelenAd.size) {
                        d.bitti("Alındı: $kaydedilen dosya ✅\nİndirilenler/Aktar klasöründe.")
                    }
                }
            } catch (e: Exception) {
                ui.post { d.kayit("❌ $ad kaydedilemedi: ${e.message}") }
            }
        }
    }
}
