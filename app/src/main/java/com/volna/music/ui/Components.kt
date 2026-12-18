package com.volna.music.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.volna.music.data.AppGraph
import com.volna.music.data.ArtistCard
import com.volna.music.data.PlaylistCard
import com.volna.music.data.PlaylistKind
import com.volna.music.data.Track
import com.volna.music.data.TrackSource
import com.volna.music.data.coverUrl
import com.volna.music.data.formatDuration
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

// ---------------------------------------------------------------- basic building blocks

@Composable
fun TopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Назад",
            onClick = onBack,
            size = 40.dp,
            iconSize = 22.dp,
        )
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
        )
        actions()
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(46.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.95f,
                onClick = onClick,
            )
            .then(
                if (filled) {
                    Modifier.liquidGold(RoundedCornerShape(50), glow = 10.dp)
                } else {
                    Modifier.liquidGlass(RoundedCornerShape(50), fillAlpha = 0.34f, borderAlpha = 0.32f)
                }
            )
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (filled) Color.Black else Color.White,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = if (filled) Color.Black else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ErrorView(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    title: String = "Не удалось загрузить",
    actionText: String = "Повторить",
    onAction: (() -> Unit)? = onRetry,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .liquidGlass(CircleShape, fillAlpha = 0.36f, borderAlpha = 0.34f, glow = 12.dp, glowColor = Palette.Yellow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = Palette.Yellow,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Palette.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
        if (onAction != null) {
            Spacer(Modifier.height(18.dp))
            PillButton(text = actionText, onClick = onAction)
        }
    }
}

@Composable
fun DetailLoading(title: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(title = title, onBack = onBack)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Palette.Yellow, strokeWidth = 2.5.dp)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Brush.verticalGradient(listOf(Palette.Yellow, Palette.YellowDeep))),
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(text = subtitle, color = Palette.TextSecondary, fontSize = 12.sp)
            }
        }
        if (actionText != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(actionText, color = Palette.Yellow, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun CoverImage(
    url: String,
    size: Dp,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    sizePx: Int = 400,
) {
    val context = LocalContext.current
    val model = remember(url, sizePx) {
        if (url.isBlank()) null
        else ImageRequest.Builder(context).data(coverUrl(url, sizePx)).crossfade(true).build()
    }
    val shape = remember(corner) { RoundedCornerShape(corner) }
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = 7.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF30303A), Color(0xFF15151A)),
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (model == null) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Palette.TextSecondary.copy(alpha = 0.65f),
                modifier = Modifier.size(size * 0.4f),
            )
        } else {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        // Glass rim stays visible above the artwork.
        Box(
            modifier = Modifier
                .matchParentSize()
                .border(
                    width = if (size >= 100.dp) 1.5.dp else 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.08f),
                            Palette.Yellow.copy(alpha = 0.20f),
                        ),
                    ),
                    shape = shape,
                ),
        )
    }
}

@Composable
fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    disabledTextColor = Palette.TextSecondary,
    cursorColor = Palette.Yellow,
    focusedBorderColor = Palette.Yellow.copy(alpha = 0.92f),
    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
    disabledBorderColor = Color.White.copy(alpha = 0.10f),
    focusedLabelColor = Palette.Yellow,
    unfocusedLabelColor = Palette.TextSecondary,
    focusedPlaceholderColor = Palette.TextSecondary,
    unfocusedPlaceholderColor = Palette.TextSecondary,
    focusedContainerColor = Color(0xFF0D0D13).copy(alpha = 0.56f),
    unfocusedContainerColor = Color(0xFF0D0D13).copy(alpha = 0.40f),
    disabledContainerColor = Color(0xFF0D0D13).copy(alpha = 0.28f),
    focusedLeadingIconColor = Palette.Yellow,
    unfocusedLeadingIconColor = Palette.TextSecondary,
    focusedTrailingIconColor = Palette.Yellow,
    unfocusedTrailingIconColor = Palette.TextSecondary,
)

