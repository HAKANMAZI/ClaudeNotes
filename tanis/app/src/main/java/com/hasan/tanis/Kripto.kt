package com.hasan.tanis

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * UÇTAN UCA ŞİFRELEME
 * Mesajlar herkese açık bir sunucudan geçiyor; bu yüzden ad, not ve sohbet
 * şifreleniyor. Her açılışta yeni anahtar çifti üretilir (ECDH P-256).
 * İki taraf açık anahtarlarını değiştirir, ortak gizli anahtarı kendisi hesaplar,
 * mesajları AES-GCM ile şifreler. Sunucu sadece anlamsız bayt görür.
 */
object Kripto {
    private lateinit var cift: KeyPair
    private val rastgele = SecureRandom()

    fun yeni() {
        cift = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
    }

    fun acikAnahtar(): String = Base64.encodeToString(cift.public.encoded, Base64.NO_WRAP)

    fun anahtarCoz(s: String): PublicKey? = try {
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(s, Base64.NO_WRAP)))
    } catch (_: Exception) { null }

    /** Karşı tarafın açık anahtarı + benim gizli anahtarım → ortak AES anahtarı */
    fun ortakAnahtar(karsi: PublicKey): SecretKeySpec {
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(cift.private)
        ka.doPhase(karsi, true)
        val ozet = MessageDigest.getInstance("SHA-256").digest(ka.generateSecret())
        return SecretKeySpec(ozet, "AES")
    }

    fun sifrele(k: SecretKeySpec, metin: String): String {
        val iv = ByteArray(12).also { rastgele.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv))
        return Base64.encodeToString(iv + c.doFinal(metin.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun coz(k: SecretKeySpec, s: String): String? = try {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b.copyOfRange(0, 12)))
        String(c.doFinal(b.copyOfRange(12, b.size)), Charsets.UTF_8)
    } catch (_: Exception) { null }
}
