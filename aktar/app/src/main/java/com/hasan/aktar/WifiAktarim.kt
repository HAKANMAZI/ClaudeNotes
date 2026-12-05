package com.hasan.aktar

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * AYNI Wi-Fi ÜZERİNDEN AKTARIM (Bluetooth gerekmez, konum izni gerekmez).
 *
 * Alan telefon:  bir TCP sunucusu açar ve kendini ağda "_aktar._tcp" adıyla
 *                duyurur (NSD / mDNS — yazıcıların ağda görünmesi gibi).
 * Gönderen:      ağda "_aktar._tcp" arar, bulduğu telefona TCP ile bağlanır,
 *                dosyaları doğrudan modem üzerinden yollar.
 *
 * Küçük protokol:
 *   Gönderen → [kendi adı][dosya sayısı][toplam boyut]
 *   Alan     → [kabul? evet/hayır]
 *   Her dosya için: Gönderen → [ad][boyut][baytlar]
 *   Alan     → [tamam]
 */
class WifiAktarim(private val ctx: Context, private val d: Dinleyici) {

    companion object { private const val TUR = "_aktar._tcp." }

    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val wifi = ctx.applicationContext.getSystemService(WifiManager::class.java)
    private val ui = Handler(Looper.getMainLooper())
    private val isci = Executors.newCachedThreadPool()

    private var kilit: WifiManager.MulticastLock? = null
    private var sunucu: ServerSocket? = null
    private var kayitCb: NsdManager.RegistrationListener? = null
    private var aramaCb: NsdManager.DiscoveryListener? = null

    // Bulunan ve adresi çözülen telefonlar: id -> ağ bilgisi
    private val bulunan = mutableMapOf<String, NsdServiceInfo>()
    // NSD aynı anda tek "adres çözme" yapabiliyor; sıraya koyuyoruz
    private val kuyruk = ArrayDeque<NsdServiceInfo>()
    private var cozuluyor = false

    /** Telefon şu an bir Wi-Fi ağına bağlı mı? */
    fun wifiVarMi(): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val ag = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return ag.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    // Bazı telefonlar ağ duyurularını (multicast) kilit olmadan yutuyor
    private fun kilitAl() {
        if (kilit == null) kilit = wifi.createMulticastLock("aktar").apply {
            setReferenceCounted(false); acquire()
        }
    }

    // ================= ALAN TARAF =================

    fun almayaBasla(kendiAd: String) {
        kilitAl()
        val ss = ServerSocket(0)  // 0 = boş bir port seç
        sunucu = ss
        val bilgi = NsdServiceInfo().apply {
            serviceName = kendiAd
            serviceType = TUR
            port = ss.localPort
        }
        kayitCb = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(s: NsdServiceInfo) {}
            override fun onRegistrationFailed(s: NsdServiceInfo, kod: Int) {
                ui.post { d.kayit("⚠️ Wi-Fi duyurusu başarısız ($kod)") }
            }
            override fun onServiceUnregistered(s: NsdServiceInfo) {}
            override fun onUnregistrationFailed(s: NsdServiceInfo, kod: Int) {}
        }
        nsd.registerService(bilgi, NsdManager.PROTOCOL_DNS_SD, kayitCb)

