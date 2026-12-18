package com.volna.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.volna.music.player.PlayerViewModel
import com.volna.music.ui.theme.Palette
import kotlinx.coroutines.delay

@Composable
fun MiniPlayer(
    player: PlayerViewModel,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = player.currentTrack ?: return
    var progress by remember { mutableStateOf(0f) }

    LaunchedEffect(track.id, player.isPlaying, player.durationMs) {
        while (true) {
            val duration = player.durationMs
            val position = player.currentPosition()
            progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            delay(500)
        }
    }

    val shape = RoundedCornerShape(22.dp)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidClickable(
                    interactionSource = interaction,
                    pressedScale = 0.988f,
                    onClick = onOpen,
                )
                .liquidGlass(
                    shape = shape,
                    fillAlpha = 0.52f,
                    borderAlpha = 0.34f,
                    glow = 10.dp,
                    glowColor = Color.Black,
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(2.5.dp)
                        .background(Palette.Yellow),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(url = track.thumbnailUrl, size = 44.dp, corner = 11.dp, sizePx = 200)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = track.artist,
                        color = Palette.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (player.isBuffering) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .liquidGold(CircleShape, glow = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.2.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                } else {
                    GlassIconButton(
                        icon = if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (player.isPlaying) "Пауза" else "Слушать",
                        onClick = { player.togglePlayPause() },
                        size = 42.dp,
                        iconSize = 24.dp,
                        tint = Color.Black,
                        gold = true,
                    )
                }
                Spacer(Modifier.width(6.dp))
                GlassIconButton(
                    icon = Icons.Rounded.SkipNext,
                    contentDescription = "Следующий трек",
                    onClick = { player.next() },
                    size = 40.dp,
                    iconSize = 22.dp,
                )
            }
        }
    }
}
