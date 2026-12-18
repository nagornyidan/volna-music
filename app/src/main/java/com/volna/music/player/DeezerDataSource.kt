package com.volna.music.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.volna.music.data.DeezerCrypto
import com.volna.music.data.DeezerStreamDecryptor
import java.io.IOException
import java.util.Base64

/** Internal pseudo-URI for a resolved Deezer stream (never sent over the network). */
const val DEEZER_STREAM_SCHEME = "dzstream"

/**
 * Builds a local pseudo-URI carrying the real CDN URL and the Deezer track id
 * whose MD5 derives the Blowfish decryption key.
 */
fun deezerStreamUri(trackId: String, url: String): Uri {
    val encoded = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(url.toByteArray(Charsets.UTF_8))
    return Uri.Builder()
        .scheme(DEEZER_STREAM_SCHEME)
        .authority("track")
        .appendPath(trackId)
        .appendQueryParameter("url", encoded)
        .build()
}

/**
 * Factory that wraps the regular network DataSource and adds on-the-fly
 * decryption for `dzstream://` URIs. All other URIs are passed through to the
 * upstream factory unchanged, so the proxy and Range logic of OkHttp are reused
 * for every source.
 */
@OptIn(UnstableApi::class)
class DeezerDataSourceFactory(private val upstreamFactory: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = DeezerDataSource(upstreamFactory)
}

/**
 * Progressive DataSource for Deezer CDN streams.
 *
 * Deezer's crypted CDN streams consist of 6144-byte stripes; the first 2048
 * bytes of each stripe are Blowfish/CBC encrypted (IV 00..07) and the rest is
 * plain. Playback may request any byte offset (ExoPlayer seeks by reopening the
 * source at a byte position), so the upstream request is aligned down to a
 * stripe boundary, each stripe is decrypted independently, and bytes before the
 * requested position (and beyond the requested length) are skipped.
 */
@OptIn(UnstableApi::class)
private class DeezerDataSource(
    private val upstreamFactory: DataSource.Factory,
) : DataSource {

    private val listeners = ArrayList<TransferListener>()
    private var upstream: DataSource? = null
    private var lastUri: Uri? = null
    private var decrypting = false

    private var decryptor: DeezerStreamDecryptor? = null
    private val stripe = ByteArray(DeezerCrypto.STRIPE_SIZE)
    private var stripeLen = 0
    private var stripePos = 0
    private var stripeReady = false
    private var inputEof = false
    private var skipInFirstStripe = 0L
    private var remaining = LENGTH_UNSET

    override fun addTransferListener(transferListener: TransferListener) {
        if (!listeners.contains(transferListener)) listeners.add(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        close()
        val uri = dataSpec.uri
        val ds = upstreamFactory.createDataSource()
        listeners.forEach { ds.addTransferListener(it) }
        upstream = ds

        if (uri.scheme != DEEZER_STREAM_SCHEME) {
            decrypting = false
            lastUri = uri
            return ds.open(dataSpec)
        }

        val trackId = uri.lastPathSegment.orEmpty()
        val encodedUrl = uri.getQueryParameter("url").orEmpty()
        if (trackId.isBlank() || encodedUrl.isBlank()) {
            throw IOException("Deezer: некорректная ссылка на поток")
        }
        val realUrl = try {
            String(Base64.getUrlDecoder().decode(encodedUrl), Charsets.UTF_8)
        } catch (t: Throwable) {
            throw IOException("Deezer: некорректная ссылка на поток", t)
        }
        val realUri = Uri.parse(realUrl)
        if (realUri.scheme != "http" && realUri.scheme != "https") {
            throw IOException("Deezer: некорректная ссылка на поток")
        }

        val position = dataSpec.position.coerceAtLeast(0L)
        val stripeStart = (position / DeezerCrypto.STRIPE_SIZE) * DeezerCrypto.STRIPE_SIZE
        skipInFirstStripe = position - stripeStart
        remaining = if (dataSpec.length != LENGTH_UNSET) dataSpec.length.coerceAtLeast(0L) else LENGTH_UNSET
        decryptor = DeezerStreamDecryptor(trackId)
        lastUri = realUri
        stripeLen = 0
        stripePos = 0
        stripeReady = false
        inputEof = false
        decrypting = true

        val upstreamSpec = dataSpec.buildUpon()
            .setUri(realUri)
            .setPosition(stripeStart)
            .setLength(LENGTH_UNSET)
            .build()
        val upstreamRemaining = ds.open(upstreamSpec)
        return when {
            remaining != LENGTH_UNSET -> remaining
            upstreamRemaining != LENGTH_UNSET && upstreamRemaining >= 0 ->
                (upstreamRemaining - skipInFirstStripe).coerceAtLeast(0L)
            else -> LENGTH_UNSET
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val ds = upstream ?: return C.RESULT_END_OF_INPUT
        if (!decrypting) return ds.read(buffer, offset, length)
        if (remaining == 0L) return C.RESULT_END_OF_INPUT

        while (true) {
            if (!stripeReady) {
                if (inputEof) return C.RESULT_END_OF_INPUT
                val readLen = fillStripe(ds)
                if (readLen <= 0) {
                    inputEof = true
                    return C.RESULT_END_OF_INPUT
                }
                stripeLen = readLen
                stripePos = 0
                decryptor?.decryptStripeInPlace(stripe, stripeLen)
                stripeReady = true
            }

            if (skipInFirstStripe > 0) {
                val available = (stripeLen - stripePos).toLong()
                val skip = minOf(skipInFirstStripe, available).toInt()
                stripePos += skip
                skipInFirstStripe -= skip
            }
            if (stripePos >= stripeLen) {
                stripeReady = false
                continue
            }

            var available = stripeLen - stripePos
            if (remaining != LENGTH_UNSET) {
                available = minOf(available.toLong(), remaining).toInt()
            }
            val toCopy = minOf(length, available)
            if (toCopy <= 0) return C.RESULT_END_OF_INPUT
            System.arraycopy(stripe, stripePos, buffer, offset, toCopy)
            stripePos += toCopy
            if (remaining != LENGTH_UNSET) remaining -= toCopy
            return toCopy
        }
    }

    private fun fillStripe(ds: DataSource): Int {
        var total = 0
        while (total < DeezerCrypto.STRIPE_SIZE) {
            val read = ds.read(stripe, total, DeezerCrypto.STRIPE_SIZE - total)
            if (read == C.RESULT_END_OF_INPUT || read <= 0) break
            total += read
        }
        return total
    }

    override fun getUri(): Uri? = lastUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        upstream?.responseHeaders ?: emptyMap()

    override fun close() {
        val ds = upstream
        upstream = null
        decrypting = false
        decryptor = null
        stripeLen = 0
        stripePos = 0
        stripeReady = false
        inputEof = false
        skipInFirstStripe = 0L
        remaining = LENGTH_UNSET
        ds?.close()
    }

    private companion object {
        const val LENGTH_UNSET = -1L
    }
}
