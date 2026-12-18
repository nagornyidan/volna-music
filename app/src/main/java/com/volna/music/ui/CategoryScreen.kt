package com.volna.music.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.PlaylistCard
import com.volna.music.data.Track
import com.volna.music.data.humanizeError
import com.volna.music.data.runCatchingCancellable
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

@Composable
fun CategoryScreen(
    screen: Screen.Category,
    onBack: () -> Unit,
    onOpenCard: (PlaylistCard) -> Unit,
) {
    when (screen.key) {
        "charts" -> ChartsCategoryScreen(title = screen.title, onBack = onBack, onOpenCard = onOpenCard)
        "history" -> HistoryScreen(title = screen.title, onBack = onBack)
        "playlist_day" -> MixScreen(
            title = screen.title,
            subtitle = "Собрано специально для вас",
            query = "популярные песни 2026",
            onBack = onBack,
        )
        "new" -> MixScreen(
            title = screen.title,
            subtitle = "Свежие треки этого сезона",
            query = "новинки музыки 2026",
            onBack = onBack,
        )
        else -> MixScreen(
            title = screen.title,
            subtitle = "Подборка треков",
            query = screen.title,
            onBack = onBack,
        )
    }
}

@Composable
fun MixScreen(title: String, subtitle: String, query: String, onBack: () -> Unit) {
    val player: PlayerViewModel = viewModel()
    var reloadKey by remember(query) { mutableStateOf(0) }
    var state by remember(query) { mutableStateOf<LoadState<List<Track>>>(LoadState.Loading) }

    LaunchedEffect(query, reloadKey) {
        state = LoadState.Loading
        val result = runCatchingCancellable { AppGraph.repository.searchTracks(query, 60) }
        state = result.fold(
            onSuccess = { raw ->
                val songs = raw.filter { it.durationSec in 30..900 }
                LoadState.Success((if (songs.isNotEmpty()) songs else raw).take(40))
            },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = title, onBack = onBack)
        when (val current = state) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
            }

            is LoadState.Error -> ErrorView(message = current.message, onRetry = { reloadKey++ })

            is LoadState.Success -> {
                val tracks = current.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item {
                        CategoryHero(
                            title = title,
                            subtitle = subtitle,
                            showPlay = tracks.isNotEmpty(),
                            onPlay = { if (tracks.isNotEmpty()) player.playTracks(tracks, 0) },
                        )
                    }
                    if (tracks.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.MusicNote,
                                title = "Ничего не найдено",
                                message = "Попробуйте открыть этот раздел немного позже.",
                            )
                        }
                    } else {
                        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                            TrackRow(
                                track = track,
                                onClick = { player.playTracks(tracks, index) },
                                index = index + 1,
                                showCover = false,
                                isCurrent = player.currentTrack?.id == track.id,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartsCategoryScreen(
    title: String,
    onBack: () -> Unit,
    onOpenCard: (PlaylistCard) -> Unit,
) {
    var reloadKey by remember { mutableStateOf(0) }
    var state by remember { mutableStateOf<LoadState<List<PlaylistCard>>>(LoadState.Loading) }

    LaunchedEffect(reloadKey) {
        state = LoadState.Loading
        val result = runCatchingCancellable { AppGraph.repository.searchPlaylists("топ чарты музыка", 24) }
        state = result.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(title = title, onBack = onBack)
        when (val current = state) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
            }

            is LoadState.Error -> ErrorView(message = current.message, onRetry = { reloadKey++ })

            is LoadState.Success -> {
                val cards = current.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    item {
                        CategoryHero(
                            title = title,
                            subtitle = "Самые популярные подборки и плейлисты",
                            showPlay = false,
                            onPlay = {},
                        )
                    }
                    if (cards.isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Rounded.Whatshot,
                                title = "Пока ничего нет",
                                message = "Не удалось получить чарты. Попробуйте обновить позже.",
                            )
                        }
                    } else {
                        itemsIndexed(cards, key = { i, c -> "${c.url}_$i" }) { _, card ->
                            PlaylistListRow(card = card, onClick = {
                                if (card.url.isNotBlank()) onOpenCard(card)
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(title: String, onBack: () -> Unit) {
    val settings = AppGraph.settings
    val history by settings.history.collectAsState()
    val player: PlayerViewModel = viewModel()

    Column(Modifier.fillMaxSize()) {
        TopBar(title = title, onBack = onBack)
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = Icons.Rounded.History,
                    title = "История пуста",
                    message = "Послушайте что-нибудь, и треки появятся здесь.",
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                item {
                    CategoryHero(
                        title = "История",
                        subtitle = "Вы слушали это недавно",
                        showPlay = true,
                        onPlay = { player.playTracks(history, 0) },
                    )
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tracksCountLabel(history.size),
                            color = Palette.TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp),
                        )
                        TextButton(onClick = { settings.clearHistory() }) {
                            Text(
                                text = "Очистить",
                                color = Palette.Yellow,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                itemsIndexed(history, key = { _, t -> t.id }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { player.playTracks(history, index) },
                        index = index + 1,
                        showCover = false,
                        isCurrent = player.currentTrack?.id == track.id,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryHero(
    title: String,
    subtitle: String,
    showPlay: Boolean,
    onPlay: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(150.dp)
            .liquidGold(RoundedCornerShape(24.dp), glow = 14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "ВОЛНА · ПОДБОРКА",
                    color = Color.Black.copy(alpha = 0.55f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = title,
                    color = Color.Black,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = Color.Black.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showPlay) {
                Row(
                    modifier = Modifier
                        .liquidClickable(pressedScale = 0.95f, onClick = onPlay)
                        .liquidGlass(
                            shape = RoundedCornerShape(20.dp),
                            tint = Color.Black,
                            fillAlpha = 0.88f,
                            borderAlpha = 0.24f,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Слушать",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
