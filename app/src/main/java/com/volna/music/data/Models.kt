package com.volna.music.data

import org.json.JSONArray
import org.json.JSONObject

/** Where a track comes from. Used for playback routing and UI grouping. */
object TrackSource {
    const val YOUTUBE = "yt"
    const val SOUNDCLOUD = "sc"
    const val LOCAL = "local"
    const val SUBSONIC = "subsonic"
    const val VK = "vk"
    /** Deezer via the user's own account cookie (ARL) and internal API. */
    const val DEEZER = "deezer"
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val source: String = TrackSource.YOUTUBE,
    /** Direct audio URL for sources that provide one (VK). */
    val streamUrl: String = "",
    /** Absolute path to the audio file for imported local tracks. */
    val streamPath: String = "",
    val album: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("duration", durationSec)
        put("thumb", thumbnailUrl)
        if (source != TrackSource.YOUTUBE) put("source", source)
        if (streamUrl.isNotBlank()) put("stream", streamUrl)
        if (streamPath.isNotBlank()) put("path", streamPath)
        if (album.isNotBlank()) put("album", album)
    }

    companion object {
        fun fromJson(o: JSONObject): Track = Track(
            id = o.optString("id"),
            title = o.optString("title").ifBlank { "Без названия" },
            artist = o.optString("artist").ifBlank { "Неизвестный исполнитель" },
            durationSec = o.optLong("duration"),
            thumbnailUrl = o.optString("thumb"),
            source = o.optString("source", TrackSource.YOUTUBE).ifBlank { TrackSource.YOUTUBE },
            streamUrl = o.optString("stream", ""),
            streamPath = o.optString("path", ""),
            album = o.optString("album", ""),
        )

        fun listToJson(list: List<Track>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String?): List<Track> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { fromJson(it) } }
            } catch (t: Throwable) {
                emptyList()
            }
        }
    }
}

data class LocalPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track>,
    val createdAt: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("createdAt", createdAt)
        val arr = JSONArray()
        tracks.forEach { arr.put(it.toJson()) }
        put("tracks", arr)
    }

    companion object {
        fun fromJson(o: JSONObject): LocalPlaylist = LocalPlaylist(
            id = o.optString("id"),
            name = o.optString("name").ifBlank { "Плейлист" },
            tracks = Track.listFromJson(o.optJSONArray("tracks")?.toString()),
            createdAt = o.optLong("createdAt"),
        )

        fun listFromJson(raw: String?): List<LocalPlaylist> {
            if (raw.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { fromJson(it) } }
            } catch (t: Throwable) {
                emptyList()
            }
        }

        fun listToJson(list: List<LocalPlaylist>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }
    }
}

enum class PlaylistKind { ALBUM, PLAYLIST }

data class PlaylistCard(
    val url: String,
    val title: String,
    val author: String,
    val thumbnailUrl: String,
    val kind: PlaylistKind = PlaylistKind.PLAYLIST,
    val trackCount: Long = -1L,
)

data class ArtistCard(
    val name: String,
    val url: String,
    val thumbnailUrl: String,
    val description: String = "",
)

data class PlaylistDetail(
    val title: String,
    val author: String,
    val description: String,
    val thumbnailUrl: String,
    val tracks: List<Track>,
    val url: String = "",
    val kind: PlaylistKind = PlaylistKind.PLAYLIST,
)

sealed interface HomeSection {
    val title: String

    data class TopTracks(
        override val title: String,
        val subtitle: String?,
        val tracks: List<Track>,
        val query: String? = null,
    ) : HomeSection

    data class TrackShelf(
        override val title: String,
        val tracks: List<Track>,
        val query: String? = null,
    ) : HomeSection

    data class Cards(
        override val title: String,
        val subtitle: String?,
        val items: List<PlaylistCard>,
        val query: String? = null,
    ) : HomeSection
}

data class ArtistDetail(
    val name: String,
    val thumbnailUrl: String,
    val topTracks: List<Track>,
    val albums: List<PlaylistCard>,
    val playlists: List<PlaylistCard>,
)
