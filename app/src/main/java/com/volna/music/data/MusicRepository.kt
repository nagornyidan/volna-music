package com.volna.music.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory as Filters
import org.schabi.newpipe.extractor.services.soundcloud.linkHandler.SoundcloudSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.security.MessageDigest

data class ResolvedAudio(val url: String, val bitrate: Int, val durationSec: Long)

data class TestResult(val ok: Boolean, val message: String)

/**
 * Everything that talks to YouTube Music goes through here. Metadata is extracted
 * with NewPipeExtractor; all network calls use the shared OkHttp client, which
 * respects the proxy configuration.
 */
class MusicRepository(private val client: OkHttpClient) {

    private val service: StreamingService
        get() = ServiceList.YouTube

    // ------------------------------------------------------------------ search

    private fun searchItems(query: String, filter: String, limit: Int): List<InfoItem> {
        val handler = service.searchQHFactory.fromQuery(query, listOf(filter), "")
        val info = SearchInfo.getInfo(service, handler)
        val result = info.relatedItems.toMutableList()
        var page: Page? = info.nextPage
        var guard = 0
        while (page != null && result.size < limit && guard < 3) {
            val more = SearchInfo.getMoreItems(service, handler, page)
            result.addAll(more.items)
            page = more.nextPage
            guard++
        }
        return result.take(limit)
    }

    suspend fun searchTracks(query: String, limit: Int = 30): List<Track> = withContext(Dispatchers.IO) {
        searchItems(query, Filters.MUSIC_SONGS, limit)
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { toTrack(it) }
            .distinctBy { it.id }
    }

    suspend fun searchAlbums(query: String, limit: Int = 14): List<PlaylistCard> = withContext(Dispatchers.IO) {
        searchItems(query, Filters.MUSIC_ALBUMS, limit)
            .filterIsInstance<PlaylistInfoItem>()
            .map { toCard(it, PlaylistKind.ALBUM) }
    }

    suspend fun searchPlaylists(query: String, limit: Int = 14): List<PlaylistCard> = withContext(Dispatchers.IO) {
        searchItems(query, Filters.MUSIC_PLAYLISTS, limit)
            .filterIsInstance<PlaylistInfoItem>()
            .map { toCard(it, PlaylistKind.PLAYLIST) }
    }

    suspend fun searchArtists(query: String, limit: Int = 14): List<ArtistCard> = withContext(Dispatchers.IO) {
        searchItems(query, Filters.MUSIC_ARTISTS, limit)
            .filterIsInstance<ChannelInfoItem>()
            .map {
                ArtistCard(
                    name = it.name.orEmpty().ifBlank { "Исполнитель" },
                    url = it.url.orEmpty(),
                    thumbnailUrl = thumbUrl(it.thumbnails),
                    description = it.description.orEmpty(),
                )
            }
    }

    // ------------------------------------------------------------------ playlists / albums

    suspend fun getPlaylist(url: String, fallbackTitle: String = "", fallbackAuthor: String = "", limit: Int = 300): PlaylistDetail =
        withContext(Dispatchers.IO) {
            val info = PlaylistInfo.getInfo(service, url)
            val items = info.relatedItems.toMutableList()
            var page: Page? = info.nextPage
            var guard = 0
            while (page != null && items.size < limit && guard < 6) {
                val more = PlaylistInfo.getMoreItems(service, url, page)
                items.addAll(more.items)
                page = more.nextPage
                guard++
            }
            val tracks = items.filterIsInstance<StreamInfoItem>().mapNotNull { toTrack(it) }.distinctBy { it.id }
            PlaylistDetail(
                title = info.name.orEmpty().ifBlank { fallbackTitle.ifBlank { "Плейлист" } },
                author = info.uploaderName.orEmpty().ifBlank { fallbackAuthor.ifBlank { "YouTube Music" } },
                description = info.description?.content()?.trim().orEmpty(),
                thumbnailUrl = thumbUrl(info.thumbnails),
                tracks = tracks,
                url = url,
                kind = if (url.contains("OLAK5")) PlaylistKind.ALBUM else PlaylistKind.PLAYLIST,
            )
        }

    // ------------------------------------------------------------------ artist

