package com.hasan.tanis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.widget.Toast

/** Tüm bildirimler burada. Her kişi için tek bildirim (jetona göre). */
object Bildirim {
    private const val KANAL_SERVIS = "kesif"
    private const val KANAL_YAKIN = "yakin"
    const val SERVIS_ID = 1

    private fun nm(c: Context) = c.getSystemService(NotificationManager::class.java)
    private fun id(j: String) = (j.hashCode() and 0x7fffffff) or 0x100

    fun kanallar(c: Context) {
        nm(c).createNotificationChannel(
            NotificationChannel(KANAL_SERVIS, "Keşif açık", NotificationManager.IMPORTANCE_LOW))
        nm(c).createNotificationChannel(
            NotificationChannel(KANAL_YAKIN, "Yakındaki kişiler ve mesajlar", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun anaEkran(c: Context) = PendingIntent.getActivity(c, 0,
        Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun sohbetEkrani(c: Context, j: String) = PendingIntent.getActivity(c, id(j),
        Intent(c, SohbetActivity::class.java).putExtra("j", j),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun eylem(c: Context, ikon: Int, yazi: String, ne: String, j: String): Notification.Action {
        val i = Intent(c, BildirimAlici::class.java).setAction(ne).putExtra("j", j)
        val pi = PendingIntent.getBroadcast(c, (ne + j).hashCode(), i,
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
                Icon.createWithResource(c, android.R.drawable.ic_menu_close_clear_cancel), "Kapat", dur).build())
            .build()
    }

    private fun yaz(c: Context, j: String, baslik: String, metin: String,
                    tik: PendingIntent, vararg eylemler: Notification.Action) {
        val b = Notification.Builder(c, KANAL_YAKIN)
            .setSmallIcon(android.R.drawable.ic_menu_myplaces)
            .setContentTitle(baslik)
            .setContentText(metin)
            .setStyle(Notification.BigTextStyle().bigText(metin))
            .setContentIntent(tik)
            .setAutoCancel(true)
        eylemler.forEach { b.addAction(it) }
        nm(c).notify(id(j), b.build())
    }

    fun yakinda(c: Context, k: Motor.Kisi, m: Motor.Olcum) {
        val ek = if (Motor.beniArar(k)) " O da senin mesleğini arıyor." else ""
        yaz(c, k.jeton,
            "Yakınında bir ${Profil.meslekAdi(k.meslek)} var (${Ui.mesafeYazi(m.metre)})",
            "Tanışmak ister misin? İkiniz de onaylarsanız sohbet açılır.$ek",
            anaEkran(c),
            eylem(c, android.R.drawable.ic_menu_add, "Tanış", BildirimAlici.TANIS, k.jeton),
            eylem(c, android.R.drawable.ic_menu_close_clear_cancel, "Geç", BildirimAlici.GEC, k.jeton))
    }

    fun istek(c: Context, k: Motor.Kisi) = yaz(c, k.jeton,
        "Bir ${Profil.meslekAdi(k.meslek)} seninle tanışmak istiyor",
        "Kabul edersen sohbet açılır.",
        anaEkran(c),
        eylem(c, android.R.drawable.ic_menu_add, "Kabul et", BildirimAlici.KABUL, k.jeton),
        eylem(c, android.R.drawable.ic_menu_close_clear_cancel, "Reddet", BildirimAlici.RED, k.jeton))

    fun baglandi(c: Context, k: Motor.Kisi) = yaz(c, k.jeton,
        "Sohbet açıldı: ${Profil.meslekAdi(k.meslek)}", "Yazmak için dokun.", sohbetEkrani(c, k.jeton))

    fun mesaj(c: Context, k: Motor.Kisi, yazi: String) = yaz(c, k.jeton,
        if (k.ad.isNotBlank()) "${k.ad} · ${Profil.meslekAdi(k.meslek)}" else Profil.meslekAdi(k.meslek),
        yazi, sohbetEkrani(c, k.jeton))

    fun kapat(c: Context, j: String) = nm(c).cancel(id(j))
}

/** Bildirimdeki "Tanış / Geç / Kabul et / Reddet" düğmeleri. */
class BildirimAlici : BroadcastReceiver() {
    companion object {
        const val TANIS = "com.hasan.tanis.TANIS"
        const val GEC = "com.hasan.tanis.GEC"
        const val KABUL = "com.hasan.tanis.KABUL"
        const val RED = "com.hasan.tanis.RED"
    }

    override fun onReceive(c: Context, i: Intent) {
        val j = i.getStringExtra("j") ?: return
        when (i.action) {
            TANIS, KABUL -> Motor.tanis(j)?.let { Toast.makeText(c, it, Toast.LENGTH_LONG).show() }
            RED -> Motor.reddet(j)
            GEC -> Bildirim.kapat(c, j)
        }
    }
}
