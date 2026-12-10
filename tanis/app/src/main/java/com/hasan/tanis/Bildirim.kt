package com.hasan.tanis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import kotlin.math.roundToInt

/** Tüm bildirimler burada. */
object Bildirim {
    private const val KANAL_SERVIS = "kesif"
    private const val KANAL_YAKIN = "yakin"
    const val SERVIS_ID = 1

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun id(uc: String) = uc.hashCode() and 0x7fffffff or 0x100

    fun kanallar(c: Context) {
        nm(c).createNotificationChannel(
            NotificationChannel(KANAL_SERVIS, "Keşif açık", NotificationManager.IMPORTANCE_LOW))
        nm(c).createNotificationChannel(
            NotificationChannel(KANAL_YAKIN, "Yakındaki kişiler ve mesajlar",
                NotificationManager.IMPORTANCE_HIGH))
    }

    private fun anaEkran(c: Context) = PendingIntent.getActivity(c, 0,
        Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun sohbetEkrani(c: Context, uc: String) = PendingIntent.getActivity(c, id(uc),
        Intent(c, SohbetActivity::class.java).putExtra("uc", uc),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun eylem(c: Context, ikon: Int, yazi: String, ne: String, uc: String): Notification.Action {
        val i = Intent(c, BildirimAlici::class.java).setAction(ne).putExtra("uc", uc)
        val pi = PendingIntent.getBroadcast(c, (ne + uc).hashCode(), i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(Icon.createWithResource(c, ikon), yazi, pi).build()
    }

    fun servis(c: Context): Notification {
        val dur = PendingIntent.getService(c, 1,
            Intent(c, KesifServisi::class.java).setAction(KesifServisi.DUR), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, KANAL_SERVIS)
            .setSmallIcon(android.R.drawable.ic_menu_myplaces)
            .setContentTitle("Tanış açık")
            .setContentText("Yakınındaki meslek sahipleri aranıyor…")
            .setContentIntent(anaEkran(c))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(
                Icon.createWithResource(c, android.R.drawable.ic_menu_close_clear_cancel),
                "Kapat", dur).build())
            .build()
    }

    private fun yaz(c: Context, uc: String, baslik: String, metin: String,
                    tik: PendingIntent, vararg eylemler: Notification.Action) {
        val b = Notification.Builder(c, KANAL_YAKIN)
            .setSmallIcon(android.R.drawable.ic_menu_myplaces)
            .setContentTitle(baslik)
            .setContentText(metin)
            .setStyle(Notification.BigTextStyle().bigText(metin))
            .setContentIntent(tik)
            .setAutoCancel(true)
        eylemler.forEach { b.addAction(it) }
        nm(c).notify(id(uc), b.build())
    }

    fun yakinda(c: Context, k: Motor.Kisi, metre: Double) = yaz(c, k.uc,
        "Yakınında bir ${k.meslek} var (≈${metre.roundToInt()} m)",
        "Tanışmak ister misin? İkiniz de onaylarsanız sohbet açılır.",
        anaEkran(c),
        eylem(c, android.R.drawable.ic_menu_add, "🤝 Tanış", BildirimAlici.TANIS, k.uc),
        eylem(c, android.R.drawable.ic_menu_close_clear_cancel, "Geç", BildirimAlici.GEC, k.uc))

    fun istek(c: Context, k: Motor.Kisi) = yaz(c, k.uc,
        "Bir ${k.meslek} seninle tanışmak istiyor",
        "Kabul edersen sohbet açılır.",
        anaEkran(c),
        eylem(c, android.R.drawable.ic_menu_add, "✅ Kabul", BildirimAlici.KABUL, k.uc),
        eylem(c, android.R.drawable.ic_menu_close_clear_cancel, "Reddet", BildirimAlici.RED, k.uc))

    fun baglandi(c: Context, k: Motor.Kisi) = yaz(c, k.uc,
        "Sohbet açıldı: ${k.meslek}", "Yazmak için dokun.", sohbetEkrani(c, k.uc))

    fun mesaj(c: Context, k: Motor.Kisi, yazi: String) = yaz(c, k.uc,
        if (k.ad.isNotBlank()) "${k.ad} (${k.meslek})" else k.meslek, yazi, sohbetEkrani(c, k.uc))

    fun kapat(c: Context, uc: String) = nm(c).cancel(id(uc))
}

/** Bildirimdeki "Tanış / Geç / Kabul / Reddet" düğmeleri. */
class BildirimAlici : BroadcastReceiver() {
    companion object {
        const val TANIS = "com.hasan.tanis.TANIS"
        const val GEC = "com.hasan.tanis.GEC"
        const val KABUL = "com.hasan.tanis.KABUL"
        const val RED = "com.hasan.tanis.RED"
    }

    override fun onReceive(c: Context, i: Intent) {
        val uc = i.getStringExtra("uc") ?: return
        when (i.action) {
            TANIS, KABUL -> Motor.tanis(uc)
            RED -> Motor.reddet(uc)
            GEC -> Bildirim.kapat(c, uc)
        }
    }
}
