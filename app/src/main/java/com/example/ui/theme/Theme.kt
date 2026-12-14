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
data class LedgerSemanticColors(
    val udhar: Color,
    val udharBg: Color,
    val jama: Color,
    val jamaBg: Color,
    val lowStock: Color,
    val lowStockBg: Color,
    val emerald: Color,
    val saffron: Color,
    val stickyAmber: Color,
    val stickyMint: Color,
    val stickySky: Color,
    val stickyRose: Color,
    val isDark: Boolean
)

val LightLedgerColors = LedgerSemanticColors(
    udhar = UdharRedLight,
    udharBg = UdharRedBgLight,
    jama = JamaGreenLight,
    jamaBg = JamaGreenBgLight,
    lowStock = LowStockOrangeLight,
    lowStockBg = LowStockBgLight,
    emerald = EmeraldPrimary,
    saffron = SaffronGold,
    stickyAmber = StickyAmberLight,
    stickyMint = StickyMintLight,
    stickySky = StickySkyLight,
    stickyRose = StickyRoseLight,
    isDark = false
)

val DarkLedgerColors = LedgerSemanticColors(
    udhar = UdharRedDark,
    udharBg = UdharRedBgDark,
    jama = JamaGreenDark,
    jamaBg = JamaGreenBgDark,
    lowStock = LowStockOrangeDark,
    lowStockBg = LowStockBgDark,
    emerald = EmeraldPrimaryDark,
    saffron = SaffronGoldLight,
    stickyAmber = StickyAmberDark,
    stickyMint = StickyMintDark,
    stickySky = StickySkyDark,
    stickyRose = StickyRoseDark,
    isDark = true
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoft,
    onPrimaryContainer = EmeraldDeep,
    secondary = SaffronGold,
    onSecondary = Color.White,
    secondaryContainer = SaffronSoft,
    onSecondaryContainer = Color(0xFF451A03),
    tertiary = JamaGreenLight,
    onTertiary = Color.White,
    error = UdharRedLight,
    onError = Color.White,
    errorContainer = UdharRedBgLight,
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF042F2E),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldSoft,
    secondary = SaffronGoldLight,
    onSecondary = Color(0xFF2D1600),
    secondaryContainer = SaffronContainerDark,
    onSecondaryContainer = SaffronSoft,
    tertiary = JamaGreenDark,
    onTertiary = Color(0xFF052E16),
    error = UdharRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = UdharRedBgDark,
    onErrorContainer = Color(0xFFFECACA),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KiranaTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val ledgerColors = if (darkTheme) DarkLedgerColors else LightLedgerColors

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
