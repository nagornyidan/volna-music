package com.volna.music.ui

import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.LocalPlaylist
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette

@Composable
fun CollectionScreen(
    onOpenPlaylist: (String) -> Unit,
    onOpenScreen: (Screen) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val settings = AppGraph.settings
    val liked by settings.liked.collectAsState()
    val playlists by settings.playlists.collectAsState()
    val history by settings.history.collectAsState()
    val localTracks by settings.localTracks.collectAsState()
    val subsonic by settings.subsonicFlow.collectAsState()
    val player: PlayerViewModel = viewModel()
    val context = LocalContext.current

    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<LocalPlaylist?>(null) }
    var deleteTarget by remember { mutableStateOf<LocalPlaylist?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Коллекция",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Настройки",
                onClick = onOpenSettings,
                size = 40.dp,
                iconSize = 21.dp,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(22.dp),
                            fillAlpha = 0.36f,
                            borderAlpha = 0.24f,
                        )
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .liquidGold(CircleShape, glow = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("В", color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Моя музыка", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${tracksCountLabel(liked.size)} · плейлистов: ${playlists.size}",
                            color = Palette.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CollectionTile(
                        title = "Мне нравится",
                        subtitle = tracksCountLabel(liked.size),
                        icon = Icons.Rounded.Favorite,
                        background = Palette.Yellow,
                        textColor = Color.Black,
                        subColor = Color.Black.copy(alpha = 0.65f),
                        iconTint = Color.Black,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenPlaylist("liked") },
                    )
                    CollectionTile(
                        title = "История",
                        subtitle = tracksCountLabel(history.size),
                        icon = Icons.Rounded.History,
                        background = Palette.Elevated,
                        textColor = Color.White,
                        subColor = Palette.TextSecondary,
                        iconTint = Palette.Yellow,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenScreen(Screen.Category("history", "История")) },
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CollectionTile(
                        title = "Мои треки",
                        subtitle = tracksCountLabel(localTracks.size),
                        icon = Icons.Rounded.LibraryMusic,
                        background = Palette.Elevated,
                        textColor = Color.White,
                        subColor = Palette.TextSecondary,
                        iconTint = Palette.Yellow,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenScreen(Screen.LocalFiles) },
                    )
                    CollectionTile(
                        title = "Сервер",
                        subtitle = if (subsonic.isConfigured) "Подключён" else "Не настроен",
                        icon = Icons.Rounded.Dns,
                        background = Palette.Elevated,
                        textColor = Color.White,
                        subColor = if (subsonic.isConfigured) Palette.Green else Palette.TextSecondary,
                        iconTint = Palette.Yellow,
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenScreen(Screen.ServerLibrary) },
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .liquidClickable(onClick = { onOpenScreen(Screen.Sources) })
                        .liquidGlass(
                            shape = RoundedCornerShape(18.dp),
                            fillAlpha = 0.40f,
                            borderAlpha = 0.28f,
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
                            text = "Источники и загрузка",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "SoundCloud, VK, Deezer, свой сервер и загрузка треков",
                            color = Palette.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Palette.TextSecondary,
                    )
                }
            }

            item {
                SectionHeader(
                    title = "Плейлисты",
                    subtitle = "Ваши собственные подборки",
                    actionText = "Создать",
                    onAction = { showCreate = true },
                )
            }

            if (playlists.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "У вас пока нет плейлистов. Создайте первый и добавляйте в него треки через меню «⋮».",
                            color = Palette.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .liquidClickable(onClick = { showCreate = true })
                                .liquidGlass(
                                    shape = RoundedCornerShape(50),
                                    fillAlpha = 0.36f,
                                    borderAlpha = 0.30f,
                                )
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Palette.Yellow, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Создать плейлист", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                items(playlists, key = { it.id }) { playlist ->
                    LocalPlaylistRow(
                        playlist = playlist,
                        onClick = { onOpenPlaylist(playlist.id) },
                        onRename = { renameTarget = playlist },
                        onDelete = { deleteTarget = playlist },
                    )
                }
            }

            if (history.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "История",
                        subtitle = "Недавно прослушанное",
                        actionText = "Очистить",
                        onAction = {
                            settings.clearHistory()
                            Toast.makeText(context, "История очищена", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(history.take(20), key = { _, t -> t.id }) { index, track ->
                            TrackCard(
                                track = track,
                                onClick = { player.playTracks(history, index) },
                                size = 134.dp,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        PlaylistNameDialog(
            title = "Новый плейлист",
            confirmText = "Создать",
            initialName = "",
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                val created = settings.createPlaylist(name)
                showCreate = false
                Toast.makeText(context, "Создан плейлист «${created.name}»", Toast.LENGTH_SHORT).show()
                onOpenPlaylist(created.id)
            },
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Переименовать плейлист",
            confirmText = "Сохранить",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                settings.renamePlaylist(target.id, name)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Удалить плейлист?",
            message = "Плейлист «${target.name}» будет удалён. Это действие нельзя отменить.",
            confirmText = "Удалить",
            onDismiss = { deleteTarget = null },
            onConfirm = {
                settings.deletePlaylist(target.id)
                deleteTarget = null
                Toast.makeText(context, "Плейлист удалён", Toast.LENGTH_SHORT).show()
            },
        )
    }
}

@Composable
private fun CollectionTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    background: Color,
    textColor: Color,
    subColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val isGold = background == Palette.Yellow
    val shape = RoundedCornerShape(18.dp)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .height(92.dp)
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
                        fillAlpha = 0.42f,
                        borderAlpha = 0.30f,
                        glow = 8.dp,
                        glowColor = Color.Black,
                    )
                }
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(24.dp))
        Column {
            Text(title, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, color = subColor, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun LocalPlaylistRow(
    playlist: LocalPlaylist,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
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
        CoverImage(
            url = playlist.tracks.firstOrNull()?.thumbnailUrl.orEmpty(),
            size = 56.dp,
            corner = 13.dp,
            sizePx = 300,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = tracksCountLabel(playlist.tracks.size),
                color = Palette.TextSecondary,
                fontSize = 12.sp,
            )
            playlist.tracks.firstOrNull()?.let { first ->
                Text(
                    text = first.artist,
                    color = Palette.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Действия с плейлистом", tint = Palette.TextSecondary)
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = Color(0xFF17171E),
            ) {
                DropdownMenuItem(
                    text = { Text("Переименовать", color = Color.White) },
                    onClick = {
                        menuOpen = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Удалить", color = Palette.Red) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    confirmText: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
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
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    placeholder = { Text("Название плейлиста") },
                    colors = darkFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена", color = Palette.TextSecondary)
                    }
                    TextButton(onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) onConfirm(trimmed)
                    }) {
                        Text(confirmText, color = Palette.Yellow, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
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
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(message, color = Palette.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена", color = Palette.TextSecondary)
                    }
                    TextButton(onClick = onConfirm) {
                        Text(confirmText, color = Palette.Red, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
