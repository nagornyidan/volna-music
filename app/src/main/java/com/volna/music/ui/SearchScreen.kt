package com.volna.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.ArtistCard
import com.volna.music.data.PlaylistCard
import com.volna.music.data.Track
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

@Composable
fun SearchScreen(vm: MainViewModel) {
    val player: PlayerViewModel = viewModel()
    val settings = AppGraph.settings
    val recent by settings.recentSearches.collectAsState()
    val focusManager = LocalFocusManager.current
    val subsonic by settings.subsonicFlow.collectAsState()
    val vkToken by settings.vkTokenFlow.collectAsState()
    val deezerArl by settings.deezerArlFlow.collectAsState()
    val localTracks by settings.localTracks.collectAsState()
    val sourceReady = when (vm.searchSource) {
        SearchSources.SERVER -> subsonic.isConfigured
        SearchSources.VK -> vkToken.isNotBlank()
        SearchSources.DEEZER -> deezerArl.isNotBlank()
        SearchSources.LOCAL -> localTracks.isNotEmpty()
        else -> true
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            text = "Поиск",
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        OutlinedTextField(
            value = vm.query,
            onValueChange = { value ->
                vm.updateQuery(value)
                if (value.isBlank()) vm.clearSearch()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = darkFieldColors(),
            placeholder = { Text("Что послушаем?", color = Palette.TextSecondary) },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Palette.TextSecondary)
            },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = {
                        vm.clearSearch()
                        focusManager.clearFocus()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Очистить", tint = Palette.TextSecondary)
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focusManager.clearFocus()
                vm.submitSearch()
            }),
        )
        Spacer(Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchSources.all, key = { it.key }) { source ->
                FilterPill(
                    label = source.label,
                    selected = vm.searchSource == source.key,
                    onClick = { vm.selectSource(source.key) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val state = vm.searchState) {
                SearchState.Idle -> SearchIdle(vm, recent, onOpenSources = { vm.navigate(Screen.Sources) })

                SearchState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (vm.searchSource == SearchSources.YOUTUBE) {
                                "Ищем в YouTube Music…"
                            } else {
                                "Ищем: ${SearchSources.label(vm.searchSource)}…"
                            },
                            color = Palette.TextSecondary,
                            fontSize = 13.sp,
                        )
                    }
                }

                is SearchState.Error -> {
                    if (state.needsConfig && !sourceReady) {
                        ErrorView(
                            message = state.message,
                            title = "Источник не настроен",
                            onRetry = null,
                            actionText = "Настроить источник",
                            onAction = { vm.navigate(Screen.Sources) },
                        )
                    } else {
                        ErrorView(message = state.message, onRetry = { vm.submitSearch() })
                    }
                }

                is SearchState.Success -> SearchResultsView(vm = vm, player = player, results = state.results)
            }
        }
    }
}

@Composable
private fun SearchIdle(vm: MainViewModel, recent: List<String>, onOpenSources: () -> Unit) {
    val suggestions = listOf(
        "Русский рок", "Хип-хоп", "Электроника", "Джаз", "Классика", "Поп",
        "Для тренировки", "Новинки 2026",
    )
    val genres = listOf(
        GenreTile("Русский рок", Color(0xFF5A2E2E), Icons.Rounded.MusicNote),
        GenreTile("Хип-хоп", Color(0xFF3A2A5A), Icons.Rounded.Mic),
        GenreTile("Электроника", Color(0xFF173A4A), Icons.Rounded.GraphicEq),
        GenreTile("Джаз", Color(0xFF4A3A1E), Icons.Rounded.Star),
        GenreTile("Классика", Color(0xFF2E3A2A), Icons.Rounded.MusicNote),
        GenreTile("Поп", Color(0xFF5A2A45), Icons.Rounded.Bolt),
        GenreTile("Для тренировки", Color(0xFF1E3A5A), Icons.Rounded.FitnessCenter),
        GenreTile("Новинки 2026", Color(0xFF4A4A1E), Icons.Rounded.NewReleases),
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item(key = "sources_promo") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .liquidClickable(onClick = onOpenSources)
                    .liquidGlass(
                        shape = RoundedCornerShape(18.dp),
                        fillAlpha = 0.42f,
                        borderAlpha = 0.30f,
                        glow = 8.dp,
                        glowColor = Color.Black,
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = Palette.Yellow,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Своя музыка и другие каталоги",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Свой сервер, загрузка треков, Deezer, VK, SoundCloud",
                        color = Palette.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = Palette.TextSecondary,
                )
            }
        }
        item { SectionHeader("Популярные запросы") }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(suggestions) { suggestion ->
                    SuggestChip(suggestion) { vm.searchChip(suggestion) }
                }
            }
        }
        item { SectionHeader("Жанры и настроения") }
        items(genres.chunked(2)) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { genre ->
                    GenreCard(
                        genre = genre,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.searchChip(genre.title) },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (recent.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Вы искали",
                    actionText = "Очистить",
                    onAction = { AppGraph.settings.clearRecentSearches() },
                )
            }
            items(recent, key = { it }) { query ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .liquidClickable(onClick = { vm.searchChip(query) })
                        .liquidGlass(
                            shape = RoundedCornerShape(16.dp),
                            fillAlpha = 0.26f,
                            borderAlpha = 0.14f,
                        )
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.History,
                        contentDescription = null,
                        tint = Palette.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = query,
                        color = Color.White,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { AppGraph.settings.removeRecentSearch(query) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Удалить из истории поиска",
                            tint = Palette.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "Начните вводить название трека, исполнителя или альбома — поиск идёт по каталогу YouTube Music.",
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                )
            }
        }
    }
}

