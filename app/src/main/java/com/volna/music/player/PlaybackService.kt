package com.volna.music.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.volna.music.MainActivity
import com.volna.music.R
import com.volna.music.data.AppGraph
import java.io.IOException

/**
 * Background playback service. ExoPlayer resolves "ymusic://track/{id}" to a fresh
 * audio stream URL through [AppGraph.resolver] (which goes through the proxy),
 * so queued tracks keep playing even when the UI is not visible. Resolved Deezer
 * CDN streams are wrapped in a local pseudo-URI and decrypted on the fly by
 * [DeezerDataSourceFactory].
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val retried = HashSet<String>()
    private var lastHistoryId: String? = null

    private fun recordHistory(item: MediaItem?) {
        if (item == null) return
        val track = item.toTrack()
        if (track.id.isBlank() || track.id == lastHistoryId) return
        lastHistoryId = track.id
        AppGraph.settings.addToHistory(track)
    }

    override fun onCreate() {
        super.onCreate()

        val networkFactory = DeezerDataSourceFactory(
            OkHttpDataSource.Factory(AppGraph.httpClient).setUserAgent(USER_AGENT)
        )
        val resolvingFactory = ResolvingDataSource.Factory(networkFactory) { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == "ymusic") {
                val trackId = uri.lastPathSegment
                if (trackId.isNullOrBlank()) throw IOException("Некорректная ссылка на трек")
                val resolved = AppGraph.resolver.resolve(trackId, uri.getQueryParameter("sc"))
                val deezerId = resolved.deezerTrackId
                if (deezerId != null) {
                    dataSpec.withUri(deezerStreamUri(deezerId, resolved.url))
                } else {
                    dataSpec.withUri(android.net.Uri.parse(resolved.url))
                }
            } else {
                dataSpec
            }
        }

        // DefaultDataSource plays local file:// tracks directly and delegates
        // network tracks (resolved to http/https) to OkHttp, which uses the proxy.
        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, resolvingFactory)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem != null && exoPlayer.playWhenReady &&
                    reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    recordHistory(mediaItem)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                // Covers the very first track: setMediaItems() fires the transition
                // while playWhenReady is still false, and playback starts right after.
                if (isPlaying) recordHistory(exoPlayer.currentMediaItem)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val id = exoPlayer.currentMediaItem?.mediaId
                    if (!id.isNullOrBlank()) retried.remove(id)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val index = exoPlayer.currentMediaItemIndex
                val item = exoPlayer.currentMediaItem ?: return
                val id = item.mediaId.orEmpty()
                if (id.isNotBlank() && retried.add(id)) {
                    // Stream URLs expire after several hours: resolve a fresh one and retry once.
                    AppGraph.resolver.invalidate(id)
                    if (index in 0 until exoPlayer.mediaItemCount) {
                        val position = exoPlayer.currentPosition.coerceAtLeast(0L)
                        exoPlayer.replaceMediaItem(index, item)
                        exoPlayer.seekTo(index, position)
                        exoPlayer.prepare()
                    }
                } else {
                    if (exoPlayer.hasNextMediaItem()) {
                        exoPlayer.seekToNextMediaItem()
                        exoPlayer.prepare()
                    } else {
                        exoPlayer.stop()
                    }
                }
            }
        })
        player = exoPlayer

        val provider = DefaultMediaNotificationProvider(this)
        provider.setSmallIcon(R.drawable.ic_stat_music)
        setMediaNotificationProvider(provider)

        // Tapping the playback notification opens the app.
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val exoPlayer = player
        if (exoPlayer == null || !exoPlayer.playWhenReady || exoPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }
}
