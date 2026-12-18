package com.volna.music.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.volna.music.data.AppGraph
import com.volna.music.data.ArtistCard
import com.volna.music.data.HomeSection
import com.volna.music.data.PlaylistCard
import com.volna.music.data.Track
import com.volna.music.data.humanizeError
import com.volna.music.data.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.IOException

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Collection : Screen
    data class RemotePlaylist(
        val url: String,
        val title: String,
        val author: String,
        val thumbnailUrl: String,
    ) : Screen

    /** Local playlist; use id "liked" for "Мне нравится". */
    data class LocalPlaylistScreen(val id: String) : Screen
    data class Artist(val name: String, val thumbnailUrl: String) : Screen
    data class Category(val key: String, val title: String) : Screen
    data class Mix(val title: String, val subtitle: String, val query: String) : Screen
    data object Sources : Screen
    data object ServerLibrary : Screen
    data class ServerAlbum(
        val id: String,
        val title: String,
        val artist: String,
        val coverUrl: String,
    ) : Screen
    data object LocalFiles : Screen
    data object VkLibrary : Screen
    data object Settings : Screen
}

enum class SearchFilter(val label: String) {
    TRACKS("Треки"),
    ALBUMS("Альбомы"),
    PLAYLISTS("Плейлисты"),
    ARTISTS("Исполнители"),
}

/** Music sources available in the search tab. */
object SearchSources {
    const val YOUTUBE = "yt"
    const val DEEZER = "deezer"
    const val SERVER = "subsonic"
    const val LOCAL = "local"
    const val SOUNDCLOUD = "soundcloud"
    const val VK = "vk"

    data class Item(val key: String, val label: String, val note: String)

    val all = listOf(
        Item(YOUTUBE, "YouTube Music", "Каталог YouTube Music"),
        Item(DEEZER, "Deezer", "Свой аккаунт Deezer · полные треки по ARL"),
        Item(SERVER, "Мой сервер", "Ваша фонотека на Subsonic-сервере"),
        Item(LOCAL, "Мои треки", "Аудиофайлы, загруженные в приложение"),
        Item(SOUNDCLOUD, "SoundCloud", "Публичные треки SoundCloud · треки Go+ недоступны"),
        Item(VK, "VK", "Музыка VK · нужен access token"),
    )

    fun label(key: String): String = all.firstOrNull { it.key == key }?.label ?: key
    fun note(key: String): String = all.firstOrNull { it.key == key }?.note.orEmpty()
}

sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
}

