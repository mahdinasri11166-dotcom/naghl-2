package com.offlineshare.ui.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offlineshare.utils.LocaleHelper

object NaghlColors {
    val Primary = Color(0xFF1A73E8)
    val PrimaryDeep = Color(0xFF0B3D91)
    val PrimarySoft = Color(0xFFD2E3FC)
    val Accent = Color(0xFF00BFA5)
    val AccentDeep = Color(0xFF00897B)
    val Orange = Color(0xFFFF8A65)
    val Purple = Color(0xFF7E57C2)
    val Background = Color(0xFFF3F6FB)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF0F172A)
    val Muted = Color(0xFF5B6B7C)
    val HeroBrush = Brush.linearGradient(
        listOf(Color(0xFF0A2F6E), Color(0xFF1565C0), Color(0xFF00A3A1))
    )
    val SoftShadow = Color(0x1A0F172A)
    val CardSend = listOf(Color(0xFFE8F1FE), Color(0xFFD2E3FC))
    val CardReceive = listOf(Color(0xFFE0F7F4), Color(0xFFB2DFDB))
    val CardMeta = listOf(Color(0xFFFFF4E5), Color(0xFFFFE0B2))
    val CardSettings = listOf(Color(0xFFF3E8FF), Color(0xFFE1BEE7))
}

private val LightColors = lightColorScheme(
    primary = NaghlColors.Primary,
    onPrimary = Color.White,
    secondary = NaghlColors.Accent,
    onSecondary = Color.White,
    background = NaghlColors.Background,
    onBackground = NaghlColors.Ink,
    surface = NaghlColors.Surface,
    onSurface = NaghlColors.Ink,
    primaryContainer = NaghlColors.PrimarySoft,
    secondaryContainer = Color(0xFFB2DFDB),
    surfaceVariant = Color(0xFFEEF2F7),
    outline = Color(0xFFCBD5E1)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4F8),
    onPrimary = Color(0xFF062E6F),
    secondary = NaghlColors.Accent,
    background = Color(0xFF0B1220),
    surface = Color(0xFF152033),
    onBackground = Color(0xFFE8EAED),
    onSurface = Color(0xFFE8EAED),
    primaryContainer = Color(0xFF1E3A5F),
    secondaryContainer = Color(0xFF004D40)
)

/** Clear hierarchy + comfortable line height for FA/AR readability. */
private val AppTypography = Typography(
    displayLarge = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp,
        fontFamily = FontFamily.SansSerif, letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 20.sp,
        letterSpacing = 0.2.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp
    )
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun NaghlTheme(
    rtl: Boolean,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val direction = if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

fun isRtlFromTag(tag: String): Boolean = LocaleHelper.isRtlLanguage(tag)
