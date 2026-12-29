package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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

enum class AppThemeStyle(
    val displayName: String,
    val displayNameHi: String,
    val previewPrimary: Color,
    val previewDarkEnd: Color,
    val previewSecondary: Color,
    val darkPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightBackground: Color,
    val lightSurfaceVariant: Color,
    val darkBackground: Color,
    val darkSurface: Color,
    val darkSurfaceVariant: Color,
    val darkOutline: Color,
    val darkPrimaryContainer: Color
) {
    EMERALD(
        displayName = "Emerald",
        displayNameHi = "रॉयल हरा",
        previewPrimary = Color(0xFF0A5C4E),
        previewDarkEnd = Color(0xFF063B32),
        previewSecondary = Color(0xFFC77708),
        darkPrimary = Color(0xFF2DD4BF),
        lightPrimaryContainer = Color(0xFFD9F3EC),
        lightOnPrimaryContainer = Color(0xFF063B32),
        lightBackground = Color(0xFFF7F6F2),
        lightSurfaceVariant = Color(0xFFEEECE5),
        darkBackground = Color(0xFF091110),
        darkSurface = Color(0xFF121D1B),
        darkSurfaceVariant = Color(0xFF1A2A27),
        darkOutline = Color(0xFF263B36),
        darkPrimaryContainer = Color(0xFF103731)
    ),
    SAFFRON(
        displayName = "Saffron",
        displayNameHi = "केसरिया",
        previewPrimary = Color(0xFFC2410C),
        previewDarkEnd = Color(0xFF7C2D12),
        previewSecondary = Color(0xFF0F766E),
        darkPrimary = Color(0xFFFB923C),
        lightPrimaryContainer = Color(0xFFFFEDD5),
        lightOnPrimaryContainer = Color(0xFF7C2D12),
        lightBackground = Color(0xFFFBF7F2),
        lightSurfaceVariant = Color(0xFFF3ECE2),
        darkBackground = Color(0xFF140D09),
        darkSurface = Color(0xFF1F1611),
        darkSurfaceVariant = Color(0xFF2A1E17),
        darkOutline = Color(0xFF423026),
        darkPrimaryContainer = Color(0xFF431E0C)
    ),
    SAPPHIRE(
        displayName = "Sapphire",
        displayNameHi = "शाही नीला",
        previewPrimary = Color(0xFF1E40AF),
        previewDarkEnd = Color(0xFF1E3A8A),
        previewSecondary = Color(0xFFD97706),
        darkPrimary = Color(0xFF60A5FA),
        lightPrimaryContainer = Color(0xFFDBEAFE),
        lightOnPrimaryContainer = Color(0xFF1E3A8A),
        lightBackground = Color(0xFFF4F6FB),
        lightSurfaceVariant = Color(0xFFE7ECF6),
        darkBackground = Color(0xFF0A0E17),
        darkSurface = Color(0xFF131926),
        darkSurfaceVariant = Color(0xFF1C2538),
        darkOutline = Color(0xFF2A3652),
        darkPrimaryContainer = Color(0xFF172B5E)
    ),
    BURGUNDY(
        displayName = "Burgundy",
        displayNameHi = "मैरून गोल्ड",
        previewPrimary = Color(0xFF881337),
        previewDarkEnd = Color(0xFF4C0519),
        previewSecondary = Color(0xFFB45309),
        darkPrimary = Color(0xFFFB7185),
        lightPrimaryContainer = Color(0xFFFFE4E6),
        lightOnPrimaryContainer = Color(0xFF4C0519),
        lightBackground = Color(0xFFFAF5F6),
        lightSurfaceVariant = Color(0xFFF2E8EA),
        darkBackground = Color(0xFF140A0D),
        darkSurface = Color(0xFF211216),
        darkSurfaceVariant = Color(0xFF2D191F),
        darkOutline = Color(0xFF452831),
        darkPrimaryContainer = Color(0xFF471022)
    ),
    TEAL_OCEAN(
        displayName = "Ocean",
        displayNameHi = "नील सागर",
        previewPrimary = Color(0xFF0E7490),
        previewDarkEnd = Color(0xFF155E75),
        previewSecondary = Color(0xFFC2410C),
        darkPrimary = Color(0xFF22D3EE),
        lightPrimaryContainer = Color(0xFFCFFAFE),
        lightOnPrimaryContainer = Color(0xFF155E75),
        lightBackground = Color(0xFFF2F8F9),
        lightSurfaceVariant = Color(0xFFE3EFF2),
        darkBackground = Color(0xFF081215),
        darkSurface = Color(0xFF101F24),
        darkSurfaceVariant = Color(0xFF182D33),
        darkOutline = Color(0xFF23424A),
        darkPrimaryContainer = Color(0xFF0D3642)
    ),
    SLATE(
        displayName = "Graphite",
        displayNameHi = "क्लासिक स्लेट",
        previewPrimary = Color(0xFF334155),
        previewDarkEnd = Color(0xFF0F172A),
        previewSecondary = Color(0xFF059669),
        darkPrimary = Color(0xFFCBD5E1),
        lightPrimaryContainer = Color(0xFFE2E8F0),
        lightOnPrimaryContainer = Color(0xFF0F172A),
        lightBackground = Color(0xFFF5F6F8),
        lightSurfaceVariant = Color(0xFFE9ECF0),
        darkBackground = Color(0xFF0B0E14),
        darkSurface = Color(0xFF141821),
        darkSurfaceVariant = Color(0xFF1F2532),
        darkOutline = Color(0xFF313B4E),
        darkPrimaryContainer = Color(0xFF243044)
    );

    companion object {
        fun fromName(name: String?): AppThemeStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: EMERALD
    }
}

