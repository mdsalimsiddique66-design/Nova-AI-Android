package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ShisDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = RoyalIndigo,
    onPrimaryContainer = StarWhite,
    secondary = AuroraCyan,
    onSecondary = MidnightVoid,
    secondaryContainer = CosmicElevated,
    onSecondaryContainer = SoftLavender,
    tertiary = GlowViolet,
    onTertiary = MidnightVoid,
    background = DeepNavy,
    onBackground = StarWhite,
    surface = SpaceNavy,
    onSurface = StarWhite,
    surfaceVariant = NebulaSurface,
    onSurfaceVariant = PeriwinkleMuted,
    surfaceContainerLowest = MidnightVoid,
    surfaceContainerLow = SpaceNavy,
    surfaceContainer = NebulaSurface,
    surfaceContainerHigh = CosmicElevated,
    surfaceContainerHighest = Color(0xFF25326B),
    outline = IndigoBorder,
    outlineVariant = Color(0xFF1E2854),
    error = CoralError,
    onError = MidnightVoid,
    errorContainer = CoralErrorDarkContainer,
    onErrorContainer = CoralErrorLightText,
)

private val ShisLightColorScheme = lightColorScheme(
    primary = LightPrimaryIndigo,
    onPrimary = Color.White,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondaryCyan,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceHigh,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightPrimaryViolet,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceLow,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceLow,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD6DDF2),
    outline = LightBorder,
    outlineVariant = Color(0xFFDDE3F4),
    error = LightError,
    onError = Color.White,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
)

private val ShisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Immutable
data class ShisExtendedColors(
    val isDark: Boolean,
    val userBubbleStart: Color,
    val userBubbleEnd: Color,
    val aiBubbleBackground: Color,
    val aiBubbleBorder: Color,
    val codeBlockBackground: Color,
    val codeBlockHeader: Color,
    val composerBackground: Color,
    val composerBorder: Color,
    val auroraTopGlow: Color,
    val auroraBottomGlow: Color,
    val accentGradientStart: Color,
    val accentGradientMid: Color,
    val accentGradientEnd: Color,
    val liveStatusDot: Color,
    val drawerBackground: Color,
    val cardGlassBackground: Color,
    val subtleText: Color,
) {
    val userBubbleBrush: Brush
        get() = Brush.linearGradient(listOf(userBubbleStart, userBubbleEnd))

    val accentBrush: Brush
        get() = Brush.linearGradient(listOf(accentGradientStart, accentGradientMid, accentGradientEnd))
}

private val DarkExtendedColors = ShisExtendedColors(
    isDark = true,
    userBubbleStart = Color(0xFF1D4ED8),
    userBubbleEnd = Color(0xFF7C3AED),
    aiBubbleBackground = Color(0xEB0B122E),
    aiBubbleBorder = Color(0x5A3B82F6),
    codeBlockBackground = Color(0xFF030716),
    codeBlockHeader = Color(0xFF0E173A),
    composerBackground = Color(0xF20B122E),
    composerBorder = Color(0x664F7BFF),
    auroraTopGlow = Color(0x472563EB),
    auroraBottomGlow = Color(0x3D8B5CF6),
    accentGradientStart = ElectricBlue,
    accentGradientMid = Color(0xFF6366F1),
    accentGradientEnd = GlowViolet,
    liveStatusDot = EmeraldLive,
    drawerBackground = Color(0xFF030717),
    cardGlassBackground = Color(0xD40C1433),
    subtleText = SlateSubtle,
)

private val LightExtendedColors = ShisExtendedColors(
    isDark = false,
    userBubbleStart = Color(0xFF1D4ED8),
    userBubbleEnd = Color(0xFF6D28D9),
    aiBubbleBackground = Color(0xFFFFFFFF),
    aiBubbleBorder = Color(0xFFCBD4EE),
    codeBlockBackground = Color(0xFF0F172A),
    codeBlockHeader = Color(0xFF1E293B),
    composerBackground = Color(0xFFFFFFFF),
    composerBorder = Color(0xFFBDC7E8),
    auroraTopGlow = Color(0x242563EB),
    auroraBottomGlow = Color(0x207C3AED),
    accentGradientStart = Color(0xFF1D4ED8),
    accentGradientMid = Color(0xFF4F46E5),
    accentGradientEnd = Color(0xFF7C3AED),
    liveStatusDot = Color(0xFF059669),
    drawerBackground = Color(0xFFF6F8FE),
    cardGlassBackground = Color(0xF5FFFFFF),
    subtleText = Color(0xFF64748B),
)

val LocalShisColors = staticCompositionLocalOf { DarkExtendedColors }

@Composable
fun ShisAiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) ShisDarkColorScheme else ShisLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalShisColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShisTypography,
            shapes = ShisShapes,
            content = content,
        )
    }
}