// ---------------------------------------------------------------- track row

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    index: Int? = null,
    showCover: Boolean = index == null,
    isCurrent: Boolean = false,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "Убрать из плейлиста",
) {
    val player: PlayerViewModel = viewModel()
    val likedIds = LocalLikedIds.current
    val addToPlaylist = LocalAddToPlaylist.current
    val context = LocalContext.current
    val settings = AppGraph.settings
    var menuOpen by remember { mutableStateOf(false) }
    val liked = track.id in likedIds

    fun toggleLike() {
        val added = settings.toggleLike(track)
        Toast.makeText(
            context,
            if (added) "Добавлено в «Мне нравится»" else "Удалено из «Мне нравится»",
            Toast.LENGTH_SHORT,
        ).show()
    }

    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.985f,
                onClick = onClick,
            )
            .liquidGlass(RoundedCornerShape(18.dp), fillAlpha = 0.30f, borderAlpha = 0.16f)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCover) {
            CoverImage(url = track.thumbnailUrl, size = 46.dp, corner = 11.dp, sizePx = 300)
            Spacer(Modifier.width(10.dp))
        } else if (index != null) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Palette.Yellow,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(index.toString(), color = Palette.TextSecondary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.width(4.dp))
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) Palette.Yellow else Palette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val hint = sourceHint(track.source)
            Text(
                text = if (hint.isBlank()) track.artist else "${track.artist} · $hint",
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (track.durationSec > 0) {
            Spacer(Modifier.width(8.dp))
            Text(formatDuration(track.durationSec * 1000L), color = Palette.TextSecondary, fontSize = 12.sp)
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Ещё",
                    tint = Palette.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = Color(0xFF1B1B23),
            ) {
                DropdownMenuItem(
                    text = { Text("Слушать следующим", color = Color.White) },
                    onClick = {
                        menuOpen = false
                        player.playNext(track)
                        Toast.makeText(context, "Будет следующим", Toast.LENGTH_SHORT).show()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Добавить в очередь", color = Color.White) },
                    onClick = {
                        menuOpen = false
                        player.addToQueue(track)
                        Toast.makeText(context, "Добавлено в очередь", Toast.LENGTH_SHORT).show()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (liked) "Убрать из «Мне нравится»" else "Мне нравится", color = Color.White) },
                    onClick = {
                        menuOpen = false
                        toggleLike()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Добавить в плейлист", color = Color.White) },
                    onClick = {
                        menuOpen = false
                        addToPlaylist(track)
                    },
                )
                if (onRemove != null) {
                    DropdownMenuItem(
                        text = { Text(removeLabel, color = Palette.Red) },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
        IconButton(onClick = { toggleLike() }, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Мне нравится",
                tint = if (liked) Palette.Yellow else Palette.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- playlist / album / artist cards

@Composable
fun PlaylistGridCard(
    card: PlaylistCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverSize: Dp = 148.dp,
    fillWidth: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .then(if (fillWidth) Modifier else Modifier.width(coverSize))
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.97f,
                onClick = onClick,
            ),
    ) {
        Box {
            CoverImage(
                url = card.thumbnailUrl,
                size = coverSize,
                corner = 16.dp,
                sizePx = 400,
                modifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            )
            if (card.kind == PlaylistKind.PLAYLIST) {
                Text(
                    text = "Плейлист",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .liquidGlass(RoundedCornerShape(50), fillAlpha = 0.46f, borderAlpha = 0.34f)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = card.author,
            color = Palette.TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PlaylistListRow(card: PlaylistCard, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.985f,
                onClick = onClick,
            )
            .liquidGlass(RoundedCornerShape(18.dp), fillAlpha = 0.30f, borderAlpha = 0.16f)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(url = card.thumbnailUrl, size = 58.dp, corner = 13.dp, sizePx = 300)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = card.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = card.author,
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = if (card.kind == PlaylistKind.ALBUM) "Альбом" else "Плейлист",
                color = Palette.TextSecondary,
                fontSize = 11.sp,
            )
        }
        Box(
            modifier = Modifier
                .size(34.dp)
                .liquidGold(CircleShape, glow = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun ArtistRow(artist: ArtistCard, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.985f,
                onClick = onClick,
            )
            .liquidGlass(RoundedCornerShape(18.dp), fillAlpha = 0.30f, borderAlpha = 0.16f)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(url = artist.thumbnailUrl, size = 56.dp, corner = 28.dp, sizePx = 300)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = artist.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = artist.description.ifBlank { "Исполнитель" },
                color = Palette.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------- add-to-playlist dialog

@Composable
fun AddToPlaylistDialog(track: Track, onDismiss: () -> Unit) {
    val settings = AppGraph.settings
    val playlists by settings.playlists.collectAsState()
    val context = LocalContext.current
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.liquidGlass(
                shape = RoundedCornerShape(26.dp),
                tint = GlassTokens.DialogTint,
                fillAlpha = 0.88f,
                borderAlpha = 0.40f,
                glow = 16.dp,
                glowColor = Color.Black,
            ),
            shape = RoundedCornerShape(26.dp),
            color = Color.Transparent,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Text("Добавить в плейлист", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = track.title,
                    color = Palette.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))

                if (playlists.isEmpty() && !creating) {
                    Text("У вас пока нет плейлистов", color = Palette.TextSecondary, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                }
                if (playlists.isNotEmpty()) {
                    LazyColumn(Modifier.heightIn(max = 250.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val added = settings.addToPlaylist(playlist.id, track)
                                        Toast.makeText(
                                            context,
                                            if (added) "Добавлено в «${playlist.name}»" else "Уже есть в «${playlist.name}»",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        onDismiss()
                                    }
                                    .padding(vertical = 9.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .liquidGlass(
                                            RoundedCornerShape(12.dp),
                                            fillAlpha = 0.36f,
                                            borderAlpha = 0.26f,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.QueueMusic, contentDescription = null, tint = Palette.Yellow)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = tracksCountLabel(playlist.tracks.size),
                                        color = Palette.TextSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = Palette.Stroke)
                    Spacer(Modifier.height(6.dp))
                }

                if (!creating) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { creating = true }
                            .padding(vertical = 9.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Palette.Yellow)
                        Spacer(Modifier.width(10.dp))
                        Text("Создать плейлист", color = Palette.Yellow, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text("Название плейлиста") },
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            creating = false
                            newName = ""
                        }) {
                            Text("Отмена", color = Palette.TextSecondary)
                        }
                        TextButton(onClick = {
                            val name = newName.trim()
                            if (name.isNotEmpty()) {
                                settings.createPlaylist(name, listOf(track))
                                Toast.makeText(context, "Создан плейлист «$name»", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        }) {
                            Text("Создать", color = Palette.Yellow, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrackCard(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 142.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(size)
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.96f,
                onClick = onClick,
            ),
    ) {
        Box {
            CoverImage(url = track.thumbnailUrl, size = size, corner = 16.dp, sizePx = 400)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .liquidGlass(
                        shape = CircleShape,
                        fillAlpha = 0.50f,
                        borderAlpha = 0.42f,
                        glow = 6.dp,
                        glowColor = Color.Black,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = track.title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = track.artist,
            color = Palette.TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .liquidGlass(
                    shape = CircleShape,
                    fillAlpha = 0.38f,
                    borderAlpha = 0.32f,
                    glow = 10.dp,
                    glowColor = Palette.Yellow,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Palette.Yellow,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            color = Palette.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
    }
}

/** Short label shown next to the artist for non-YouTube sources. */
fun sourceHint(source: String): String = when (source) {
    TrackSource.LOCAL -> "мой файл"
    TrackSource.SUBSONIC -> "сервер"
    TrackSource.SOUNDCLOUD -> "SoundCloud"
    TrackSource.VK -> "VK"
    TrackSource.DEEZER -> "Deezer"
    else -> ""
}

fun tracksCountLabel(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    val word = when {
        mod10 == 1 && mod100 != 11 -> "трек"
        mod10 in 2..4 && mod100 !in 12..14 -> "трека"
        else -> "треков"
    }
    return "$count $word"
}
