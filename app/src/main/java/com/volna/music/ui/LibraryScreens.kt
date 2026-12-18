package com.volna.music.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.LocalImportResult
import com.volna.music.data.PlaylistCard
import com.volna.music.data.PlaylistKind
import com.volna.music.data.SubsonicAlbum
import com.volna.music.data.Track
import com.volna.music.data.deleteLocalTrackFiles
import com.volna.music.data.humanizeError
import com.volna.music.data.importLocalTracks
import com.volna.music.data.runCatchingCancellable
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.io.IOException

// ---------------------------------------------------------------- local track import

class LocalImportLauncher(val importing: Boolean, val launch: () -> Unit)

/**
 * System file picker + background copy of the selected audio files into the app
 * (see [importLocalTracks]). Works without any runtime permission.
 */
@Composable
fun rememberLocalImportLauncher(onFinished: (LocalImportResult) -> Unit): LocalImportLauncher {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = AppGraph.settings
    var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = importLocalTracks(context, uris)
            if (result.added.isNotEmpty()) settings.addLocalTracks(result.added)
            importing = false
            onFinished(result)
        }
    }
    return LocalImportLauncher(
        importing = importing,
        launch = {
            if (!importing) {
                runCatching { picker.launch(arrayOf("audio/*")) }
                    .onFailure {
                        Toast.makeText(context, "Не удалось открыть выбор файлов", Toast.LENGTH_SHORT).show()
                    }
            }
        },
    )
}

internal fun importResultMessage(result: LocalImportResult): String = when {
    result.added.isEmpty() -> "Не удалось добавить файлы: неподдерживаемый формат или нет доступа"
    result.failed > 0 -> "Добавлено треков: ${result.added.size}, не удалось: ${result.failed}"
    result.added.size == 1 -> "Добавлен трек: ${result.added.first().title}"
    else -> "Добавлено треков: ${result.added.size}"
}

// ---------------------------------------------------------------- own Subsonic server

private data class ServerLibraryData(
    val albums: List<SubsonicAlbum> = emptyList(),
    val tracks: List<Track> = emptyList(),
)

