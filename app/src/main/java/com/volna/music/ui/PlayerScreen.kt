package com.volna.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.volna.music.data.AppGraph
import com.volna.music.data.Lyrics
import com.volna.music.data.Track
import com.volna.music.data.coverUrl
import com.volna.music.data.formatDuration
import com.volna.music.data.humanizeError
import com.volna.music.data.runCatchingCancellable
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette
import kotlinx.coroutines.delay

/**
 * Full-screen player in the spirit of the classic Yandex Music player:
 * dark gradient background, big rounded cover, bold title, yellow progress
 * bar and the large yellow play button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    player: PlayerViewModel,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settings = AppGraph.settings
    val likedIds = LocalLikedIds.current
    val addToPlaylist = LocalAddToPlaylist.current
    val track = player.currentTrack

    var queueOpen by remember { mutableStateOf(false) }
    var lyricsOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var positionMs by remember { mutableStateOf(0L) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lyricsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val coverModel = remember(track?.thumbnailUrl, context) {
        val url = track?.thumbnailUrl.orEmpty()
        if (url.isBlank()) {
            null
        } else {
            ImageRequest.Builder(context)
                .data(coverUrl(url, 600))
                .crossfade(true)
                .build()
        }
    }

    LaunchedEffect(track?.id) {
        dragValue = null
        lyricsOpen = false
        positionMs = player.currentPosition()
    }

    LaunchedEffect(player.isConnected, player.isPlaying, track?.id) {
        while (true) {
            if (dragValue == null) positionMs = player.currentPosition()
            delay(500)
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Свернуть плеер",
                onClick = onClose,
                size = 40.dp,
                iconSize = 26.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "СЕЙЧАС ИГРАЕТ",
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                )
                if (player.isConnected && player.isPlaying) {
                    Text(
                        text = "Воспроизведение",
                        color = Palette.TextSecondary.copy(alpha = 0.65f),
                        fontSize = 10.sp,
                    )
                }
            }
            Box {
                GlassIconButton(
                    icon = Icons.Rounded.MoreVert,
                    contentDescription = "Ещё",
                    onClick = { menuOpen = true },
                    size = 40.dp,
                    iconSize = 22.dp,
                )
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = Color(0xFF17171E),
                ) {
                    if (track != null) {
                        val liked = track.id in likedIds
                        DropdownMenuItem(
                            text = { Text("Текст песни", color = Color.White) },
                            onClick = {
                                menuOpen = false
                                lyricsOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (liked) "Убрать из «Мне нравится»" else "Мне нравится",
                                    color = Color.White,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                val added = settings.toggleLike(track)
                                Toast.makeText(
                                    context,
                                    if (added) "Добавлено в «Мне нравится»" else "Удалено из «Мне нравится»",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Добавить в плейлист", color = Color.White) },
                            onClick = {
                                menuOpen = false
                                addToPlaylist(track)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Очередь", color = Color.White) },
                            onClick = {
                                menuOpen = false
                                queueOpen = true
                            },
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (track == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Palette.TextSecondary,
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Ничего не играет", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Выберите трек в поиске или на главной",
                        color = Palette.TextSecondary,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    val coverSize = minOf(maxWidth, maxHeight).coerceAtLeast(120.dp)
                    Box(
                        modifier = Modifier
                            .size(coverSize)
                            .liquidGlass(
                                shape = RoundedCornerShape(22.dp),
                                fillAlpha = 0.40f,
                                borderAlpha = 0.42f,
                                glow = 18.dp,
                                glowColor = Color.Black,
                                sheen = 0.55f,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (coverModel == null) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Palette.TextSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(coverSize * 0.35f),
                            )
                        } else {
                            AsyncImage(
                                model = coverModel,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    }
                }
            }
        }

        if (track != null) {
            val liked = track.id in likedIds
            val durationMs = player.durationMs.coerceAtLeast(0L)
            val maxDuration = if (durationMs > 0) durationMs.toFloat() else 1f
            val currentPosMs = dragValue?.toLong() ?: positionMs
            val sliderValue = (dragValue ?: positionMs.toFloat()).coerceIn(0f, maxDuration)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 27.sp,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = track.artist,
                        color = Palette.TextSecondary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassIconButton(
                    icon = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Мне нравится",
                    onClick = {
                        val added = settings.toggleLike(track)
                        Toast.makeText(
                            context,
                            if (added) "Добавлено в «Мне нравится»" else "Удалено из «Мне нравится»",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    size = 42.dp,
                    iconSize = 22.dp,
                    tint = if (liked) Palette.Yellow else Color.White,
                )
                Spacer(Modifier.width(6.dp))
                GlassIconButton(
                    icon = Icons.Rounded.PlaylistAdd,
                    contentDescription = "Добавить в плейлист",
                    onClick = { addToPlaylist(track) },
                    size = 42.dp,
                    iconSize = 22.dp,
                )
            }

            Spacer(Modifier.height(6.dp))
            Slider(
                value = sliderValue,
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    val target = dragValue
                    if (target != null) {
                        player.seekTo(target.toLong())
                        positionMs = target.toLong()
                    }
                    dragValue = null
                },
                valueRange = 0f..maxDuration,
                colors = SliderDefaults.colors(
                    thumbColor = Palette.Yellow,
                    activeTrackColor = Palette.Yellow,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatDuration(currentPosMs.coerceAtLeast(0L)),
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                )
                Text(
                    text = formatDuration(if (durationMs > 0) durationMs else track.durationSec * 1000L),
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassIconButton(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = "Перемешать",
                    onClick = { player.toggleShuffle() },
                    size = 42.dp,
                    iconSize = 22.dp,
                    tint = if (player.shuffle) Palette.Yellow else Color.White.copy(alpha = 0.72f),
                )
                GlassIconButton(
                    icon = Icons.Rounded.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    onClick = { player.previous() },
                    size = 48.dp,
                    iconSize = 30.dp,
                )
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .liquidGold(CircleShape, glow = 18.dp)
                        .liquidClickable(pressedScale = 0.92f) { player.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (player.isBuffering) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            imageVector = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (player.isPlaying) "Пауза" else "Слушать",
                            tint = Color.Black,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                }
                GlassIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    onClick = { player.next() },
                    size = 48.dp,
                    iconSize = 30.dp,
                )
                val repeatOn = player.repeatMode != Player.REPEAT_MODE_OFF
                val repeatOne = player.repeatMode == Player.REPEAT_MODE_ONE
                GlassIconButton(
                    icon = if (repeatOne) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = if (repeatOne) "Повтор трека" else "Повтор",
                    onClick = { player.cycleRepeat() },
                    size = 42.dp,
                    iconSize = 22.dp,
                    tint = if (repeatOn) Palette.Yellow else Color.White.copy(alpha = 0.72f),
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassChip(
                    text = "Текст песни",
                    selected = false,
                    icon = Icons.Rounded.Lyrics,
                    onClick = { lyricsOpen = true },
                )
                Spacer(Modifier.width(10.dp))
                GlassChip(
                    text = "Очередь · ${player.queue.size}",
                    selected = false,
                    icon = Icons.Rounded.QueueMusic,
                    onClick = { queueOpen = true },
                )
            }
        } else {
            Spacer(Modifier.height(24.dp))
        }
    }

    if (queueOpen) {
        ModalBottomSheet(
            onDismissRequest = { queueOpen = false },
            sheetState = sheetState,
            containerColor = Color(0xFF101016),
            contentColor = Color.White,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.24f)),
                )
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Очередь",
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = tracksCountLabel(player.queue.size),
                        color = Palette.TextSecondary,
                        fontSize = 13.sp,
                    )
                }
                if (player.queue.isEmpty()) {
                    EmptyState(
                        icon = Icons.Rounded.QueueMusic,
                        title = "Очередь пуста",
                        message = "Выберите трек, чтобы начать воспроизведение.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        itemsIndexed(player.queue, key = { index, t -> "${index}_${t.id}" }) { index, item ->
                            val isCurrent = index == player.currentIndex || item.id == track?.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .liquidClickable(pressedScale = 0.985f) {
                                        player.seekToIndex(index)
                                        queueOpen = false
                                    }
                                    .then(
                                        if (isCurrent) {
                                            Modifier.liquidGlass(
                                                shape = RoundedCornerShape(14.dp),
                                                fillAlpha = 0.42f,
                                                borderAlpha = 0.26f,
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CoverImage(url = item.thumbnailUrl, size = 42.dp, corner = 8.dp, sizePx = 200)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = if (isCurrent) Palette.Yellow else Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.artist,
                                        color = Palette.TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (item.durationSec > 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = formatDuration(item.durationSec * 1000L),
                                        color = Palette.TextSecondary,
                                        fontSize = 11.sp,
                                    )
                                }
                                if (!isCurrent) {
                                    IconButton(
                                        onClick = { player.removeFromQueue(index) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Убрать из очереди",
                                            tint = Palette.TextSecondary,
                                            modifier = Modifier.size(18.dp),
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

    if (lyricsOpen && track != null) {
        ModalBottomSheet(
            onDismissRequest = { lyricsOpen = false },
            sheetState = lyricsSheetState,
            containerColor = Color(0xFF101016),
            contentColor = Color.White,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(vertical = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.24f)),
                )
            },
        ) {
            LyricsSheet(track = track, player = player, positionMs = positionMs)
        }
    }
}

@Composable
private fun LyricsSheet(track: Track, player: PlayerViewModel, positionMs: Long) {
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var loading by remember(track.id) { mutableStateOf(true) }
    var error by remember(track.id) { mutableStateOf<String?>(null) }
    var reload by remember(track.id) { mutableStateOf(0) }

    LaunchedEffect(track.id, reload) {
        loading = true
        error = null
        val result = runCatchingCancellable { AppGraph.external.fetchLyrics(track) }
        result.fold(
            onSuccess = { lyrics = it },
            onFailure = {
                lyrics = null
                error = humanizeError(it)
            },
        )
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Текст песни",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${track.title} · ${track.artist}",
                    color = Palette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { reload++ }, enabled = !loading) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Обновить текст",
                    tint = if (loading) Palette.TextSecondary else Color.White,
                )
            }
        }

        val current = lyrics
        when {
            loading && current == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("Ищем текст на LRCLIB…", color = Palette.TextSecondary, fontSize = 13.sp)
                }
            }

            error != null && current == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = error.orEmpty(),
                        color = Palette.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    PillButton(text = "Повторить", onClick = { reload++ })
                }
            }

            current == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Rounded.Lyrics,
                    title = "Текст не найден",
                    message = "В базе LRCLIB нет текста для этого трека. Попробуйте позже или проверьте название и исполнителя.",
                )
            }

            current.synced.isNotEmpty() -> {
                val activeIndex = remember(current, positionMs) {
                    current.synced.indexOfLast { it.timeMs <= positionMs }
                }
                val listState = rememberLazyListState()
                LaunchedEffect(current, activeIndex) {
                    if (activeIndex >= 0) {
                        runCatching { listState.animateScrollToItem(activeIndex) }
                    }
                }
                Text(
                    text = "Синхронизированный текст · нажмите на строку, чтобы перейти к ней",
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(
                        items = current.synced,
                        key = { index, line -> "${index}_${line.timeMs}" },
                    ) { index, line ->
                        val isActive = index == activeIndex
                        val isPast = index < activeIndex
                        Text(
                            text = line.text.ifBlank { "…" },
                            color = when {
                                isActive -> Palette.Yellow
                                isPast -> Palette.TextSecondary.copy(alpha = 0.65f)
                                else -> Color.White
                            },
                            fontSize = if (isActive) 18.sp else 16.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            lineHeight = 24.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { player.seekTo(line.timeMs) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                        )
                    }
                }
            }

            else -> {
                Text(
                    text = "Текст песни",
                    color = Palette.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item(key = "plain_lyrics") {
                        Text(
                            text = current.plain,
                            color = Color.White,
                            fontSize = 16.sp,
                            lineHeight = 26.sp,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
