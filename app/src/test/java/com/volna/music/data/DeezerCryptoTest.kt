package com.volna.music.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Pure JVM tests for the Deezer ARL normalisation and BF_CBC_STRIPE decryption. */
class DeezerCryptoTest {

    @Test
    fun normalizesPastedArl() {
        assertEquals("abc123_-", normalizeDeezerArl("  abc123_- \n"))
        assertEquals("abc123_-", normalizeDeezerArl("arl=abc123_-"))
        assertEquals("abc123_-", normalizeDeezerArl("\"abc123_-\""))
        assertEquals("abc123_-", normalizeDeezerArl("  ARL='abc123_-'  "))
        assertEquals("", normalizeDeezerArl("   "))
        assertEquals("", normalizeDeezerArl("arl="))
    }

    @Test
    fun derivesBlowfishKeyFromTrackId() {
        // Independently computed: md5("676183") = 0eddc5de0fc767df1921f07817c83c7e,
        // each key byte = h[i] xor h[i+16] xor "g4el58wc0zvf9na1"[i].
        assertEquals(
            "66683339303d243e312b76693c3a3232",
            DeezerCrypto.blowfishKey("676183").toHex(),
        )
        assertEquals(
            "6c6c666b39662c37652575603c643439",
            DeezerCrypto.blowfishKey("3135556").toHex(),
        )
        assertEquals(16, DeezerCrypto.blowfishKey("1").size)
    }

    @Test
    fun decryptsFullStripesAndTrailingPartialStripe() {
        val trackId = "676183"
        val plain = ByteArray(DeezerCrypto.STRIPE_SIZE * 2 + 3000) { i ->
            ((i * 31 + 17) and 0xFF).toByte()
        }
        val encrypted = encryptLikeDeezer(plain, trackId)
        // The first 2048 bytes must differ after encryption (sanity check).
        assertFalse(plain.copyOfRange(0, 2048).contentEquals(encrypted.copyOfRange(0, 2048)))
        // Plain tail of the first stripe is untouched by the cipher.
        assertArrayEquals(
            plain.copyOfRange(2048, DeezerCrypto.STRIPE_SIZE),
            encrypted.copyOfRange(2048, DeezerCrypto.STRIPE_SIZE),
        )

        val decrypted = decryptDeezerStream(encrypted, trackId)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun leavesShortFinalStripeUnencrypted() {
        val trackId = "3135556"
        val plain = ByteArray(DeezerCrypto.STRIPE_SIZE + 500) { i -> ((i * 7 + 3) and 0xFF).toByte() }
        val encrypted = encryptLikeDeezer(plain, trackId)
        // Final 500 bytes (< 2048) are plain.
        assertArrayEquals(
            plain.copyOfRange(DeezerCrypto.STRIPE_SIZE, plain.size),
            encrypted.copyOfRange(DeezerCrypto.STRIPE_SIZE, encrypted.size),
        )
        assertArrayEquals(plain, decryptDeezerStream(encrypted, trackId))

        // A whole stream shorter than 2048 bytes is not decrypted at all.
        val tiny = ByteArray(1000) { i -> (i and 0xFF).toByte() }
        assertArrayEquals(tiny, decryptDeezerStream(tiny, trackId))
    }

    @Test
    fun decryptsEachStripeIndependentlyOfPosition() {
        val trackId = "676183"
        val plain = ByteArray(DeezerCrypto.STRIPE_SIZE * 3) { i -> ((i * 13 + 5) and 0xFF).toByte() }
        val encrypted = encryptLikeDeezer(plain, trackId)

        // Simulate the player reopening the stream at an arbitrary byte offset:
        // align down to a stripe boundary and decrypt stripes one by one.
        val position = DeezerCrypto.STRIPE_SIZE + 1234L
        val stripeStart = (position / DeezerCrypto.STRIPE_SIZE) * DeezerCrypto.STRIPE_SIZE
        val decryptor = DeezerStreamDecryptor(trackId)
        val out = ArrayList<Byte>()
        var offset = stripeStart.toInt()
        while (offset < encrypted.size) {
            val len = minOf(DeezerCrypto.STRIPE_SIZE, encrypted.size - offset)
            val stripe = encrypted.copyOfRange(offset, offset + len)
            decryptor.decryptStripeInPlace(stripe, len)
            out.addAll(stripe.toList())
            offset += len
        }
        val skip = (position - stripeStart).toInt()
        val result = out.drop(skip).toByteArray()
        assertArrayEquals(plain.copyOfRange(position.toInt(), plain.size), result)
    }

    private fun encryptLikeDeezer(plain: ByteArray, trackId: String): ByteArray {
        val out = plain.copyOf()
        val cipher = Cipher.getInstance("Blowfish/CBC/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(DeezerCrypto.blowfishKey(trackId), "Blowfish"),
            IvParameterSpec(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7)),
        )
        var offset = 0
        while (offset < out.size) {
            val len = minOf(DeezerCrypto.STRIPE_SIZE, out.size - offset)
            if (len >= DeezerCrypto.ENCRYPTED_BYTES) {
                val enc = cipher.doFinal(out, offset, DeezerCrypto.ENCRYPTED_BYTES)
                System.arraycopy(enc, 0, out, offset, DeezerCrypto.ENCRYPTED_BYTES)
            }
            offset += len
        }
        return out
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