    suspend fun getArtist(name: String, thumbnailUrl: String): ArtistDetail = supervisorScope {
        val tracksDeferred = async(Dispatchers.IO) { searchTracks(name, 10) }
        val albumsDeferred = async(Dispatchers.IO) { searchAlbums(name, 12) }
        val playlistsDeferred = async(Dispatchers.IO) { searchPlaylists(name, 12) }
        // supervisorScope keeps the other searches alive if one of them fails.
        val tracksResult = runCatchingCancellable { tracksDeferred.await() }
        val albumsResult = runCatchingCancellable { albumsDeferred.await() }
        val playlistsResult = runCatchingCancellable { playlistsDeferred.await() }
        val all = listOf(tracksResult, albumsResult, playlistsResult)
        if (all.all { it.isFailure }) {
            throw all.firstNotNullOfOrNull { it.exceptionOrNull() } ?: IOException("Не удалось загрузить исполнителя")
        }
        ArtistDetail(
            name = name,
            thumbnailUrl = thumbnailUrl,
            topTracks = tracksResult.getOrDefault(emptyList()),
            albums = albumsResult.getOrDefault(emptyList()),
            playlists = playlistsResult.getOrDefault(emptyList()),
        )
    }

    // ------------------------------------------------------------------ home

    suspend fun getHome(): List<HomeSection> = supervisorScope {
        val queryPopular = "популярные песни 2026"
        val queryForYou = "лучшие песни всех времен"
        val queryRock = "русский рок хиты"
        val queryHipHop = "хип хоп хиты"
        val queryWorkout = "музыка для тренировки"
        val queryElectronic = "электронная музыка хиты"
        // Song shelves are filtered by duration below so hour-long mixes do not
        // take the place of actual songs; fetch a little more than we show.
        val popular = async(Dispatchers.IO) { searchTracks(queryPopular, 24) }
        val releases = async(Dispatchers.IO) { searchAlbums("новинки музыки 2026", 14) }
        val forYou = async(Dispatchers.IO) { searchTracks(queryForYou, 26) }
        val charts = async(Dispatchers.IO) { searchPlaylists("топ чарты музыка", 14) }
        val rock = async(Dispatchers.IO) { searchTracks(queryRock, 26) }
        val hiphop = async(Dispatchers.IO) { searchTracks(queryHipHop, 26) }
        val workout = async(Dispatchers.IO) { searchTracks(queryWorkout, 26) }
        val electronic = async(Dispatchers.IO) { searchTracks(queryElectronic, 26) }
        val fresh = async(Dispatchers.IO) { searchAlbums("новые альбомы 2026", 14) }
        val popularResult = runCatchingCancellable { popular.await() }
        val releasesResult = runCatchingCancellable { releases.await() }
        val forYouResult = runCatchingCancellable { forYou.await() }
        val chartsResult = runCatchingCancellable { charts.await() }
        val rockResult = runCatchingCancellable { rock.await() }
        val hiphopResult = runCatchingCancellable { hiphop.await() }
        val workoutResult = runCatchingCancellable { workout.await() }
        val electronicResult = runCatchingCancellable { electronic.await() }
        val freshResult = runCatchingCancellable { fresh.await() }
        val all: List<Result<*>> = listOf(
            popularResult, releasesResult, forYouResult, chartsResult, rockResult,
            hiphopResult, workoutResult, electronicResult, freshResult,
        )
        if (all.all { it.isFailure }) {
            throw all.firstNotNullOfOrNull { it.exceptionOrNull() } ?: IOException("Нет соединения с YouTube Music")
        }
        val sections = mutableListOf<HomeSection>()
        popularResult.getOrNull()?.let { songLike(it, 8) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TopTracks("Популярное сейчас", "Треки, которые слушают чаще всего", it, queryPopular)
        }
        releasesResult.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.Cards("Новые релизы", "Свежие альбомы и синглы", it)
        }
        forYouResult.getOrNull()?.let { songLike(it, 14) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TrackShelf("Для вас", it, queryForYou)
        }
        chartsResult.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.Cards("Чарты и подборки", "Плейлисты, которые стоит послушать", it)
        }
        rockResult.getOrNull()?.let { songLike(it, 14) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TrackShelf("Русский рок", it, queryRock)
        }
        hiphopResult.getOrNull()?.let { songLike(it, 14) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TrackShelf("Хип-хоп", it, queryHipHop)
        }
        workoutResult.getOrNull()?.let { songLike(it, 14) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TrackShelf("Для тренировки", it, queryWorkout)
        }
        electronicResult.getOrNull()?.let { songLike(it, 14) }?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.TrackShelf("Электроника", it, queryElectronic)
        }
        freshResult.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
            sections += HomeSection.Cards("Новые альбомы", null, it)
        }
        sections
    }

    /** Keeps regular-length songs: skips mixes, podcasts and very short clips. */
    private fun songLike(tracks: List<Track>, limit: Int): List<Track> =
        tracks.filter { it.durationSec in 30..900 }.distinctBy { it.id }.take(limit)

    // ------------------------------------------------------------------ SoundCloud

    private val soundCloudService: StreamingService
        get() = ServiceList.SoundCloud

    suspend fun searchSoundCloud(query: String, limit: Int = 30): List<Track> = withContext(Dispatchers.IO) {
        val handler = soundCloudService.searchQHFactory.fromQuery(
            query,
            listOf(SoundcloudSearchQueryHandlerFactory.TRACKS),
            "",
        )
        val info = SearchInfo.getInfo(soundCloudService, handler)
        val items = info.relatedItems.toMutableList()
        var page: Page? = info.nextPage
        var guard = 0
        while (page != null && items.size < limit && guard < 3) {
            val more = SearchInfo.getMoreItems(soundCloudService, handler, page)
            items.addAll(more.items)
            page = more.nextPage
            guard++
        }
        items.filterIsInstance<StreamInfoItem>()
            .mapNotNull { toSoundCloudTrack(it) }
            .distinctBy { it.id }
            .take(limit)
    }

    data class ResolvedStream(val url: String, val isHls: Boolean)

    /**
     * Extracts a playable stream for a SoundCloud track page. SoundCloud now
     * serves free tracks as HLS (AAC) only, so the caller must play an HLS
     * stream with the HLS media source; a progressive MP3 fallback is kept
     * for older/other tracks.
     */
    suspend fun resolveSoundCloudStream(pageUrl: String): ResolvedStream = withContext(Dispatchers.IO) {
        if (pageUrl.isBlank()) throw IOException("Некорректная ссылка SoundCloud")
        val info = try {
            StreamInfo.getInfo(soundCloudService, pageUrl)
        } catch (t: org.schabi.newpipe.extractor.exceptions.SoundCloudGoPlusContentException) {
            throw IOException("SoundCloud: этот трек доступен только подписчикам Go+")
        } catch (t: org.schabi.newpipe.extractor.exceptions.ExtractionException) {
            throw IOException("SoundCloud: не удалось получить трек (${t.message ?: "ошибка"})")
        }
        val audio = info.audioStreams.filter { it.content.isNotBlank() }
        if (audio.isEmpty()) throw IOException("SoundCloud не отдал аудиопоток для этого трека")
        val chosen = audio
            .sortedWith(
                compareByDescending<AudioStream> { it.deliveryMethod != DeliveryMethod.HLS }
                    .thenByDescending { it.averageBitrate }
            )
            .first()
        val isHls = chosen.deliveryMethod == DeliveryMethod.HLS ||
            chosen.content.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        ResolvedStream(chosen.content, isHls)
    }

    suspend fun resolveSoundCloud(pageUrl: String): String = resolveSoundCloudStream(pageUrl).url

    private fun toSoundCloudTrack(item: StreamInfoItem): Track? {
        val url = item.url.orEmpty().trim()
        if (url.isBlank()) return null
        return Track(
            id = "sc_${shortHash(url)}",
            title = item.name.orEmpty().trim().ifBlank { "Без названия" },
            artist = item.uploaderName.orEmpty().trim().ifBlank { "SoundCloud" },
            durationSec = item.duration.coerceAtLeast(0),
            thumbnailUrl = thumbUrl(item.thumbnails),
            source = TrackSource.SOUNDCLOUD,
            streamUrl = url,
        )
    }

    private fun shortHash(input: String): String =
        MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }

    // ------------------------------------------------------------------ audio streams

    suspend fun resolveAudio(trackId: String, highQuality: Boolean): ResolvedAudio = withContext(Dispatchers.IO) {
        val info = StreamInfo.getInfo(service, "https://music.youtube.com/watch?v=$trackId")
        val audio = pickAudio(info.audioStreams, highQuality)
        if (audio != null) {
            return@withContext ResolvedAudio(audio.content, audio.averageBitrate, info.duration)
        }
        // Fallback: a video stream that already contains audio.
        val video = info.videoStreams
            .filter { it.format == MediaFormat.MPEG_4 || it.format == MediaFormat.WEBM }
            .minByOrNull { it.bitrate }
        if (video != null) {
            return@withContext ResolvedAudio(video.content, video.bitrate, info.duration)
        }
        throw IOException("Нет доступного аудиопотока для этого трека")
    }

    private fun pickAudio(streams: List<AudioStream>, highQuality: Boolean): AudioStream? {
        if (streams.isEmpty()) return null
        val original = streams.filter { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL }
        val pool = original.ifEmpty { streams }
        val m4a = pool.filter { it.format == MediaFormat.M4A }.sortedBy { it.averageBitrate }
        if (m4a.isNotEmpty()) {
            return if (highQuality) m4a.last() else (m4a.firstOrNull { it.averageBitrate >= 96 } ?: m4a.first())
        }
        val opus = pool.filter { it.format == MediaFormat.WEBMA_OPUS || it.format == MediaFormat.OPUS }
            .sortedBy { it.averageBitrate }
        if (opus.isNotEmpty()) return if (highQuality) opus.last() else opus.first()
        val sorted = pool.sortedBy { it.averageBitrate }
        return if (highQuality) sorted.last() else sorted.first()
    }

    // ------------------------------------------------------------------ connection test

    suspend fun testConnection(): TestResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url("https://music.youtube.com/")
                .header("User-Agent", TEST_USER_AGENT)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code !in 300..399) {
                    val hint = when (response.code) {
                        407 -> "Прокси требует авторизацию: проверьте логин и пароль."
                        403, 429 -> "Прокси или YouTube отклонил запрос. Попробуйте другой прокси."
                        else -> "Сервер ответил кодом ${response.code}."
                    }
                    return@withContext TestResult(false, hint)
                }
            }
            val items = searchTracks("music", 2)
            val total = System.currentTimeMillis() - started
            if (items.isEmpty()) {
                TestResult(false, "Соединение есть, но поиск не вернул результатов")
            } else {
                TestResult(true, "Подключение работает · $total мс")
            }
        } catch (t: Throwable) {
            TestResult(false, humanizeError(t))
        }
    }

    // ------------------------------------------------------------------ mapping helpers

    private fun toTrack(item: StreamInfoItem): Track? {
        val id = videoIdFromUrl(item.url.orEmpty()) ?: return null
        if (id.isBlank()) return null
        return Track(
            id = id,
            title = item.name.orEmpty().trim().ifBlank { "Без названия" },
            artist = item.uploaderName.orEmpty().trim().ifBlank { "Неизвестный исполнитель" },
            durationSec = item.duration.coerceAtLeast(0),
            thumbnailUrl = thumbUrl(item.thumbnails),
        )
    }

    private fun toCard(item: PlaylistInfoItem, kind: PlaylistKind): PlaylistCard = PlaylistCard(
        url = item.url.orEmpty(),
        title = item.name.orEmpty().trim().ifBlank { if (kind == PlaylistKind.ALBUM) "Альбом" else "Плейлист" },
        author = item.uploaderName.orEmpty().trim().ifBlank { "YouTube Music" },
        thumbnailUrl = thumbUrl(item.thumbnails),
        kind = if (kind == PlaylistKind.ALBUM || item.url.orEmpty().contains("OLAK5")) PlaylistKind.ALBUM else PlaylistKind.PLAYLIST,
        trackCount = item.streamCount,
    )

    private fun thumbUrl(thumbs: List<Image>?): String {
        if (thumbs.isNullOrEmpty()) return ""
        var best: Image? = null
        var bestScore = -1
        for (img in thumbs) {
            val width = if (img.width > 0) img.width else 1
            val height = if (img.height > 0) img.height else 1
            val score = width * height
            if (score > bestScore) {
                bestScore = score
                best = img
            }
        }
        return best?.url ?: thumbs.first().url.orEmpty()
    }

    private fun videoIdFromUrl(url: String): String? {
        if (url.isBlank()) return null
        return Regex("[?&]v=([^&#]+)").find(url)?.groupValues?.getOrNull(1)
    }

    companion object {
        const val TEST_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}
