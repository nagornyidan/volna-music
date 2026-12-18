package com.volna.music.data

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Deezer stream decryption ("BF_CBC_STRIPE").
 *
 * Deezer's legacy CDN URLs (containing "/mobile/" or "/media/") serve audio in
 * 6144-byte stripes: the first 2048 bytes of every stripe are encrypted with
 * Blowfish/CBC (no padding, IV 00 01 02 03 04 05 06 07), the rest of the stripe
 * is plain. A final stripe shorter than 2048 bytes is not encrypted. The
 * 16-byte key is derived from the track id (see [deezerBlowfishKey]). This
 * matches the scheme used by deemix/deezer-js and other Deezer clients.
 */
object DeezerCrypto {
    const val STRIPE_SIZE = 6144
    const val ENCRYPTED_BYTES = 2048

    private const val SECRET = "g4el58wc0zvf9na1"

    /** 16-byte Blowfish key: md5(trackId) as ASCII hex, XORed with itself and [SECRET]. */
    fun blowfishKey(trackId: String): ByteArray {
        val hash = MessageDigest.getInstance("MD5")
            .digest(trackId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return ByteArray(16) { i ->
            (hash[i].code xor hash[i + 16].code xor SECRET[i].code).toByte()
        }
    }
}

/**
 * Stateful in-place decryptor for one Deezer track stream. Not thread-safe;
 * create one per playback data source. [decryptStripeInPlace] must be called
 * once for each consecutive 6144-byte stripe (the final stripe may be shorter);
 * [length] is the number of valid bytes in [buffer].
 */
class DeezerStreamDecryptor(trackId: String) {
    private val key = SecretKeySpec(DeezerCrypto.blowfishKey(trackId), "Blowfish")
    private val iv = IvParameterSpec(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7))
    private var cipher: Cipher? = null

    fun decryptStripeInPlace(buffer: ByteArray, length: Int = buffer.size) {
        if (length < DeezerCrypto.ENCRYPTED_BYTES) return
        val c = cipher ?: Cipher.getInstance("Blowfish/CBC/NoPadding").also { cipher = it }
        c.init(Cipher.DECRYPT_MODE, key, iv)
        val decrypted = c.doFinal(buffer, 0, DeezerCrypto.ENCRYPTED_BYTES)
        System.arraycopy(decrypted, 0, buffer, 0, DeezerCrypto.ENCRYPTED_BYTES)
    }
}

/**
 * Convenience for tests/offline use: decrypts a complete captured stream that
 * is split into 6144-byte stripes. For streaming playback the player uses
 * [DeezerStreamDecryptor] directly on each stripe.
 */
fun decryptDeezerStream(encrypted: ByteArray, trackId: String): ByteArray {
    val out = encrypted.copyOf()
    val decryptor = DeezerStreamDecryptor(trackId)
    var offset = 0
    while (offset < out.size) {
        val len = minOf(DeezerCrypto.STRIPE_SIZE, out.size - offset)
        val stripe = out.copyOfRange(offset, offset + len)
        decryptor.decryptStripeInPlace(stripe, len)
        System.arraycopy(stripe, 0, out, offset, len)
        offset += len
    }
    return out
}
