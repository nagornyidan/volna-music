package com.volna.music.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.util.UUID

/**
 * Local storage for everything user-related: proxy settings, liked tracks, local
 * playlists, listening history, recent searches and the audio quality preference.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("volna_prefs", Context.MODE_PRIVATE)

    @Volatile
    var proxyConfig: ProxyConfig = ProxyConfig.fromJson(prefs.getString(KEY_PROXY, null))
        private set
    private val _proxy = MutableStateFlow(proxyConfig)
    val proxy: StateFlow<ProxyConfig> = _proxy.asStateFlow()

    @Volatile
    var quality: String = prefs.getString(KEY_QUALITY, QUALITY_HIGH) ?: QUALITY_HIGH
        private set
    private val _quality = MutableStateFlow(quality)
    val qualityFlow: StateFlow<String> = _quality.asStateFlow()

    // Old saved items from removed preview-only sources must not linger:
    // Spotify is gone completely, and Deezer tracks saved before 1.1.2 were
    // 30-second previews from the public API. Deezer is back in 1.1.2 with
    // full tracks via ARL, so real Deezer tracks (longer than a preview) are kept.
    private fun isUnsupportedLegacy(track: Track): Boolean =
        track.source == "spotify" || (track.source == TrackSource.DEEZER && track.durationSec in 1..31)

    private val _liked = MutableStateFlow(
        Track.listFromJson(prefs.getString(KEY_LIKED, null)).filterNot { isUnsupportedLegacy(it) }
    )
    val liked: StateFlow<List<Track>> = _liked.asStateFlow()

    private val _playlists = MutableStateFlow(
        LocalPlaylist.listFromJson(prefs.getString(KEY_PLAYLISTS, null)).map { playlist ->
            playlist.copy(tracks = playlist.tracks.filterNot { isUnsupportedLegacy(it) })
        }
    )
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    private val _history = MutableStateFlow(
        Track.listFromJson(prefs.getString(KEY_HISTORY, null)).filterNot { isUnsupportedLegacy(it) }
    )
    val history: StateFlow<List<Track>> = _history.asStateFlow()

    private val _recentSearches = MutableStateFlow(readStrings(prefs.getString(KEY_RECENT, null)))
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    // ---- external sources
    @Volatile
    var subsonicConfig: SubsonicConfig = SubsonicConfig.fromJson(prefs.getString(KEY_SUBSONIC, null))
        private set
    private val _subsonic = MutableStateFlow(subsonicConfig)
    val subsonicFlow: StateFlow<SubsonicConfig> = _subsonic.asStateFlow()

    @Volatile
    var vkToken: String = prefs.getString(KEY_VK_TOKEN, "") ?: ""
        private set
    private val _vkToken = MutableStateFlow(vkToken)
    val vkTokenFlow: StateFlow<String> = _vkToken.asStateFlow()

    /** Deezer account cookie (arl). Stored locally and never sent anywhere except deezer.com. */
    @Volatile
    var deezerArl: String = normalizeDeezerArl(prefs.getString(KEY_DEEZER_ARL, "") ?: "")
        private set
    private val _deezerArl = MutableStateFlow(deezerArl)
    val deezerArlFlow: StateFlow<String> = _deezerArl.asStateFlow()

    private val _localTracks = MutableStateFlow(Track.listFromJson(prefs.getString(KEY_LOCAL_TRACKS, null)))
    val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()

    // ---------------------------------------------------------------- proxy / sound

    fun updateProxy(cfg: ProxyConfig) {
        proxyConfig = cfg
        _proxy.value = cfg
        prefs.edit().putString(KEY_PROXY, cfg.toJson().toString()).apply()
        AppGraph.onProxyChanged(cfg)
    }

    fun setQuality(value: String) {
        if (value == quality) return
        quality = value
        _quality.value = value
        prefs.edit().putString(KEY_QUALITY, value).apply()
    }

    // ---------------------------------------------------------------- external sources

    fun updateSubsonic(cfg: SubsonicConfig) {
        subsonicConfig = cfg
        _subsonic.value = cfg
        prefs.edit().putString(KEY_SUBSONIC, cfg.toJson().toString()).apply()
    }

    fun updateVkToken(token: String) {
        val trimmed = token.trim()
        vkToken = trimmed
        _vkToken.value = trimmed
        prefs.edit().putString(KEY_VK_TOKEN, trimmed).apply()
    }

    fun updateDeezerArl(arl: String) {
        val normalized = normalizeDeezerArl(arl)
        deezerArl = normalized
        _deezerArl.value = normalized
        prefs.edit().putString(KEY_DEEZER_ARL, normalized).apply()
    }

    fun addLocalTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val next = (_localTracks.value + tracks).distinctBy { it.id }
        _localTracks.value = next
        prefs.edit().putString(KEY_LOCAL_TRACKS, Track.listToJson(next)).apply()
    }

    fun removeLocalTrack(trackId: String) {
        val next = _localTracks.value.filterNot { it.id == trackId }
        _localTracks.value = next
        prefs.edit().putString(KEY_LOCAL_TRACKS, Track.listToJson(next)).apply()
    }

    // ---------------------------------------------------------------- liked tracks

    fun toggleLike(track: Track): Boolean {
        val current = _liked.value
        val exists = current.any { it.id == track.id }
        val next = if (exists) current.filterNot { it.id == track.id } else listOf(track) + current
        _liked.value = next
        prefs.edit().putString(KEY_LIKED, Track.listToJson(next)).apply()
        return !exists
    }

    fun isLiked(id: String): Boolean = _liked.value.any { it.id == id }

    // ---------------------------------------------------------------- local playlists

    fun createPlaylist(name: String, initial: List<Track> = emptyList()): LocalPlaylist {
        val playlist = LocalPlaylist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { "Новый плейлист" },
            tracks = initial.distinctBy { it.id },
            createdAt = System.currentTimeMillis(),
        )
        savePlaylists(_playlists.value + playlist)
        return playlist
    }

    fun deletePlaylist(id: String) {
        savePlaylists(_playlists.value.filterNot { it.id == id })
    }

    fun addToPlaylist(playlistId: String, track: Track): Boolean {
        val current = _playlists.value
        val playlist = current.find { it.id == playlistId } ?: return false
        if (playlist.tracks.any { it.id == track.id }) return false
        savePlaylists(current.map { if (it.id == playlistId) it.copy(tracks = it.tracks + track) else it })
        return true
    }

    fun removeFromPlaylist(playlistId: String, trackId: String) {
        savePlaylists(
            _playlists.value.map {
                if (it.id == playlistId) it.copy(tracks = it.tracks.filterNot { t -> t.id == trackId }) else it
            }
        )
    }

    fun renamePlaylist(id: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        savePlaylists(_playlists.value.map { if (it.id == id) it.copy(name = trimmed) else it })
    }

    private fun savePlaylists(list: List<LocalPlaylist>) {
        _playlists.value = list
        prefs.edit().putString(KEY_PLAYLISTS, LocalPlaylist.listToJson(list)).apply()
    }

    // ---------------------------------------------------------------- history

    fun addToHistory(track: Track) {
        val next = (listOf(track) + _history.value.filterNot { it.id == track.id }).take(100)
        if (next == _history.value) return
        _history.value = next
        prefs.edit().putString(KEY_HISTORY, Track.listToJson(next)).apply()
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    // ---------------------------------------------------------------- recent searches

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val next = (listOf(trimmed) + _recentSearches.value.filterNot { it.equals(trimmed, ignoreCase = true) }).take(15)
        _recentSearches.value = next
        prefs.edit().putString(KEY_RECENT, stringListToJson(next)).apply()
    }

    fun removeRecentSearch(query: String) {
        val next = _recentSearches.value.filterNot { it == query }
        _recentSearches.value = next
        prefs.edit().putString(KEY_RECENT, stringListToJson(next)).apply()
    }

    fun clearRecentSearches() {
        _recentSearches.value = emptyList()
        prefs.edit().remove(KEY_RECENT).apply()
    }

    private fun stringListToJson(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun readStrings(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    companion object {
        const val QUALITY_HIGH = "high"
        const val QUALITY_SAVER = "saver"
        private const val KEY_PROXY = "proxy"
        private const val KEY_QUALITY = "quality"
        private const val KEY_LIKED = "liked"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_HISTORY = "history"
        private const val KEY_RECENT = "recent_searches"
        private const val KEY_SUBSONIC = "subsonic"
        private const val KEY_VK_TOKEN = "vk_token"
        private const val KEY_DEEZER_ARL = "deezer_arl"
        private const val KEY_LOCAL_TRACKS = "local_tracks"
    }
}
