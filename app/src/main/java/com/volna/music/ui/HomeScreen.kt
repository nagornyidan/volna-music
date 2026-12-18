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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.volna.music.data.AppGraph
import com.volna.music.data.HomeSection
import com.volna.music.data.PlaylistCard
import com.volna.music.data.Track
import com.volna.music.data.coverUrl
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette
import java.util.Calendar

@Composable
fun HomeScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val player: PlayerViewModel = viewModel()
    val settings = AppGraph.settings
    val liked by settings.liked.collectAsState()
    val history by settings.history.collectAsState()

    LaunchedEffect(Unit) { vm.loadHome() }

    when (val state = vm.homeState) {
        LoadState.Loading -> Column(Modifier.fillMaxSize()) {
            HomeHeader(onOpenSettings)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
            }
        }

        is LoadState.Error -> Column(Modifier.fillMaxSize()) {
            HomeHeader(onOpenSettings)
            ErrorView(message = state.message, onRetry = { vm.loadHome(true) })
        }

        is LoadState.Success -> {
            val allCards = remember(state.data) {
                state.data.filterIsInstance<HomeSection.Cards>().flatMap { it.items }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                item(key = "header") { HomeHeader(onOpenSettings) }
                item(key = "tiles") {
                    QuickTiles(
                        likedCount = liked.size,
                        cards = allCards,
                        onOpen = vm::navigate,
                    )
                }
                if (history.isNotEmpty()) {
                    item(key = "history_header") {
                        SectionHeader(
                            title = "Вы слушали",
                            subtitle = "Вернуться к недавним трекам",
                            actionText = "История",
                            onAction = { vm.navigate(Screen.Category("history", "История")) },
                        )
                    }
                    item(key = "history_row") {
                        HistoryShelf(
                            history = history.take(12),
                            onPlay = { index -> player.playTracks(history, index) },
                        )
                    }
                }
                items(state.data, key = { it.title }) { section ->
                    when (section) {
                        is HomeSection.TopTracks -> {
                            SectionHeader(
                                title = section.title,
                                subtitle = section.subtitle,
                                actionText = section.query?.let { "Все" },
                                onAction = section.query?.let { q ->
                                    { vm.navigate(Screen.Mix(section.title, "Подборка треков", q)) }
                                },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(section.tracks, key = { _, t -> t.id }) { index, track ->
                                    TrackCard(
                                        track = track,
                                        onClick = { player.playTracks(section.tracks, index) },
                                        size = 152.dp,
                                    )
                                }
                            }
                        }

                        is HomeSection.TrackShelf -> {
                            SectionHeader(
                                title = section.title,
                                actionText = section.query?.let { "Все" },
                                onAction = section.query?.let { q ->
                                    { vm.navigate(Screen.Mix(section.title, "Подборка треков", q)) }
                                },
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(section.tracks, key = { _, t -> t.id }) { index, track ->
                                    TrackCard(
                                        track = track,
                                        onClick = { player.playTracks(section.tracks, index) },
                                        size = 138.dp,
                                    )
                                }
                            }
                        }

                        is HomeSection.Cards -> {
                            SectionHeader(section.title, section.subtitle)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(section.items, key = { i, c -> "${c.url}_$i" }) { _, card ->
                                    PlaylistGridCard(
                                        card = card,
                                        onClick = { openCard(vm, card) },
                                        coverSize = 148.dp,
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

private fun openCard(vm: MainViewModel, card: PlaylistCard) {
    if (card.url.isBlank()) return
    vm.navigate(Screen.RemotePlaylist(card.url, card.title, card.author, card.thumbnailUrl))
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when (hour) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "ВОЛНА",
                color = Palette.Yellow,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = greeting,
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
                lineHeight = 32.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = "Музыка из YouTube Music",
                color = Palette.TextSecondary,
                fontSize = 12.sp,
            )
        }
        GlassIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = "Настройки",
            onClick = onOpenSettings,
            size = 40.dp,
            iconSize = 21.dp,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(40.dp)
                .liquidGold(CircleShape, glow = 8.dp)
                .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "В",
                color = Color.Black,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
private fun HistoryShelf(history: List<Track>, onPlay: (Int) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(history, key = { _, t -> "history_${t.id}" }) { index, track ->
            TrackCard(
                track = track,
                onClick = { onPlay(index) },
                size = 132.dp,
            )
        }
    }
}

@Composable
private fun QuickTiles(likedCount: Int, cards: List<PlaylistCard>, onOpen: (Screen) -> Unit) {
    val dayCover = cards.getOrNull(0)?.thumbnailUrl.orEmpty()
    val newCover = cards.getOrNull(1)?.thumbnailUrl.orEmpty()
    LazyRow(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            QuickTile(
                title = "Мне нравится",
                subtitle = tracksCountLabel(likedCount),
                icon = Icons.Rounded.Favorite,
                background = Palette.Yellow,
                textColor = Color.Black,
                subColor = Color.Black.copy(alpha = 0.65f),
                iconTint = Color.Black,
                onClick = { onOpen(Screen.LocalPlaylistScreen("liked")) },
            )
        }
        item {
            QuickTile(
                title = "Волна",
                subtitle = "Поток музыки",
                icon = Icons.Rounded.GraphicEq,
                useGradient = true,
                onClick = {
                    onOpen(Screen.Mix("Волна", "Бесконечный поток музыки", "популярные песни 2026"))
                },
            )
        }
        item {
            QuickTile(
                title = "Плейлист дня",
                subtitle = "Подборка для вас",
                icon = Icons.Rounded.Star,
                imageUrl = dayCover,
                iconTint = Color.White,
                onClick = { onOpen(Screen.Category("playlist_day", "Плейлист дня")) },
            )
        }
        item {
            QuickTile(
                title = "Новинки",
                subtitle = "Свежие релизы",
                icon = Icons.Rounded.NewReleases,
                imageUrl = newCover,
                iconTint = Color.White,
                onClick = { onOpen(Screen.Category("new", "Новинки")) },
            )
        }
        item {
            QuickTile(
                title = "Чарты",
                subtitle = "Самое популярное",
                icon = Icons.Rounded.Whatshot,
                onClick = { onOpen(Screen.Category("charts", "Чарты")) },
            )
        }
    }
}

@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    background: Color = Palette.Elevated,
    textColor: Color = Color.White,
    subColor: Color = Palette.TextSecondary,
    iconTint: Color = Palette.Yellow,
    imageUrl: String = "",
    useGradient: Boolean = false,
) {
    val context = LocalContext.current
    val imageModel = remember(imageUrl, context) {
        if (imageUrl.isBlank()) null
        else ImageRequest.Builder(context).data(coverUrl(imageUrl, 320)).crossfade(true).build()
    }
    val isGold = background == Palette.Yellow
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(width = 160.dp, height = 96.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.96f,
                onClick = onClick,
            )
            .then(
                if (isGold) {
                    Modifier.liquidGold(shape, glow = 8.dp)
                } else {
                    Modifier.liquidGlass(
                        shape = shape,
                        fillAlpha = 0.44f,
                        borderAlpha = 0.30f,
                        glow = 8.dp,
                        glowColor = Color.Black,
                    )
                }
            ),
    ) {
        if (useGradient) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Palette.Yellow.copy(alpha = 0.30f),
                                Color(0xFFFF6A00).copy(alpha = 0.10f),
                                Color.Transparent,
                            )
                        )
                    ),
            )
        }
        if (imageModel != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.82f))
                        )
                    ),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(
                        if (isGold) Color.Transparent else Color.White.copy(alpha = 0.10f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column {
                Text(
                    text = title,
                    color = textColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    color = subColor,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