data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val albums: List<PlaylistCard> = emptyList(),
    val playlists: List<PlaylistCard> = emptyList(),
    val artists: List<ArtistCard> = emptyList(),
)

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Success(val results: SearchResults) : SearchState
    data class Error(val message: String, val needsConfig: Boolean = false) : SearchState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = AppGraph.repository
    private val external = AppGraph.external
    private val settings = AppGraph.settings

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    var playerOpen by mutableStateOf(false)
        private set

    // ---- home
    var homeState by mutableStateOf<LoadState<List<HomeSection>>>(LoadState.Loading)
        private set
    private var homeLoaded = false
    private var homeLoading = false

    // ---- search
    var query by mutableStateOf("")
        private set
    var filter by mutableStateOf(SearchFilter.TRACKS)
        private set
    var searchSource by mutableStateOf(SearchSources.YOUTUBE)
        private set
    var searchState by mutableStateOf<SearchState>(SearchState.Idle)
        private set
    private var searchJob: Job? = null

    fun loadHome(force: Boolean = false) {
        if (homeLoading) return
        if (!force && homeLoaded) return
        homeLoading = true
        homeState = LoadState.Loading
        viewModelScope.launch {
            try {
                val data = repo.getHome()
                homeState = LoadState.Success(data)
                homeLoaded = true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                homeState = LoadState.Error(humanizeError(t))
            } finally {
                homeLoading = false
            }
        }
    }

    fun updateQuery(value: String) {
        query = value
    }

    fun clearSearch() {
        searchJob?.cancel()
        query = ""
        searchState = SearchState.Idle
    }

    fun selectFilter(value: SearchFilter) {
        filter = value
    }

    fun searchChip(value: String) {
        query = value
        submitSearch()
    }

    fun selectSource(key: String) {
        if (searchSource == key) return
        searchSource = key
        val q = query.trim()
        if (q.isEmpty()) {
            searchJob?.cancel()
            if (key == SearchSources.LOCAL) showLocalTracks("") else searchState = SearchState.Idle
        } else {
            submitSearch()
        }
    }

    fun submitSearch() {
        val q = query.trim()
        val source = searchSource
        if (q.isEmpty() && source != SearchSources.LOCAL) return
        if (source == SearchSources.LOCAL) {
            showLocalTracks(q)
            return
        }
        settings.addRecentSearch(q)
        searchJob?.cancel()
        searchState = SearchState.Loading
        if (source == SearchSources.YOUTUBE) {
            submitYoutubeSearch(q)
            return
        }
        searchJob = viewModelScope.launch {
            val result = runCatchingCancellable { searchExternalSource(source, q) }
            searchState = result.fold(
                onSuccess = { tracks ->
                    if (tracks.isEmpty()) {
                        SearchState.Error("Ничего не найдено. Попробуйте изменить запрос.")
                    } else {
                        SearchState.Success(SearchResults(tracks = tracks))
                    }
                },
                onFailure = { t ->
                    if (t is NotConfiguredException) {
                        SearchState.Error(t.message.orEmpty(), needsConfig = true)
                    } else {
                        SearchState.Error(humanizeError(t))
                    }
                },
            )
        }
    }

    private fun submitYoutubeSearch(q: String) {
        searchJob = viewModelScope.launch {
            val (tracksResult, albumsResult, playlistsResult, artistsResult) = coroutineScope {
                val tracksD = async(Dispatchers.IO) { runCatchingCancellable { repo.searchTracks(q, 30) } }
                val albumsD = async(Dispatchers.IO) { runCatchingCancellable { repo.searchAlbums(q, 20) } }
                val playlistsD = async(Dispatchers.IO) { runCatchingCancellable { repo.searchPlaylists(q, 20) } }
                val artistsD = async(Dispatchers.IO) { runCatchingCancellable { repo.searchArtists(q, 12) } }
                SearchQuartet(tracksD.await(), albumsD.await(), playlistsD.await(), artistsD.await())
            }
            val all: List<Result<*>> = listOf(tracksResult, albumsResult, playlistsResult, artistsResult)
            if (all.all { it.isFailure }) {
                searchState = SearchState.Error(
                    humanizeError(all.firstNotNullOfOrNull { it.exceptionOrNull() } ?: Exception())
                )
                return@launch
            }
            val data = SearchResults(
                tracks = tracksResult.getOrDefault(emptyList()),
                albums = albumsResult.getOrDefault(emptyList()),
                playlists = playlistsResult.getOrDefault(emptyList()),
                artists = artistsResult.getOrDefault(emptyList()),
            )
            searchState = if (data.tracks.isEmpty() && data.albums.isEmpty() && data.playlists.isEmpty() && data.artists.isEmpty()) {
                SearchState.Error("Ничего не найдено. Попробуйте изменить запрос.")
            } else {
                SearchState.Success(data)
            }
        }
    }

    private suspend fun searchExternalSource(source: String, q: String): List<Track> = when (source) {
        SearchSources.SERVER -> {
            val cfg = settings.subsonicConfig
            if (!cfg.isConfigured) {
                throw NotConfiguredException("Сервер не настроен. Укажите адрес, логин и пароль в разделе «Источники».")
            }
            external.subsonicSearch(cfg, q, 40)
        }
        SearchSources.SOUNDCLOUD -> repo.searchSoundCloud(q, 30)
        SearchSources.DEEZER -> {
            val arl = settings.deezerArl
            if (arl.isBlank()) {
                throw NotConfiguredException("Deezer не настроен. Укажите ARL в разделе «Источники».")
            }
            external.deezerSearch(arl, q, 40)
        }
        SearchSources.VK -> {
            val token = settings.vkToken
            if (token.isBlank()) {
                throw NotConfiguredException("VK не настроен. Укажите access token в разделе «Источники».")
            }
            external.vkLoad(token, q, 40)
        }
        else -> throw IOException("Неизвестный источник")
    }

    private fun showLocalTracks(q: String) {
        searchJob?.cancel()
        val all = settings.localTracks.value
        if (all.isEmpty()) {
            searchState = SearchState.Error(
                "У вас пока нет своих треков. Добавьте аудиофайлы с устройства в разделе «Источники».",
                needsConfig = true,
            )
            return
        }
        val filtered = if (q.isBlank()) {
            all
        } else {
            val tokens = q.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
            all.filter { t ->
                val hay = "${t.title} ${t.artist} ${t.album}".lowercase()
                tokens.all { it in hay }
            }
        }
        searchState = if (filtered.isEmpty()) {
            SearchState.Error("Среди ваших треков ничего не найдено. Попробуйте изменить запрос.")
        } else {
            SearchState.Success(SearchResults(tracks = filtered))
        }
    }

    private class NotConfiguredException(message: String) : Exception(message)

    private data class SearchQuartet<T1, T2, T3, T4>(
        val first: T1,
        val second: T2,
        val third: T3,
        val fourth: T4,
    )

    // ---- navigation

    fun navigate(screen: Screen) {
        if (stack.lastOrNull() == screen) return
        if (stack.size > 40) stack.removeAt(1)
        stack.add(screen)
    }

    fun openPlayer() {
        playerOpen = true
    }

    fun closePlayer() {
        playerOpen = false
    }

    fun selectTab(tab: Screen) {
        if (stack.size == 1 && stack[0] == tab) return
        stack.clear()
        stack.add(tab)
        if (tab == Screen.Home) loadHome()
    }

    fun back(): Boolean = when {
        playerOpen -> {
            playerOpen = false
            true
        }
        stack.size > 1 -> {
            stack.removeAt(stack.lastIndex)
            true
        }
        else -> false
    }
}