@Immutable
data class LedgerSemanticColors(
    val udhar: Color,
    val udharBg: Color,
    val jama: Color,
    val jamaBg: Color,
    val lowStock: Color,
    val lowStockBg: Color,
    val emerald: Color,
    val heroEnd: Color,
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
    heroEnd = EmeraldDeep,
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
    heroEnd = EmeraldDeep,
    saffron = SaffronGoldLight,
    stickyAmber = StickyAmberDark,
    stickyMint = StickyMintDark,
    stickySky = StickySkyDark,
    stickyRose = StickyRoseDark,
    isDark = true
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerColors }

private fun buildLightScheme(style: AppThemeStyle): ColorScheme = lightColorScheme(
    primary = style.previewPrimary,
    onPrimary = Color.White,
    primaryContainer = style.lightPrimaryContainer,
    onPrimaryContainer = style.lightOnPrimaryContainer,
    secondary = style.previewSecondary,
    onSecondary = Color.White,
    secondaryContainer = style.previewSecondary.copy(alpha = 0.14f),
    onSecondaryContainer = Color(0xFF2D1600),
    tertiary = JamaGreenLight,
    onTertiary = Color.White,
    error = UdharRedLight,
    onError = Color.White,
    errorContainer = UdharRedBgLight,
    onErrorContainer = Color(0xFF7F1D1D),
    background = style.lightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = style.lightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline
)

private fun buildDarkScheme(style: AppThemeStyle): ColorScheme = darkColorScheme(
    primary = style.darkPrimary,
    onPrimary = Color(0xFF0A0F0E),
    primaryContainer = style.darkPrimaryContainer,
    onPrimaryContainer = style.lightPrimaryContainer,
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
    background = style.darkBackground,
    onBackground = DarkOnSurface,
    surface = style.darkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = style.darkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = style.darkOutline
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
    themeStyle: AppThemeStyle = AppThemeStyle.EMERALD,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) buildDarkScheme(themeStyle) else buildLightScheme(themeStyle)
    val baseLedger = if (darkTheme) DarkLedgerColors else LightLedgerColors
    val ledgerColors = baseLedger.copy(
        emerald = if (darkTheme) themeStyle.darkPrimary else themeStyle.previewPrimary,
        heroEnd = themeStyle.previewDarkEnd,
        saffron = if (darkTheme) SaffronGoldLight else themeStyle.previewSecondary
    )

    CompositionLocalProvider(LocalLedgerColors provides ledgerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
