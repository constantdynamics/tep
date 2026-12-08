package nl.constantdynamics.tep.sync

import java.security.SecureRandom

/** Base64url (RFC 4648 §5) without padding, decoded strictly: canonical encodings only, or null. */
object B64u {
    private const val ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private val LOOKUP = IntArray(128) { -1 }.also { t -> ALPHA.forEachIndexed { i, c -> t[c.code] = i } }

    fun encode(u: ByteArray): String {
        val sb = StringBuilder((u.size * 4 + 2) / 3)
        var i = 0
        while (i + 2 < u.size) {
            val n = (u[i].toInt() and 255 shl 16) or (u[i + 1].toInt() and 255 shl 8) or (u[i + 2].toInt() and 255)
            sb.append(ALPHA[n shr 18 and 63]).append(ALPHA[n shr 12 and 63]).append(ALPHA[n shr 6 and 63]).append(ALPHA[n and 63])
            i += 3
        }
        when (u.size - i) {
            1 -> {
                val n = u[i].toInt() and 255 shl 16
                sb.append(ALPHA[n shr 18 and 63]).append(ALPHA[n shr 12 and 63])
            }
            2 -> {
                val n = (u[i].toInt() and 255 shl 16) or (u[i + 1].toInt() and 255 shl 8)
                sb.append(ALPHA[n shr 18 and 63]).append(ALPHA[n shr 12 and 63]).append(ALPHA[n shr 6 and 63])
            }
        }
        return sb.toString()
    }

    /** Strict decode; [bytes] is the exact expected length (or null for any length). */
    fun decode(s: String?, bytes: Int? = null): ByteArray? {
        if (s == null || s.length % 4 == 1) return null
        for (c in s) if (c.code >= 128 || LOOKUP[c.code] < 0) return null
        val len = s.length * 3 / 4
        if (bytes != null && (len != bytes || s.length != (bytes * 4 + 2) / 3)) return null
        val out = ByteArray(len)
        var o = 0
        var acc = 0
        var bits = 0
        for (c in s) {
            acc = (acc shl 6) or LOOKUP[c.code]
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[o++] = (acc shr bits and 255).toByte()
                acc = acc and ((1 shl bits) - 1)
            }
        }
        return if (acc == 0) out else null
    }
}

object Rand {
    private val rng = SecureRandom()
    fun bytes(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 255) }
fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