@Composable
fun ServerLibraryScreen(
    onBack: () -> Unit,
    onOpenAlbum: (SubsonicAlbum) -> Unit,
    onOpenSources: () -> Unit,
) {
    val settings = AppGraph.settings
    val cfg by settings.subsonicFlow.collectAsState()
    val player: PlayerViewModel = viewModel()
    var reload by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf<LoadState<ServerLibraryData>>(LoadState.Loading) }

    LaunchedEffect(cfg, reload) {
        if (!cfg.isConfigured) return@LaunchedEffect
        state = LoadState.Loading
        state = runCatchingCancellable {
            supervisorScope {
                val albumsDeferred = async(Dispatchers.IO) {
                    runCatchingCancellable { AppGraph.external.subsonicAlbums(cfg, 20) }
                }
                val tracksDeferred = async(Dispatchers.IO) {
                    runCatchingCancellable { AppGraph.external.subsonicRandom(cfg, 60) }
                }
                val albums = albumsDeferred.await()
                val tracks = tracksDeferred.await()
                if (albums.isFailure && tracks.isFailure) {
                    throw albums.exceptionOrNull() ?: tracks.exceptionOrNull()
                        ?: IOException("Нет связи с сервером")
                }
                ServerLibraryData(
                    albums = albums.getOrDefault(emptyList()),
                    tracks = tracks.getOrDefault(emptyList()),
                )
            }
        }.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Мой сервер",
            onBack = onBack,
            actions = {
                if (cfg.isConfigured) {
                    GlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Обновить",
                        onClick = { reload++ },
                        size = 40.dp,
                        iconSize = 21.dp,
                    )
                }
            },
        )
        if (!cfg.isConfigured) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(
                        icon = Icons.Rounded.Dns,
                        title = "Сервер не подключён",
                        message = "Подключите свой Subsonic-совместимый сервер (Navidrome, Airsonic, Gonic), чтобы слушать собственную фонотеку.",
                    )
                    PillButton(text = "Настроить сервер", onClick = onOpenSources)
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else {
            when (val s = state) {
                LoadState.Loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
                }

                is LoadState.Error -> ErrorView(message = s.message, onRetry = { reload++ })

                is LoadState.Success -> {
                    val data = s.data
                    if (data.albums.isEmpty() && data.tracks.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            EmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "Библиотека пуста",
                                message = "Сервер доступен, но не вернул ни альбомов, ни треков.",
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            if (data.albums.isNotEmpty()) {
                                item(key = "albums_header") {
                                    SectionHeader(title = "Новинки", subtitle = "Альбомы из вашей фонотеки")
                                }
                                item(key = "albums_row") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        itemsIndexed(data.albums, key = { i, a -> "srv_album_${a.id}_$i" }) { _, album ->
                                            PlaylistGridCard(
                                                card = PlaylistCard(
                                                    url = album.id,
                                                    title = album.name,
                                                    author = album.artist,
                                                    thumbnailUrl = album.coverUrl,
                                                    kind = PlaylistKind.ALBUM,
                                                    trackCount = album.songCount.toLong(),
                                                ),
                                                onClick = { onOpenAlbum(album) },
                                                coverSize = 140.dp,
                                            )
                                        }
                                    }
                                }
                            }
                            if (data.tracks.isNotEmpty()) {
                                item(key = "tracks_header") {
                                    SectionHeader(title = "Случайные треки", subtitle = "Перемешано из вашей библиотеки")
                                }
                                itemsIndexed(data.tracks, key = { i, t -> "srv_track_${i}_${t.id}" }) { index, track ->
                                    TrackRow(
                                        track = track,
                                        onClick = { player.playTracks(data.tracks, index) },
                                        isCurrent = player.currentTrack?.id == track.id,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ServerAlbumScreen(screen: Screen.ServerAlbum, onBack: () -> Unit) {
    val settings = AppGraph.settings
    val cfg by settings.subsonicFlow.collectAsState()
    var reload by remember(screen.id) { mutableStateOf(0) }
    var state by remember(screen.id) { mutableStateOf<LoadState<List<Track>>>(LoadState.Loading) }

    LaunchedEffect(screen.id, cfg, reload) {
        state = LoadState.Loading
        state = runCatchingCancellable {
            if (!cfg.isConfigured) throw IOException("Сервер не настроен")
            AppGraph.external.subsonicAlbum(cfg, screen.id)
        }.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    when (val s = state) {
        LoadState.Loading -> DetailLoading(title = screen.title.ifBlank { "Альбом" }, onBack = onBack)

        is LoadState.Error -> Column(Modifier.fillMaxSize()) {
            TopBar(title = screen.title.ifBlank { "Альбом" }, onBack = onBack)
            ErrorView(message = s.message, onRetry = { reload++ })
        }

        is LoadState.Success -> PlaylistContent(
            title = screen.title.ifBlank { "Альбом" },
            author = screen.artist,
            description = "",
            thumbnailUrl = screen.coverUrl,
            meta = if (s.data.isNotEmpty()) tracksCountLabel(s.data.size) else null,
            tracks = s.data,
            onBack = onBack,
            emptyTitle = "В альбоме нет треков",
            emptyMessage = "Сервер не вернул треки для этого альбома.",
        )
    }
}

// ---------------------------------------------------------------- local files ("мои треки")

@Composable
fun LocalFilesScreen(onBack: () -> Unit) {
    val settings = AppGraph.settings
    val tracks by settings.localTracks.collectAsState()
    val player: PlayerViewModel = viewModel()
    val context = LocalContext.current
    val importer = rememberLocalImportLauncher { result ->
        Toast.makeText(context, importResultMessage(result), Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Мои треки",
            onBack = onBack,
            actions = {
                GlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Добавить треки",
                    onClick = { importer.launch() },
                    enabled = !importer.importing,
                    size = 40.dp,
                    iconSize = 22.dp,
                    tint = if (importer.importing) Palette.TextSecondary else Palette.Yellow,
                )
            },
        )
        if (importer.importing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(16.dp),
                        fillAlpha = 0.40f,
                        borderAlpha = 0.26f,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text("Копируем файлы и читаем метаданные…", color = Palette.TextSecondary, fontSize = 13.sp)
            }
        }
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "Здесь появятся ваши треки",
                        message = "Нажмите «Добавить треки» и выберите аудиофайлы (MP3, M4A, FLAC, OGG…). Файлы копируются в приложение и играют без интернета.",
                    )
                    PillButton(
                        text = if (importer.importing) "Загружаем…" else "Добавить треки",
                        onClick = { importer.launch() },
                        icon = Icons.Rounded.UploadFile,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                item(key = "local_actions") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PillButton(
                                text = "Слушать все",
                                onClick = { player.playTracks(tracks, 0) },
                                icon = Icons.Rounded.PlayArrow,
                                modifier = Modifier.weight(1f),
                            )
                            PillButton(
                                text = if (importer.importing) "Загрузка…" else "Добавить",
                                onClick = { importer.launch() },
                                icon = Icons.Rounded.Add,
                                filled = false,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${tracksCountLabel(tracks.size)} · файлы хранятся в приложении",
                            color = Palette.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
                itemsIndexed(tracks, key = { i, t -> "local_${i}_${t.id}" }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { player.playTracks(tracks, index) },
                        isCurrent = player.currentTrack?.id == track.id,
                        onRemove = {
                            settings.removeLocalTrack(track.id)
                            deleteLocalTrackFiles(context, track)
                            Toast.makeText(context, "Трек удалён из моих треков", Toast.LENGTH_SHORT).show()
                        },
                        removeLabel = "Удалить из моих треков",
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- VK music library

@Composable
fun VkLibraryScreen(onBack: () -> Unit, onOpenSources: () -> Unit) {
    val settings = AppGraph.settings
    val token by settings.vkTokenFlow.collectAsState()
    val player: PlayerViewModel = viewModel()
    var reload by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf<LoadState<List<Track>>>(LoadState.Loading) }

    LaunchedEffect(token, reload) {
        if (token.isBlank()) return@LaunchedEffect
        state = LoadState.Loading
        state = runCatchingCancellable { AppGraph.external.vkLoad(token, "", 60) }.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Моя музыка VK",
            onBack = onBack,
            actions = {
                if (token.isNotBlank()) {
                    GlassIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Обновить",
                        onClick = { reload++ },
                        size = 40.dp,
                        iconSize = 21.dp,
                    )
                }
            },
        )
        if (token.isBlank()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyState(
                        icon = Icons.Rounded.LibraryMusic,
                        title = "VK не подключён",
                        message = "Укажите access token в разделе «Источники», чтобы слушать свою музыку VK.",
                    )
                    PillButton(text = "Настроить VK", onClick = onOpenSources)
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else {
            when (val s = state) {
                LoadState.Loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
                }

                is LoadState.Error -> ErrorView(message = s.message, onRetry = { reload++ })

                is LoadState.Success -> {
                    if (s.data.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                EmptyState(
                                    icon = Icons.Rounded.LibraryMusic,
                                    title = "Треков не найдено",
                                    message = "VK не вернул доступных треков. Проверьте, что у токена есть права audio, или попробуйте другой токен.",
                                )
                                PillButton(text = "Настроить VK", onClick = onOpenSources)
                                Spacer(Modifier.height(24.dp))
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentPadding = PaddingValues(bottom = 16.dp),
                        ) {
                            item(key = "vk_header") {
                                Text(
                                    text = "${tracksCountLabel(s.data.size)} · ваша фонотека VK",
                                    color = Palette.TextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            itemsIndexed(s.data, key = { i, t -> "vk_${i}_${t.id}" }) { index, track ->
                                TrackRow(
                                    track = track,
                                    onClick = { player.playTracks(s.data, index) },
                                    isCurrent = player.currentTrack?.id == track.id,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
