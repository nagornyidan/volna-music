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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.ArtistDetail
import com.volna.music.data.PlaylistCard
import com.volna.music.data.humanizeError
import com.volna.music.data.runCatchingCancellable
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

@Composable
fun ArtistScreen(
    screen: Screen.Artist,
    onBack: () -> Unit,
    onOpenCard: (PlaylistCard) -> Unit,
) {
    var reloadKey by remember(screen.name) { mutableStateOf(0) }
    var state by remember(screen.name) {
        mutableStateOf<LoadState<ArtistDetail>>(LoadState.Loading)
    }

    LaunchedEffect(screen.name, reloadKey) {
        state = LoadState.Loading
        val result = runCatchingCancellable {
            AppGraph.repository.getArtist(screen.name, screen.thumbnailUrl)
        }
        state = result.fold(
            onSuccess = { LoadState.Success(it) },
            onFailure = { LoadState.Error(humanizeError(it)) },
        )
    }

    when (val current = state) {
        LoadState.Loading -> DetailLoading(title = screen.name, onBack = onBack)

        is LoadState.Error -> Column(Modifier.fillMaxSize()) {
            TopBar(title = screen.name, onBack = onBack)
            ErrorView(message = current.message, onRetry = { reloadKey++ })
        }

        is LoadState.Success -> ArtistContent(
            artist = current.data,
            onBack = onBack,
            onOpenCard = onOpenCard,
        )
    }
}

@Composable
private fun ArtistContent(
    artist: ArtistDetail,
    onBack: () -> Unit,
    onOpenCard: (PlaylistCard) -> Unit,
) {
    val player: PlayerViewModel = viewModel()
    val topTracks = artist.topTracks

    Column(Modifier.fillMaxSize()) {
        TopBar(title = "", onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CoverImage(
                        url = artist.thumbnailUrl,
                        size = 128.dp,
                        corner = 64.dp,
                        sizePx = 500,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = artist.name,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 27.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text("Исполнитель", color = Palette.TextSecondary, fontSize = 12.sp)
                    if (topTracks.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PillButton(
                                text = "Слушать",
                                onClick = { player.playTracks(topTracks, 0) },
                                icon = Icons.Rounded.PlayArrow,
                            )
                            GlassIconButton(
                                icon = Icons.Rounded.Shuffle,
                                contentDescription = "Перемешать",
                                onClick = { player.playTracks(topTracks, 0, shuffle = true) },
                                size = 46.dp,
                                iconSize = 22.dp,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            if (topTracks.isNotEmpty()) {
                item { SectionHeader("Популярные треки") }
                itemsIndexed(topTracks, key = { _, t -> "top_${t.id}" }) { index, track ->
                    TrackRow(
                        track = track,
                        onClick = { player.playTracks(topTracks, index) },
                        index = index + 1,
                        showCover = false,
                        isCurrent = player.currentTrack?.id == track.id,
                    )
                }
            }

            if (artist.albums.isNotEmpty()) {
                item { SectionHeader("Альбомы") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(artist.albums, key = { i, c -> "album_${c.url}_$i" }) { _, card ->
                            PlaylistGridCard(
                                card = card,
                                onClick = { onOpenCard(card) },
                                coverSize = 146.dp,
                            )
                        }
                    }
                }
            }

            if (artist.playlists.isNotEmpty()) {
                item { SectionHeader("Плейлисты") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(artist.playlists, key = { i, c -> "playlist_${c.url}_$i" }) { _, card ->
                            PlaylistGridCard(
                                card = card,
                                onClick = { onOpenCard(card) },
                                coverSize = 146.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}
