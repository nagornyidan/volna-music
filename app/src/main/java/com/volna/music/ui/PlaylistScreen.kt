package com.volna.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.PlaylistDetail
import com.volna.music.data.Track
import com.volna.music.data.humanizeError
import com.volna.music.data.runCatchingCancellable
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

// ---------------------------------------------------------------- remote playlist / album

@Composable
fun RemotePlaylistScreen(screen: Screen.RemotePlaylist, onBack: () -> Unit) {
    var reloadKey by remember(screen.url) { mutableStateOf(0) }
    var state by remember(screen.url) {
        mutableStateOf<LoadState<PlaylistDetail>>(LoadState.Loading)
    }

    LaunchedEffect(screen.url, reloadKey) {
        state = LoadState.Loading
        val result = runCatchingCancellable {
            AppGraph.repository.getPlaylist(
                url = screen.url,
                fallbackTitle = screen.title,
                fallbackAuthor = screen.author,
            )
        }
        state = result.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    when (val current = state) {
        LoadState.Loading -> DetailLoading(
            title = screen.title.ifBlank { "Плейлист" },
            onBack = onBack,
        )

        is LoadState.Error -> Column(Modifier.fillMaxSize()) {
            TopBar(title = screen.title.ifBlank { "Плейлист" }, onBack = onBack)
            ErrorView(message = current.message, onRetry = { reloadKey++ })
        }

        is LoadState.Success -> {
            val detail = current.data
            PlaylistContent(
                title = detail.title.ifBlank { screen.title.ifBlank { "Плейлист" } },
                author = detail.author.ifBlank { screen.author }.ifBlank { "YouTube Music" },
                description = detail.description,
                thumbnailUrl = detail.thumbnailUrl.ifBlank { screen.thumbnailUrl },
                meta = if (detail.tracks.isNotEmpty()) tracksCountLabel(detail.tracks.size) else null,
                tracks = detail.tracks,
                onBack = onBack,
                emptyTitle = "В плейлисте пока нет треков",
                emptyMessage = "В этой подборке нет доступных для воспроизведения треков.",
            )
        }
    }
}

// ---------------------------------------------------------------- local liked / playlists

@Composable
fun LocalPlaylistScreen(id: String, onBack: () -> Unit) {
    val settings = AppGraph.settings
    val liked by settings.liked.collectAsState()
    val playlists by settings.playlists.collectAsState()
    val context = LocalContext.current

    val isLiked = id == "liked"
    val local = playlists.firstOrNull { it.id == id }
    val exists = isLiked || local != null
    val tracks = when {
        isLiked -> liked
        local != null -> local.tracks
        else -> emptyList()
    }
    val title = when {
        isLiked -> "Мне нравится"
        local != null -> local.name
        else -> "Плейлист не найден"
    }
    val author = if (isLiked) "Ваша коллекция" else "Вы"
    val description = when {
        isLiked -> "Все треки, которые вам понравились"
        local != null -> "Ваш личный плейлист"
        else -> ""
    }
    val emptyTitle = if (isLiked) "Пока пусто" else "В плейлисте пока нет треков"
    val emptyMessage = when {
        isLiked -> "Нажимайте на сердечко у треков, которые вам нравятся, и они появятся здесь."
        exists -> "Добавляйте треки через меню «⋮» в списках и на экране плеера."
        else -> "Возможно, плейлист был удалён."
    }
    val emptyIcon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.QueueMusic

    PlaylistContent(
        title = title,
        author = if (exists) author else "",
        description = description,
        thumbnailUrl = tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
        meta = if (tracks.isNotEmpty()) tracksCountLabel(tracks.size) else null,
        tracks = tracks,
        onBack = onBack,
        coverCorner = if (isLiked) 100.dp else 18.dp,
        emptyIcon = emptyIcon,
        emptyTitle = emptyTitle,
        emptyMessage = emptyMessage,
        onRemove = if (!isLiked && local != null) {
            { track: Track ->
                settings.removeFromPlaylist(id, track.id)
                Toast.makeText(context, "Трек убран из плейлиста", Toast.LENGTH_SHORT).show()
            }
        } else {
            null
        },
    )
}

// ---------------------------------------------------------------- shared playlist UI

@Composable
internal fun PlaylistContent(
    title: String,
    author: String,
    description: String,
    thumbnailUrl: String,
    meta: String?,
    tracks: List<Track>,
    onBack: () -> Unit,
    coverCorner: Dp = 18.dp,
    emptyIcon: ImageVector = Icons.Rounded.QueueMusic,
    emptyTitle: String = "Здесь пока нет треков",
    emptyMessage: String = "Добавьте треки в плейлист, чтобы они появились здесь.",
    onRemove: ((Track) -> Unit)? = null,
) {
    val player: PlayerViewModel = viewModel()
    val hasTracks = tracks.isNotEmpty()

    if (!hasTracks) {
        Column(Modifier.fillMaxSize()) {
            TopBar(title = "", onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                DetailHero(
                    title = title,
                    author = author,
                    description = description,
                    thumbnailUrl = thumbnailUrl,
                    meta = meta,
                    coverCorner = coverCorner,
                    onPlay = null,
                    onShuffle = null,
                )
                EmptyState(icon = emptyIcon, title = emptyTitle, message = emptyMessage)
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                DetailHero(
                    title = title,
                    author = author,
                    description = description,
                    thumbnailUrl = thumbnailUrl,
                    meta = meta,
                    coverCorner = coverCorner,
                    onPlay = { player.playTracks(tracks, 0) },
                    onShuffle = { player.playTracks(tracks, 0, shuffle = true) },
                )
            }
            itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                TrackRow(
                    track = track,
                    onClick = { player.playTracks(tracks, index) },
                    index = index + 1,
                    showCover = false,
                    isCurrent = player.currentTrack?.id == track.id,
                    onRemove = onRemove?.let { remove -> { remove(track) } },
                    removeLabel = "Убрать из плейлиста",
                )
            }
        }
    }
}

@Composable
private fun DetailHero(
    title: String,
    author: String,
    description: String,
    thumbnailUrl: String,
    meta: String?,
    coverCorner: Dp = 18.dp,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(4.dp))
        CoverImage(
            url = thumbnailUrl,
            size = 200.dp,
            corner = coverCorner,
            sizePx = 600,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 26.sp,
        )
        if (author.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = author,
                color = Palette.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!meta.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = meta,
                color = Palette.TextSecondary,
                fontSize = 12.sp,
            )
        }
        if (description.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = description,
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
            )
        }
        if (onPlay != null) {
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(
                    text = "Слушать",
                    onClick = onPlay,
                    icon = Icons.Rounded.PlayArrow,
                )
                if (onShuffle != null) {
                    GlassIconButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = "Перемешать",
                        onClick = onShuffle,
                        size = 46.dp,
                        iconSize = 22.dp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
