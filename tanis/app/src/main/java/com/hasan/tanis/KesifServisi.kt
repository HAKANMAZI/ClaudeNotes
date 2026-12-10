package com.hasan.tanis

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Telefon cepteyken / ekran kapalıyken de aramaya devam etsin diye ön plan servisi. */
class KesifServisi : Service() {
    companion object { const val DUR = "com.hasan.tanis.DUR" }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, bayrak: Int, no: Int): Int {
        if (i?.action == DUR) {
            Motor.durdur()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        Bildirim.kanallar(this)
        startForeground(Bildirim.SERVIS_ID, Bildirim.servis(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        Motor.limitMetre = Profil.mesafe(this)
        Motor.baslat(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Motor.durdur()
        super.onDestroy()
    }
}
