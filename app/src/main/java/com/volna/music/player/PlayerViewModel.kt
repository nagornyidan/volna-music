package com.volna.music.player

import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.volna.music.data.AppGraph
import com.volna.music.data.Track
import com.volna.music.data.coverUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * UI-side connection to PlaybackService. Holds all playback state as Compose state
 * and forwards user actions to the MediaController.
 */
class PlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private var controller: MediaController? = null
    private var playJob: Job? = null

    var isConnected by mutableStateOf(false)
        private set
    var currentTrack by mutableStateOf<Track?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set
    var queue by mutableStateOf<List<Track>>(emptyList())
        private set
    var currentIndex by mutableStateOf(-1)
        private set
    var errorMessage by mutableStateOf<String?>(null)

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncAll(player)
        }

        override fun onPlayerError(error: PlaybackException) {
            // Our resolver/extractors throw IOExceptions with human-readable
            // Russian messages (e.g. SoundCloud Go+, VK errors); surface them.
            val specific = generateSequence(error.cause) { it.cause }
                .mapNotNull { it.message }
                .firstOrNull { msg -> msg.any { it in '\u0400'..'\u04FF' } }
            errorMessage = specific?.take(180)
                ?: "Не удалось загрузить трек. Проверьте прокси и подключение."
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(context, token).buildAsync()
        controllerFuture.addListener({
            try {
                val c = controllerFuture.get()
                controller = c
                c.addListener(playerListener)
                isConnected = true
                syncAll(c)
            } catch (t: Throwable) {
                errorMessage = "Не удалось подключиться к сервису воспроизведения"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun syncAll(player: Player) {
        isPlaying = player.isPlaying
        isBuffering = player.playbackState == Player.STATE_BUFFERING
        shuffle = player.shuffleModeEnabled
        repeatMode = player.repeatMode
        val index = player.currentMediaItemIndex
        currentIndex = index
        val item = player.currentMediaItem
        val track = item?.toTrack()
        currentTrack = track
        val count = player.mediaItemCount
        val list = ArrayList<Track>(count)
        for (i in 0 until count) list.add(player.getMediaItemAt(i).toTrack())
        queue = list
        val duration = player.duration
        durationMs = if (duration != C.TIME_UNSET && duration > 0) {
            duration
        } else {
            (track?.durationSec ?: 0L) * 1000L
        }
    }

    fun clearError() {
        errorMessage = null
    }

    fun currentPosition(): Long =
        controller?.let { c -> runCatching { c.currentPosition }.getOrDefault(0L).coerceAtLeast(0L) } ?: 0L

    // ---------------------------------------------------------------- queue building

    private suspend fun buildMediaItems(tracks: List<Track>, startIndex: Int): List<MediaItem> = coroutineScope {
        val artwork = arrayOfNulls<ByteArray>(tracks.size)
        // Only artwork for the first few upcoming tracks is embedded in MediaItems
        // (used by the media notification); the rest is loaded by Coil in the UI.
        val prefetch = (startIndex until minOf(tracks.size, startIndex + 5)).toList()
        prefetch.map { i ->
            async(Dispatchers.IO) { artwork[i] = fetchArtwork(tracks[i].thumbnailUrl) }
        }.awaitAll()
        tracks.mapIndexed { i, track -> track.toMediaItem(artwork[i]) }
    }

    private fun fetchArtwork(thumbUrl: String): ByteArray? {
        if (thumbUrl.isBlank()) return null
        if (thumbUrl.startsWith("file:")) {
            return try {
                val path = android.net.Uri.parse(thumbUrl).path ?: return null
                val file = java.io.File(path)
                if (!file.exists() || file.length() == 0L || file.length() > 400_000L) return null
                file.readBytes()
            } catch (t: Throwable) {
                null
            }
        }
        return try {
            val request = Request.Builder()
                .url(coverUrl(thumbUrl, 320))
                .header("User-Agent", PlaybackService.USER_AGENT)
                .build()
            val call = AppGraph.httpClient.newCall(request)
            call.timeout().timeout(4, TimeUnit.SECONDS)
            call.execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > 400_000) null else bytes
            }
        } catch (t: Throwable) {
            null
        }
    }

    // ---------------------------------------------------------------- playback control

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val c = controller
        if (c == null) {
            errorMessage = "Плеер ещё запускается, попробуйте ещё раз"
            return
        }
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        // A newer tap wins: cancel the previous artwork prefetch/queue setup.
        playJob?.cancel()
        playJob = viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { buildMediaItems(tracks, index) }
            if (controller !== c) return@launch
            c.setMediaItems(items, index, 0L)
            c.shuffleModeEnabled = shuffle
            c.prepare()
            c.play()
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.mediaItemCount == 0) return
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
    }

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 4000L) {
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekToIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekTo(index, 0L)
            if (!c.playWhenReady) c.play()
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index !in 0 until c.mediaItemCount) return
        if (index == c.currentMediaItemIndex) return
        c.removeMediaItem(index)
    }

    fun playNext(track: Track) {
        val c = controller ?: return
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { track.toMediaItem(fetchArtwork(track.thumbnailUrl)) }
            val idx = c.currentMediaItemIndex
            val insertAt = if (c.mediaItemCount == 0 || idx < 0) 0 else (idx + 1).coerceAtMost(c.mediaItemCount)
            c.addMediaItem(insertAt, item)
        }
    }

    fun addToQueue(track: Track) {
        val c = controller ?: return
        viewModelScope.launch {
            val item = withContext(Dispatchers.IO) { track.toMediaItem(fetchArtwork(track.thumbnailUrl)) }
            c.addMediaItem(item)
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
        super.onCleared()
    }
}
