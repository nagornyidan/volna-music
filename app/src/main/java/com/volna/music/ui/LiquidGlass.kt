package com.volna.music.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.volna.music.ui.theme.Palette

/**
 * Liquid-Glass visual language (inspired by iOS 26 / QWEA0 Liquid-Glass-Android)
 * implemented natively in Jetpack Compose: translucent tinted panels, a bright
 * refractive rim, soft specular highlights and tactile press scaling.
 *
 * The QWEA0 library itself is a View/XML library that explicitly recommends
 * Compose apps to render glass natively, so no AndroidView wrapper is used.
 */
object GlassTokens {
    val PanelTint = Color(0xFF0C0C12)
    val DialogTint = Color(0xFF13131A)
    val GoldTop = Color(0xFFFFED9A)
    val GoldMid = Color(0xFFFFD21A)
    val GoldBottom = Color(0xFFFFB300)
    val CoolGlow = Color(0xFF3B4BFF)
    val TealGlow = Color(0xFF00BFA6)
}

/** Full-screen dark backdrop with saturated liquid colour blobs behind the glass. */
@Composable
fun LiquidBackdrop(
    modifier: Modifier = Modifier,
    intense: Boolean = false,
) {
    // Slow organic drift so the colour pools feel like moving liquid.
    val transition = rememberInfiniteTransition(label = "liquidBackdrop")
    val driftX by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 17000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "driftX",
    )
    val driftY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 23000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "driftY",
    )
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val maxDim = w.coerceAtLeast(h).coerceAtLeast(1f)
        val warm = if (intense) 0.36f else 0.27f
        val cool = if (intense) 0.26f else 0.19f

        drawRect(
            Brush.verticalGradient(
                listOf(Color(0xFF0B0B11), Color(0xFF050508), Color(0xFF020203)),
            ),
        )
        drawGlow(w, h, maxDim, 0.06f + driftX * 0.05f, 0.04f + driftY * 0.04f, 0.86f, Color(0xFFFFB300), warm)
        drawGlow(w, h, maxDim, 1.04f - driftY * 0.05f, 0.22f + driftX * 0.06f, 0.74f, GlassTokens.CoolGlow, cool)
        drawGlow(w, h, maxDim, 0.00f + driftY * 0.04f, 0.84f - driftX * 0.05f, 0.68f, GlassTokens.TealGlow, cool * 0.95f)
        drawGlow(w, h, maxDim, 0.98f - driftX * 0.04f, 0.98f - driftY * 0.05f, 0.78f, Color(0xFFFF9A00), warm * 0.95f)
        drawGlow(w, h, maxDim, 0.58f + driftY * 0.06f, 0.52f + driftX * 0.05f, 0.52f, Color(0xFF8C4DFF), cool * 0.42f)

        // Soft diagonal glass light sweep + bottom vignette for text contrast.
        drawRect(
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.055f),
                    Color.Transparent,
                    Color.White.copy(alpha = 0.025f),
                ),
                start = Offset(0f, 0f),
                end = Offset(w, h * 0.78f),
            ),
        )
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.14f),
                0.35f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.46f),
            ),
        )
    }
}

private fun DrawScope.drawGlow(
    w: Float,
    h: Float,
    maxDim: Float,
    centerX: Float,
    centerY: Float,
    radiusFactor: Float,
    color: Color,
    alpha: Float,
) {
    val center = Offset(w * centerX, h * centerY)
    val radius = maxDim * radiusFactor
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = alpha),
                color.copy(alpha = alpha * 0.32f),
                Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * Translucent frosted panel with a refractive rim drawn above its content,
 * so covers/images stay crisp while the rim, sheen and tint unify the surface.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    tint: Color = GlassTokens.PanelTint,
    fillAlpha: Float = 0.46f,
    borderAlpha: Float = 0.30f,
    glow: Dp = 0.dp,
    glowColor: Color = Palette.Yellow,
    sheen: Float = 1f,
): Modifier {
    val shadowModifier = if (glow > 0.dp) {
        Modifier.shadow(
            elevation = glow,
            shape = shape,
            clip = false,
            ambientColor = glowColor.copy(alpha = 0.34f),
            spotColor = glowColor.copy(alpha = 0.44f),
        )
    } else {
        Modifier
    }
    return this
        .then(shadowModifier)
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val maxDim = size.maxDimension.coerceAtLeast(1f)
            val baseBrush = Brush.verticalGradient(
                0f to tint.copy(alpha = (fillAlpha + 0.10f).coerceIn(0f, 0.94f)),
                0.45f to tint.copy(alpha = (fillAlpha * 0.92f).coerceIn(0f, 0.94f)),
                1f to tint.copy(alpha = (fillAlpha + 0.05f).coerceIn(0f, 0.94f)),
            )
            val sheenBrush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.19f * sheen),
                0.30f to Color.White.copy(alpha = 0.05f * sheen),
                0.66f to Color.Transparent,
                1f to Color.White.copy(alpha = 0.055f * sheen),
            )
            val highlightBrush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.14f * sheen),
                    Color.White.copy(alpha = 0.03f * sheen),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.16f, 0f),
                radius = maxDim * 0.86f,
            )
            val depthBrush = Brush.verticalGradient(
                0.58f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.30f),
            )
            val rimBrush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = (borderAlpha * 1.95f).coerceIn(0f, 1f)),
                0.32f to Color.White.copy(alpha = (borderAlpha * 0.68f).coerceIn(0f, 1f)),
                0.70f to Color.White.copy(alpha = (borderAlpha * 0.24f).coerceIn(0f, 1f)),
                1f to Color.White.copy(alpha = (borderAlpha * 0.52f).coerceIn(0f, 1f)),
            )
            val rimStroke = Stroke(width = 1.dp.toPx())
            onDrawWithContent {
                drawOutline(outline, baseBrush)
                drawOutline(outline, sheenBrush)
                drawOutline(outline, highlightBrush)
                drawOutline(outline, depthBrush)
                drawContent()
                drawOutline(outline, rimBrush, style = rimStroke)
            }
        }
}

