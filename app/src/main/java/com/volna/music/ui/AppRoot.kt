package com.volna.music.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.volna.music.data.AppGraph
import com.volna.music.data.PlaylistCard
import com.volna.music.data.Track
import com.volna.music.player.PlayerViewModel

@Composable
fun AppRoot() {
    val vm: MainViewModel = viewModel()
    val player: PlayerViewModel = viewModel()
    val settings = AppGraph.settings
    val context = LocalContext.current
    val liked by settings.liked.collectAsState()
    val likedIds = remember(liked) { liked.map { it.id }.toSet() }
    var addTrack by remember { mutableStateOf<Track?>(null) }

    // Android 13+: ask for the notification permission so the playback
    // notification (with controls) can be displayed.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val errorMessage = player.errorMessage
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
            player.clearError()
        }
    }

    BackHandler(enabled = vm.playerOpen || vm.stack.size > 1) {
        vm.back()
    }

    val openCard: (PlaylistCard) -> Unit = { card ->
        if (card.url.isNotBlank()) {
            vm.navigate(Screen.RemotePlaylist(card.url, card.title, card.author, card.thumbnailUrl))
        }
    }

    CompositionLocalProvider(
        LocalLikedIds provides likedIds,
        LocalAddToPlaylist provides { track -> addTrack = track },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF050508)),
        ) {
            LiquidBackdrop(modifier = Modifier.matchParentSize())
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (val screen = vm.current) {
                        Screen.Home -> HomeScreen(
                            vm = vm,
                            onOpenSettings = { vm.navigate(Screen.Settings) },
                        )

                        Screen.Search -> SearchScreen(vm = vm)

                        Screen.Collection -> CollectionScreen(
                            onOpenPlaylist = { id -> vm.navigate(Screen.LocalPlaylistScreen(id)) },
                            onOpenScreen = { target -> vm.navigate(target) },
                            onOpenSettings = { vm.navigate(Screen.Settings) },
                        )

                        is Screen.RemotePlaylist -> RemotePlaylistScreen(
                            screen = screen,
                            onBack = { vm.back() },
                        )

                        is Screen.LocalPlaylistScreen -> LocalPlaylistScreen(
                            id = screen.id,
                            onBack = { vm.back() },
                        )

                        is Screen.Artist -> ArtistScreen(
                            screen = screen,
                            onBack = { vm.back() },
                            onOpenCard = openCard,
                        )

                        is Screen.Category -> CategoryScreen(
                            screen = screen,
                            onBack = { vm.back() },
                            onOpenCard = openCard,
                        )

                        is Screen.Mix -> MixScreen(
                            title = screen.title,
                            subtitle = screen.subtitle,
                            query = screen.query,
                            onBack = { vm.back() },
                        )

                        Screen.Sources -> SourcesScreen(
                            onBack = { vm.back() },
                            onNavigate = { target -> vm.navigate(target) },
                        )

                        Screen.ServerLibrary -> ServerLibraryScreen(
                            onBack = { vm.back() },
                            onOpenAlbum = { album ->
                                vm.navigate(
                                    Screen.ServerAlbum(
                                        id = album.id,
                                        title = album.name,
                                        artist = album.artist,
                                        coverUrl = album.coverUrl,
                                    )
                                )
                            },
                            onOpenSources = { vm.navigate(Screen.Sources) },
                        )

                        is Screen.ServerAlbum -> ServerAlbumScreen(
                            screen = screen,
                            onBack = { vm.back() },
                        )

                        Screen.LocalFiles -> LocalFilesScreen(onBack = { vm.back() })

                        Screen.VkLibrary -> VkLibraryScreen(
                            onBack = { vm.back() },
                            onOpenSources = { vm.navigate(Screen.Sources) },
                        )

                        Screen.Settings -> SettingsScreen(
                            onBack = { vm.back() },
                            onOpenSources = { vm.navigate(Screen.Sources) },
                        )
                    }
                }

                if (player.currentTrack != null && !vm.playerOpen) {
                    MiniPlayer(
                        player = player,
                        onOpen = { vm.openPlayer() },
                        modifier = if (vm.stack.size == 1) Modifier else Modifier.navigationBarsPadding(),
                    )
                }

                if (vm.stack.size == 1) {
                    BottomBar(
                        current = vm.current,
                        onSelect = { tab -> vm.selectTab(tab) },
                    )
                }
            }

            AnimatedVisibility(
                visible = vm.playerOpen,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                ) {
                    LiquidBackdrop(
                        modifier = Modifier.matchParentSize(),
                        intense = true,
                    )
                    PlayerScreen(
                        player = player,
                        onClose = { vm.closePlayer() },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        addTrack?.let { track ->
            AddToPlaylistDialog(
                track = track,
                onDismiss = { addTrack = null },
            )
        }
    }
}

@Composable
private fun BottomBar(current: Screen, onSelect: (Screen) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(31.dp),
                    fillAlpha = 0.52f,
                    borderAlpha = 0.34f,
                    glow = 12.dp,
                    glowColor = Color.Black,
                )
                .padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomTab(
                label = "Главная",
                icon = Icons.Rounded.Home,
                selected = current == Screen.Home,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(Screen.Home) },
            )
            BottomTab(
                label = "Поиск",
                icon = Icons.Rounded.Search,
                selected = current == Screen.Search,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(Screen.Search) },
            )
            BottomTab(
                label = "Коллекция",
                icon = Icons.Rounded.LibraryMusic,
                selected = current == Screen.Collection,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(Screen.Collection) },
            )
        }
    }
}

@Composable
private fun BottomTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val active by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "bottomTabActive",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .liquidClickable(
                interactionSource = interaction,
                pressedScale = 0.94f,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (active > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        alpha = active
                        val s = 0.86f + 0.14f * active
                        scaleX = s
                        scaleY = s
                    }
                    .liquidGold(RoundedCornerShape(25.dp), glow = 6.dp),
            )
        }
        val contentColor = lerp(Color.White.copy(alpha = 0.74f), Color.Black, active)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(23.dp),
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}
