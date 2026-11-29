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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class TradeProExtendedColors(
    val bullish: Color,
    val bullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val warning: Color,
    val info: Color,
    val cardBackground: Color,
    val secondaryBackground: Color,
    val elevatedSurface: Color,
    val border: Color,
    val chartGrid: Color,
    val textSecondary: Color
)

val DarkTradeProColors = TradeProExtendedColors(
    bullish = BullishGreen,
    bullishContainer = BullishGreenMuted,
    bearish = BearishRed,
    bearishContainer = BearishRedMuted,
    warning = WarningAmber,
    info = InfoCyan,
    cardBackground = DarkCardBackground,
    secondaryBackground = DarkSecondaryBackground,
    elevatedSurface = DarkSurfaceElevated,
    border = DarkBorder,
    chartGrid = DarkChartGrid,
    textSecondary = DarkTextSecondary
)

val LightTradeProColors = TradeProExtendedColors(
    bullish = Color(0xFF00996B),
    bullishContainer = Color(0x1F00996B),
    bearish = Color(0xFFD92638),
    bearishContainer = Color(0x1FD92638),
    warning = Color(0xFFD97706),
    info = Color(0xFF0284C7),
    cardBackground = LightCardBackground,
    secondaryBackground = LightSecondaryBackground,
    elevatedSurface = LightSurfaceElevated,
    border = LightBorder,
    chartGrid = LightChartGrid,
    textSecondary = LightTextSecondary
)

val LocalTradeProColors = staticCompositionLocalOf { DarkTradeProColors }

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1A3478),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = BullishGreen,
    onSecondary = Color(0xFF021F15),
    secondaryContainer = Color(0xFF093628),
    onSecondaryContainer = Color(0xFFB4F8DF),
    tertiary = IndicatorPurple,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSecondaryBackground,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCardBackground,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkChartGrid,
    error = BearishRed,
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = PrimaryAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF0E296B),
    secondary = Color(0xFF00996B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCardBackground,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSecondaryBackground,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightChartGrid,
    error = Color(0xFFD92638),
    onError = Color.White
)

val TradeProShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TradeProTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkTradeProColors else LightTradeProColors

    CompositionLocalProvider(LocalTradeProColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TradeProShapes,
            content = content
        )
    }
}

object TradeProThemeTokens {
    val colors: TradeProExtendedColors
        @Composable
        get() = LocalTradeProColors.current
}