        // Gelen bağlantıları arka planda bekle
        isci.execute {
            while (!ss.isClosed) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                isci.execute { al(s) }
            }
        }
    }

    private fun al(s: Socket) {
        try {
            s.use {
                val gir = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 16))
                val cik = DataOutputStream(s.getOutputStream())

                val kimden = gir.readUTF()
                val sayi = gir.readInt()
                val toplam = gir.readLong()

                // Kullanıcıya sor, cevabı bekle (en çok 1 dakika)
                val kabul = onayBekle(kimden, "$sayi dosya, ${Akis.boyutYazi(toplam)}")
                cik.writeBoolean(kabul); cik.flush()
                if (!kabul) return

                ui.post { d.durum("Wi-Fi ile alınıyor: $sayi dosya") }
                var gecen = 0L
                var sonBildirim = 0L
                repeat(sayi) {
                    val ad = gir.readUTF()
                    val boyut = gir.readLong()
                    Akis.indirilenlereKaydet(ctx, ad, gir, boyut) { n ->
                        gecen += n
                        val simdi = System.currentTimeMillis()
                        if (simdi - sonBildirim > 150) {  // ekranı boğmamak için seyrek
                            sonBildirim = simdi
                            val g = gecen
                            ui.post { d.ilerleme(g, toplam) }
                        }
                    }
                    ui.post { d.kayit("✅ $ad  →  İndirilenler/Aktar") }
                }
                cik.writeBoolean(true); cik.flush()  // "hepsini aldım"
                ui.post {
                    d.ilerleme(toplam, toplam)
                    d.bitti("Alındı: $sayi dosya ✅\nİndirilenler/Aktar klasöründe.")
                }
            }
        } catch (e: Exception) {
            ui.post { d.hata("Wi-Fi aktarımı kesildi: ${e.message}") }
        }
    }

    private fun onayBekle(kimden: String, aciklama: String): Boolean {
        val kilitSayac = CountDownLatch(1)
        var cevap = false
        ui.post { d.onayIste(kimden, aciklama) { c -> cevap = c; kilitSayac.countDown() } }
        kilitSayac.await(60, TimeUnit.SECONDS)
        return cevap
    }

    // ================= GÖNDEREN TARAF =================

    fun aramayaBasla() {
        kilitAl()
        aramaCb = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(s: NsdServiceInfo) {
                ui.post { kuyruk.addLast(s); sonrakiniCoz() }
            }
            override fun onServiceLost(s: NsdServiceInfo) {
                ui.post {
                    bulunan.remove("wifi:" + s.serviceName)
                    d.cihazKayboldu("wifi:" + s.serviceName)
                }
            }
            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, kod: Int) {
                ui.post { d.kayit("⚠️ Wi-Fi araması başarısız ($kod)") }
            }
            override fun onStopDiscoveryFailed(t: String, kod: Int) {}
        }
        nsd.discoverServices(TUR, NsdManager.PROTOCOL_DNS_SD, aramaCb)
    }

    // Bulunan telefonun IP adresi ve portunu öğren
    @Suppress("DEPRECATION")
    private fun sonrakiniCoz() {
        if (cozuluyor) return
        val s = kuyruk.removeFirstOrNull() ?: return
        cozuluyor = true
        nsd.resolveService(s, object : NsdManager.ResolveListener {
            override fun onServiceResolved(r: NsdServiceInfo) {
                ui.post {
                    val id = "wifi:" + r.serviceName
                    bulunan[id] = r
                    d.cihazBulundu(Cihaz(id, r.serviceName, Yol.WIFI))
                    cozuluyor = false
                    sonrakiniCoz()
                }
            }
            override fun onResolveFailed(r: NsdServiceInfo, kod: Int) {
                ui.post { cozuluyor = false; sonrakiniCoz() }
            }
        })
    }

    @Suppress("DEPRECATION")
    fun gonder(id: String, kendiAd: String, dosyalar: List<Dosya>) {
        val hedef = bulunan[id] ?: return d.hata("Cihaz artık görünmüyor")
        isci.execute {
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(hedef.host, hedef.port), 5000)
                    val cik = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 1 shl 16))
                    val gir = DataInputStream(s.getInputStream())
                    val toplam = dosyalar.sumOf { it.boyut }

                    cik.writeUTF(kendiAd)
                    cik.writeInt(dosyalar.size)
                    cik.writeLong(toplam)
                    cik.flush()
                    ui.post { d.durum("Karşı telefonun onayı bekleniyor…") }
                    if (!gir.readBoolean()) {
                        ui.post { d.hata("Karşı taraf reddetti.") }
                        return@use
                    }

                    ui.post { d.durum("Wi-Fi ile gönderiliyor: ${dosyalar.size} dosya") }
                    var gecen = 0L
                    var sonBildirim = 0L
                    for (f in dosyalar) {
                        cik.writeUTF(f.ad)
                        cik.writeLong(f.boyut)
                        ctx.contentResolver.openInputStream(f.uri)!!.use { giris ->
                            Akis.kopyala(giris, cik, f.boyut) { n ->
                                gecen += n
                                val simdi = System.currentTimeMillis()
                                if (simdi - sonBildirim > 150) {
                                    sonBildirim = simdi
                                    val g = gecen
                                    ui.post { d.ilerleme(g, toplam) }
                                }
                            }
                        }
                    }
                    cik.flush()
                    gir.readBoolean()  // alıcının "hepsini aldım" cevabı
                    ui.post {
                        d.ilerleme(toplam, toplam)
                        d.bitti("Gönderim tamamlandı ✅")
                    }
                }
            } catch (e: Exception) {
                ui.post { d.hata("Wi-Fi aktarımı kesildi: ${e.message}") }
            }
        }
    }

    // ================= KAPATMA =================

    fun durdur() {
        try { kayitCb?.let { nsd.unregisterService(it) } } catch (_: Exception) {}
        try { aramaCb?.let { nsd.stopServiceDiscovery(it) } } catch (_: Exception) {}
        try { sunucu?.close() } catch (_: Exception) {}
        try { kilit?.release() } catch (_: Exception) {}
        kayitCb = null; aramaCb = null; sunucu = null; kilit = null
        bulunan.clear(); kuyruk.clear(); cozuluyor = false
    }
}
