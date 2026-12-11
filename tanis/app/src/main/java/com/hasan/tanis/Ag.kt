package com.hasan.tanis

import android.os.Handler
import android.os.Looper
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import javax.net.ssl.SSLSocketFactory

/**
 * İNTERNET KANALI (MQTT)
 * Ücretsiz, hesap istemeyen açık bir MQTT sunucusu kullanılıyor.
 * Konular:
 *   tanis/v2/h/<hücre>  → o bölgedeki herkesin "buradayım" yayınları
 *   tanis/v2/u/<jeton>  → bana özel kutu (istek, kabul, mesaj)
 * Hiçbir şey sunucuda saklanmaz (retained yok). Bağlantı koparsa kendisi yeniden bağlanır.
 */
class Ag(
    private val gelince: (konu: String, veri: String) -> Unit,
    private val durumDegisti: (bagli: Boolean) -> Unit
) {
    companion object {
        private const val SUNUCU = "ssl://broker.hivemq.com:8883"
    }

    private val ui = Handler(Looper.getMainLooper())
    private var istemci: MqttAsyncClient? = null
    private val konular = mutableSetOf<String>()   // abone olmamız gerekenler
    private var kapandi = false
    var bagli = false; private set

    fun baslat(kimlik: String, kendiKutum: String) {
        kapandi = false
        konular += kendiKutum
        val c = MqttAsyncClient(SUNUCU, "tanis-$kimlik-${System.nanoTime() % 100000}", MemoryPersistence())
        c.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(yeniden: Boolean, adres: String?) {
                ui.post {
                    bagli = true; durumDegisti(true)
                    konular.forEach { abone(it) }
                }
            }
            override fun connectionLost(e: Throwable?) { ui.post { bagli = false; durumDegisti(false) } }
            override fun messageArrived(konu: String, m: MqttMessage) {
                val s = String(m.payload, Charsets.UTF_8)
                ui.post { gelince(konu, s) }
            }
            override fun deliveryComplete(t: IMqttDeliveryToken?) {}
        })
        istemci = c
        baglan()
    }

    private fun baglan() {
        val c = istemci ?: return
        val ayar = MqttConnectOptions().apply {
            isAutomaticReconnect = true      // koparsa kendisi bağlanır
            isCleanSession = true
            connectionTimeout = 15
            keepAliveInterval = 30
            socketFactory = SSLSocketFactory.getDefault()   // şifreli bağlantı
        }
        try {
            c.connect(ayar, null, object : IMqttActionListener {
                override fun onSuccess(t: IMqttToken?) {}
                override fun onFailure(t: IMqttToken?, e: Throwable?) {
                    // İlk bağlantı olmadıysa 10 sn sonra yeniden dene
                    if (!kapandi) ui.postDelayed({ if (!kapandi && !bagli) baglan() }, 10_000)
                }
            })
        } catch (_: Exception) {
            if (!kapandi) ui.postDelayed({ baglan() }, 10_000)
        }
    }

    private fun abone(konu: String) {
        try { if (istemci?.isConnected == true) istemci?.subscribe(konu, 0) } catch (_: Exception) {}
    }

    /** Bölge (hücre) aboneliklerini yeni listeye göre güncelle. */
    fun hucreler(yeni: Set<String>, kendiKutum: String) {
        val eski = konular - kendiKutum
        for (k in eski - yeni) {
            try { if (istemci?.isConnected == true) istemci?.unsubscribe(k) } catch (_: Exception) {}
        }
        for (k in yeni - eski) abone(k)
        konular.clear(); konular += yeni; konular += kendiKutum
    }

    fun yayinla(konu: String, veri: String, qos: Int = 0) {
        try {
            if (istemci?.isConnected == true)
                istemci?.publish(konu, veri.toByteArray(Charsets.UTF_8), qos, false)
        } catch (_: Exception) {}
    }

    fun kapat() {
        kapandi = true
        bagli = false
        ui.removeCallbacksAndMessages(null)
        try { istemci?.disconnect(1000) } catch (_: Exception) {}
        try { istemci?.close() } catch (_: Exception) {}
        istemci = null
        konular.clear()
    }
}
