package com.hasan.tanis

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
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
        // Konum izni varsa servis "konum" türünde de çalışır (uzak mesafe için)
        var tur = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            tur = tur or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        startForeground(Bildirim.SERVIS_ID, Bildirim.servis(this), tur)
        Motor.limitMetre = Profil.mesafe(this)
        Motor.baslat(this)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Motor.durdur()
        super.onDestroy()
    }
}
