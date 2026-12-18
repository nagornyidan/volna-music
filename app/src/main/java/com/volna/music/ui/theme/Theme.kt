package com.volna.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.volna.music.R

/** Classic "black + yellow" Yandex Music palette. */
object Palette {
    val Yellow = Color(0xFFFFCC00)
    val YellowDeep = Color(0xFFFFB300)
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF141416)
    val Card = Color(0xFF1C1C1F)
    val Elevated = Color(0xFF232326)
    val Field = Color(0xFF161618)
    val Stroke = Color(0xFF2E2E33)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF9B9BA1)
    val Red = Color(0xFFFF5A5F)
    val Green = Color(0xFF4CD964)
}

private val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_black, FontWeight.Black),
)

private val VolnaColorScheme = darkColorScheme(
    primary = Palette.Yellow,
    onPrimary = Color.Black,
    secondary = Palette.Yellow,
    onSecondary = Color.Black,
    background = Palette.Bg,
    onBackground = Color.White,
    surface = Palette.Surface,
    onSurface = Color.White,
    surfaceVariant = Palette.Card,
    onSurfaceVariant = Palette.TextSecondary,
    outline = Palette.Stroke,
    error = Palette.Red,
    onError = Color.White,
)

private val DefaultTypography = Typography()

private val VolnaTypography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = InterFamily),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = InterFamily),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = InterFamily),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = InterFamily),
    headlineMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = InterFamily),
    titleLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = InterFamily),
    bodyLarge = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = InterFamily),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = InterFamily),
    labelSmall = TextStyle(
        fontFamily = InterFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun VolnaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VolnaColorScheme,
        typography = VolnaTypography,
        content = content,
    )
}
