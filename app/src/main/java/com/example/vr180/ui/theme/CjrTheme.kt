package com.example.vr180.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vr180.R

/**
 * Design tokens do CJR VR: Dark, Minimal, Flat, Geometric & Technical.
 */
object CjrColors {
    val Background = Color(0xFF2E2D2D)
    val Surface = Color(0xFF363535)
    val SurfaceElevated = Color(0xFF3D3C3C)
    val SurfaceActive = Color(0xFF454444)
    val SurfaceDisabled = Color(0xFF303030)
    val LogoBacking = Color(0xFF222121)

    val Accent = Color(0xFFFFAC2B)
    val AccentPressed = Color(0xFFE09116)
    val AccentSubtle = Color(0x26FFAC2B)
    val OnAccent = Color(0xFF1A1919)

    val BorderStrong = Color(0xFF9E9E9E)
    val BorderSubtle = Color(0xFF4E4D4D)

    val TextPrimary = Color(0xFFF0F0F0)
    val TextSecondary = Color(0xFFBDBDBD)
    val TextDisabled = Color(0xFF666666)

    // Cores semânticas (não substituem o Accent)
    val Success = Color(0xFF4ADE80)
    val SuccessContainer = Color(0xFF25382B)
    val Warning = Color(0xFFF59E0B)
    val WarningContainer = Color(0xFF3D3222)
    val Error = Color(0xFFEF5350)
    val ErrorContainer = Color(0xFF3E2626)
    val Info = Color(0xFF4FC3F7)
    val InfoContainer = Color(0xFF23343D)
}

object CjrSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 20.dp
    val Xxl = 24.dp
    val Section = 32.dp
}

object CjrRadius {
    val None = 0.dp
    val Small = 2.dp
    val Default = 4.dp
}

object CjrMotion {
    const val Fast = 100
    const val Normal = 150
    const val Slow = 200
}

@OptIn(ExperimentalTextApi::class)
object CjrFonts {
    val Inter: FontFamily = FontFamily(
        Font(
            resId = R.font.inter_regular,
            weight = FontWeight.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(400)),
        ),
        Font(
            resId = R.font.inter_regular,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(500)),
        ),
        Font(
            resId = R.font.inter_regular,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
        Font(
            resId = R.font.inter_regular,
            weight = FontWeight.Bold,
            variationSettings = FontVariation.Settings(FontVariation.weight(700)),
        ),
    )

    val JetBrainsMono: FontFamily = FontFamily(
        Font(
            resId = R.font.jetbrains_mono_regular,
            weight = FontWeight.Normal,
            variationSettings = FontVariation.Settings(FontVariation.weight(400)),
        ),
        Font(
            resId = R.font.jetbrains_mono_regular,
            weight = FontWeight.Medium,
            variationSettings = FontVariation.Settings(FontVariation.weight(500)),
        ),
        Font(
            resId = R.font.jetbrains_mono_regular,
            weight = FontWeight.SemiBold,
            variationSettings = FontVariation.Settings(FontVariation.weight(600)),
        ),
    )

    val MonoBody = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = CjrColors.TextPrimary,
    )

    val MonoSmall = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = CjrColors.TextSecondary,
    )

    val MonoCaption = TextStyle(
        fontFamily = JetBrainsMono,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = CjrColors.TextSecondary,
    )
}

private val CjrColorScheme = darkColorScheme(
    primary = CjrColors.Accent,
    onPrimary = CjrColors.OnAccent,
    primaryContainer = CjrColors.SurfaceActive,
    onPrimaryContainer = CjrColors.Accent,
    secondary = CjrColors.TextSecondary,
    onSecondary = CjrColors.OnAccent,
    secondaryContainer = CjrColors.SurfaceElevated,
    onSecondaryContainer = CjrColors.TextPrimary,
    tertiary = CjrColors.Info,
    onTertiary = CjrColors.OnAccent,
    background = CjrColors.Background,
    onBackground = CjrColors.TextPrimary,
    surface = CjrColors.Surface,
    onSurface = CjrColors.TextPrimary,
    surfaceVariant = CjrColors.SurfaceElevated,
    onSurfaceVariant = CjrColors.TextSecondary,
    surfaceContainerLowest = CjrColors.Background,
    surfaceContainerLow = CjrColors.Surface,
    surfaceContainer = CjrColors.Surface,
    surfaceContainerHigh = CjrColors.SurfaceElevated,
    surfaceContainerHighest = CjrColors.SurfaceActive,
    outline = CjrColors.BorderStrong,
    outlineVariant = CjrColors.BorderSubtle,
    error = CjrColors.Error,
    onError = CjrColors.OnAccent,
    errorContainer = CjrColors.ErrorContainer,
    onErrorContainer = CjrColors.Error,
)

private val CjrTypography = Typography(
    // Título principal: 24px SemiBold
    headlineSmall = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    // Título de seção: 18px SemiBold
    titleLarge = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    // Subtítulo: 16px Medium
    titleMedium = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    // Card / item título: 14px SemiBold
    titleSmall = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    // Texto principal: 14px Regular
    bodyLarge = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    // Texto secundário: 12px Regular
    bodySmall = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    // Texto de botão: 14px Medium
    labelLarge = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    // Caption: 11px Regular
    labelSmall = TextStyle(
        fontFamily = CjrFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

private val CjrShapes = Shapes(
    extraSmall = RoundedCornerShape(CjrRadius.Small),
    small = RoundedCornerShape(CjrRadius.Default),
    medium = RoundedCornerShape(CjrRadius.Default),
    large = RoundedCornerShape(CjrRadius.Default),
    extraLarge = RoundedCornerShape(CjrRadius.Default),
)

@Composable
fun CjrVrTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CjrColorScheme,
        typography = CjrTypography,
        shapes = CjrShapes,
        content = content,
    )
}