/** Glossy "liquid gold" glass used for primary actions and selected states. */
fun Modifier.liquidGold(
    shape: Shape = RoundedCornerShape(50),
    glow: Dp = 12.dp,
    glowColor: Color = Palette.Yellow,
): Modifier {
    val shadowModifier = if (glow > 0.dp) {
        Modifier.shadow(
            elevation = glow,
            shape = shape,
            clip = false,
            ambientColor = glowColor.copy(alpha = 0.38f),
            spotColor = glowColor.copy(alpha = 0.50f),
        )
    } else {
        Modifier
    }
    return this
        .then(shadowModifier)
        .clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val maxDim = size.maxDimension.coerceAtLeast(1f)
            val baseBrush = Brush.linearGradient(
                colors = listOf(
                    GlassTokens.GoldTop,
                    GlassTokens.GoldMid,
                    GlassTokens.GoldBottom,
                ),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            )
            val glossBrush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.40f),
                0.34f to Color.White.copy(alpha = 0.08f),
                0.62f to Color.Transparent,
                1f to Color(0xFF8A4E00).copy(alpha = 0.30f),
            )
            val highlightBrush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.62f),
                    Color.White.copy(alpha = 0.10f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.24f, 0f),
                radius = maxDim * 0.74f,
            )
            val rimBrush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.94f),
                0.34f to Color.White.copy(alpha = 0.32f),
                0.74f to Color.White.copy(alpha = 0.14f),
                1f to Color(0xFF8A5600).copy(alpha = 0.55f),
            )
            val rimStroke = Stroke(width = 1.2.dp.toPx())
            onDrawWithContent {
                drawOutline(outline, baseBrush)
                drawOutline(outline, highlightBrush)
                drawOutline(outline, glossBrush)
                drawContent()
                drawOutline(outline, rimBrush, style = rimStroke)
            }
        }
}

/** Clickable with a springy scale-down "liquid" press feedback and no ripple. */
@Composable
fun Modifier.liquidClickable(
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
    pressedScale: Float = 0.96f,
    onClick: () -> Unit,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "liquidPress",
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick,
        )
}

/** Round glass icon button (replaces bare Material IconButtons in chrome). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp,
    tint: Color = Color.White,
    enabled: Boolean = true,
    gold: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .liquidClickable(
                interactionSource = interaction,
                enabled = enabled,
                pressedScale = 0.92f,
                onClick = onClick,
            )
            .then(
                if (gold) {
                    Modifier.liquidGold(CircleShape, glow = 8.dp)
                } else {
                    Modifier.liquidGlass(CircleShape, fillAlpha = 0.40f, borderAlpha = 0.34f)
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Glass pill chip: glossy gold when selected, frosted dark glass otherwise. */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .height(34.dp)
            .liquidClickable(
                interactionSource = interaction,
                enabled = enabled,
                pressedScale = 0.95f,
                onClick = onClick,
            )
            .then(
                if (selected) {
                    Modifier.liquidGold(RoundedCornerShape(50), glow = 6.dp)
                } else {
                    Modifier.liquidGlass(RoundedCornerShape(50), fillAlpha = 0.34f, borderAlpha = 0.30f)
                }
            )
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.Black else Color.White,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = if (selected) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Full-width glass card with optional clickable press and inner padding. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    fillAlpha: Float = 0.40f,
    borderAlpha: Float = 0.28f,
    glow: Dp = 0.dp,
    glowColor: Color = Color.Black,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    var m = modifier.fillMaxWidth()
    if (onClick != null) {
        m = m.liquidClickable(
            interactionSource = interaction,
            pressedScale = 0.985f,
            onClick = onClick,
        )
    }
    Column(
        modifier = m
            .liquidGlass(
                shape = shape,
                fillAlpha = fillAlpha,
                borderAlpha = borderAlpha,
                glow = glow,
                glowColor = glowColor,
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Frosted glass modal dialog used for playlist pickers and confirmations. */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(
                    shape = RoundedCornerShape(26.dp),
                    tint = GlassTokens.DialogTint,
                    fillAlpha = 0.84f,
                    borderAlpha = 0.38f,
                    glow = 16.dp,
                    glowColor = Color.Black,
                )
                .padding(20.dp),
            content = content,
        )
    }
}
