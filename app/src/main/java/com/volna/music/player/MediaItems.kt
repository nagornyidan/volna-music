package com.volna.music.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.volna.music.data.Track
import com.volna.music.data.TrackSource
import java.io.File

const val TRACK_URI_PREFIX = "ymusic://track/"
const val EXTRA_DURATION_SEC = "durationSec"
const val EXTRA_SOURCE = "source"
const val EXTRA_STREAM_URL = "streamUrl"
const val EXTRA_STREAM_PATH = "streamPath"
const val EXTRA_ALBUM = "album"

/**
 * Builds the player queue entry for a track. The source is carried in the item's
 * extras so history, likes and the notification can restore it after a restart.
 *
 * The playback URI depends on the source:
 *  - local files        → file:// URI, played directly
 *  - VK                  → direct audio URL returned by the API
 *  - SoundCloud         → pseudo-URI with the page URL, extracted on demand
 *  - Deezer             → "ymusic://track/dz_{id}", resolved via ARL; crypted CDN streams are decrypted on demand
 *  - Subsonic/YouTube   → "ymusic://track/{id}", resolved on demand by PlaybackService
 */
fun Track.toMediaItem(artwork: ByteArray? = null): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setArtworkUri(thumbnailUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
        .setExtras(
            Bundle().apply {
                putLong(EXTRA_DURATION_SEC, durationSec)
                putString(EXTRA_SOURCE, source)
                putString(EXTRA_STREAM_URL, streamUrl)
                putString(EXTRA_STREAM_PATH, streamPath)
                putString(EXTRA_ALBUM, album)
            }
        )
    if (artwork != null && artwork.isNotEmpty()) {
        metadata.setArtworkData(artwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
    }
    val builder = MediaItem.Builder()
        .setMediaId(id)
        .setUri(playbackUri())
        .setMediaMetadata(metadata.build())
    // Free SoundCloud tracks are served as HLS (m3u8); tell ExoPlayer's media
    // source factory so it selects HlsMediaSource instead of progressive.
    if (source == TrackSource.SOUNDCLOUD && streamUrl.isNotBlank()) {
        builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    }
    return builder.build()
}

private fun Track.playbackUri(): Uri = when {
    source == TrackSource.LOCAL && streamPath.isNotBlank() -> Uri.fromFile(File(streamPath))
    source == TrackSource.VK && streamUrl.isNotBlank() -> Uri.parse(streamUrl)
    source == TrackSource.SOUNDCLOUD && streamUrl.isNotBlank() -> Uri.Builder()
        .scheme("ymusic")
        .authority("track")
        .appendPath(id)
        .appendQueryParameter("sc", streamUrl)
        .build()
    else -> Uri.parse("$TRACK_URI_PREFIX$id")
}

fun MediaItem.toTrack(): Track {
    val md = mediaMetadata
    val extras = md.extras
    return Track(
        id = mediaId.orEmpty(),
        title = md.title?.toString().orEmpty().ifBlank { "Без названия" },
        artist = md.artist?.toString().orEmpty().ifBlank { "Неизвестный исполнитель" },
        durationSec = extras?.getLong(EXTRA_DURATION_SEC, 0L) ?: 0L,
        thumbnailUrl = md.artworkUri?.toString().orEmpty(),
        source = extras?.getString(EXTRA_SOURCE)?.takeIf { it.isNotBlank() } ?: TrackSource.YOUTUBE,
        streamUrl = extras?.getString(EXTRA_STREAM_URL).orEmpty(),
        streamPath = extras?.getString(EXTRA_STREAM_PATH).orEmpty(),
        album = extras?.getString(EXTRA_ALBUM).orEmpty(),
    )
}
