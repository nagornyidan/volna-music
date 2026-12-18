package com.volna.music.data

import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * A resolved playback source. [deezerTrackId] is non-null when the stream is a
 * Deezer crypted CDN stream that must be decrypted with the key derived from
 * that track id (see [DeezerCrypto] and the player's decrypting DataSource).
 */
data class ResolvedSource(
    val url: String,
    val deezerTrackId: String? = null,
)

/**
 * Resolves a queued track to a direct audio stream URL and keeps it in memory for
 * a while (YouTube/SoundCloud/Deezer stream URLs can expire). Called from
 * ExoPlayer's loading thread, so it blocks the caller until the URL is ready.
 *
 * Source routing:
 *  - "sub_" ids   → Subsonic-compatible server (fresh URL is built from settings)
 *  - "dz_" ids    → Deezer via the user's ARL cookie and internal API
 *  - [locator] set → SoundCloud page URL, extracted on demand
 *  - anything else → YouTube Music video id
 */
class StreamUrlResolver(
    private val repository: MusicRepository,
    private val external: ExternalRepository,
    private val settings: SettingsStore,
) {
    private data class Entry(
        val url: String,
        val expiresAt: Long,
        val deezerTrackId: String? = null,
    )

    private val cache = ConcurrentHashMap<String, Entry>()
    private val ttlMs = 80 * 60 * 1000L
    private val deezerTtlMs = 20 * 60 * 1000L

    fun resolve(trackId: String, locator: String? = null): ResolvedSource {
        val high = settings.quality == SettingsStore.QUALITY_HIGH
        val (source, key) = when {
            !locator.isNullOrBlank() -> TrackSource.SOUNDCLOUD to "sc|$trackId"
            trackId.startsWith("sub_") -> TrackSource.SUBSONIC to "sub|$trackId"
            trackId.startsWith("dz_") -> TrackSource.DEEZER to "dz|$trackId"
            else -> TrackSource.YOUTUBE to "yt|$trackId"
        }
        val now = System.currentTimeMillis()
        cache[key]?.let { entry ->
            if (entry.expiresAt > now && entry.url.isNotBlank()) {
                return ResolvedSource(entry.url, entry.deezerTrackId)
            }
        }
        val resolved: ResolvedSource = runBlocking {
            when (source) {
                TrackSource.SUBSONIC -> {
                    val cfg = settings.subsonicConfig
                    if (!cfg.isConfigured) throw IOException("Сервер не настроен")
                    ResolvedSource(subsonicStreamUrl(cfg, trackId.removePrefix("sub_")))
                }
                TrackSource.DEEZER -> {
                    val arl = settings.deezerArl
                    if (arl.isBlank()) {
                        throw IOException("Deezer не настроен. Укажите ARL в разделе «Источники».")
                    }
                    val rawId = trackId.removePrefix("dz_")
                    val stream = external.deezerResolveStream(arl, rawId, high)
                    ResolvedSource(
                        url = stream.url,
                        deezerTrackId = if (stream.crypted) rawId else null,
                    )
                }
                TrackSource.SOUNDCLOUD -> ResolvedSource(repository.resolveSoundCloud(locator.orEmpty()))
                else -> ResolvedSource(repository.resolveAudio(trackId, high).url)
            }
        }
        if (cache.size > 400) cache.clear()
        val ttl = if (source == TrackSource.DEEZER) deezerTtlMs else ttlMs
        cache[key] = Entry(resolved.url, now + ttl, resolved.deezerTrackId)
        return resolved
    }

    fun invalidate(trackId: String) {
        cache.keys.removeAll { it.endsWith("|$trackId") }
    }

    fun clear() {
        cache.clear()
    }
}