@Composable
private fun SuggestChip(text: String, onClick: () -> Unit) {
    GlassChip(text = text, selected = false, onClick = onClick)
}

private data class GenreTile(val title: String, val color: Color, val icon: ImageVector)

@Composable
private fun GenreCard(genre: GenreTile, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .height(86.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.96f,
                onClick = onClick,
            )
            .liquidGlass(
                shape = RoundedCornerShape(18.dp),
                fillAlpha = 0.30f,
                borderAlpha = 0.34f,
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.linearGradient(
                        listOf(genre.color, genre.color.copy(alpha = 0.58f)),
                    )
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.22f),
                        )
                    )
                ),
        )
        Icon(
            imageVector = genre.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.92f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .size(24.dp),
        )
        Text(
            text = genre.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 18.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 12.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun SearchResultsView(vm: MainViewModel, player: PlayerViewModel, results: SearchResults) {
    if (vm.searchSource != SearchSources.YOUTUBE) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = SearchSources.note(vm.searchSource),
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                TrackResults(vm, player, results.tracks)
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchFilter.entries) { filter ->
                FilterPill(
                    label = filter.label,
                    selected = vm.filter == filter,
                    onClick = { vm.selectFilter(filter) },
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        when (vm.filter) {
            SearchFilter.TRACKS -> TrackResults(vm, player, results.tracks)
            SearchFilter.ALBUMS -> PlaylistResults(vm, results.albums, emptyText = "Альбомы не найдены")
            SearchFilter.PLAYLISTS -> PlaylistResults(vm, results.playlists, emptyText = "Плейлисты не найдены")
            SearchFilter.ARTISTS -> ArtistResults(vm, results.artists)
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    GlassChip(text = label, selected = selected, onClick = onClick)
}

@Composable
private fun ResultCount(count: Int) {
    Text(
        text = "Найдено: $count",
        color = Palette.TextSecondary,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 4.dp),
    )
}

@Composable
private fun NothingInFilter(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Palette.TextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TrackResults(vm: MainViewModel, player: PlayerViewModel, tracks: List<Track>) {
    if (tracks.isEmpty()) {
        NothingInFilter("Треки не найдены. Попробуйте изменить запрос.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item { ResultCount(tracks.size) }
        itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
            TrackRow(
                track = track,
                onClick = { player.playTracks(tracks, index) },
                isCurrent = player.currentTrack?.id == track.id,
            )
        }
    }
}

@Composable
private fun PlaylistResults(vm: MainViewModel, cards: List<PlaylistCard>, emptyText: String) {
    if (cards.isEmpty()) {
        NothingInFilter(emptyText)
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item { ResultCount(cards.size) }
        itemsIndexed(cards, key = { i, c -> "${c.url}_$i" }) { _, card ->
            PlaylistListRow(card = card, onClick = {
                if (card.url.isNotBlank()) {
                    vm.navigate(Screen.RemotePlaylist(card.url, card.title, card.author, card.thumbnailUrl))
                }
            })
        }
    }
}

@Composable
private fun ArtistResults(vm: MainViewModel, artists: List<ArtistCard>) {
    if (artists.isEmpty()) {
        NothingInFilter("Исполнители не найдены. Попробуйте изменить запрос.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp),
    ) {
        item { ResultCount(artists.size) }
        itemsIndexed(artists, key = { i, a -> "${a.url}_$i" }) { _, artist ->
            ArtistRow(artist = artist, onClick = {
                vm.navigate(Screen.Artist(artist.name, artist.thumbnailUrl))
            })
        }
    }
}
