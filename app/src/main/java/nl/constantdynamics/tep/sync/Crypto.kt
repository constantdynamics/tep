package nl.constantdynamics.tep.sync

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** The few primitives the sync protocols need, on top of javax.crypto (available on every Android version). */
object Crypto {
    fun hmac(alg: String, key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance(alg).run {
            init(SecretKeySpec(key, alg))
            doFinal(data)
        }

    fun hmacSha256(key: ByteArray, data: ByteArray) = hmac("HmacSHA256", key, data)
    fun hmacSha512(key: ByteArray, data: ByteArray) = hmac("HmacSHA512", key, data)
    fun sha512(data: ByteArray): ByteArray = MessageDigest.getInstance("SHA-512").digest(data)

    /** HKDF-SHA-256 (RFC 5869), as WebCrypto's deriveBits({name: "HKDF", hash: "SHA-256", salt, info}). */
    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prk = hmacSha256(if (salt.isEmpty()) ByteArray(32) else salt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var pos = 0
        var counter = 1
        while (pos < length) {
            t = hmacSha256(prk, t + info + byteArrayOf(counter.toByte()))
            val n = minOf(t.size, length - pos)
            System.arraycopy(t, 0, out, pos, n)
            pos += n
            counter++
        }
        return out
    }

    fun aesGcmEncrypt(key: ByteArray, iv: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            updateAAD(aad)
            doFinal(plain)
        }

    /** Null when the tag does not verify. */
    fun aesGcmDecrypt(key: ByteArray, iv: ByteArray, sealed: ByteArray, aad: ByteArray): ByteArray? =
        try {
            Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                updateAAD(aad)
                doFinal(sealed)
            }
        } catch (e: Exception) {
            null
        }

    fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)
}
