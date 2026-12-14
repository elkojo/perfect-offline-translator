package app.offlinetranslator.ui

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape

enum class AppThemeMode(val id: String) {
    CARBON("carbon"),
    SNOW("snow"),
    CYPHERPUNK("cypherpunk");

    companion object {
        fun fromId(raw: String?): AppThemeMode = when (raw?.lowercase()?.trim()) {
            "snow", "light" -> SNOW
            "cypherpunk", "neon", "neon_cypherpunk" -> CYPHERPUNK
            else -> CARBON
        }
    }
}

@Immutable
data class AppThemeExtras(
    val mode: AppThemeMode,
    val isDark: Boolean,
    val cardBorder: Color,
    val accentBorder: Color,
    val subtleSurface: Color,
    val statusGreen: Color,
    val donateAccent: Color,
    val liveAccent: Color,
    val monoAccent: Boolean,
    val cardRadiusDp: Int,
)

val LocalAppThemeExtras = staticCompositionLocalOf {
    AppThemeExtras(
        mode = AppThemeMode.CARBON,
        isDark = true,
        cardBorder = Color(0xFF262626),
        accentBorder = Color(0xFFFFFFFF),
        subtleSurface = Color(0xFF121212),
        statusGreen = Color(0xFF22C55E),
        donateAccent = Color(0xFFF59E0B),
        liveAccent = Color(0xFFFFFFFF),
        monoAccent = false,
        cardRadiusDp = 16,
    )
}

// 1) CARBON: Pure OLED pitch black (#000000) with crisp stark white text (#FFFFFF)
private val CarbonColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1F1F1F),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFD4D4D8),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF18181B),
    onSecondaryContainer = Color(0xFFFAFAFA),
    tertiary = Color(0xFFA1A1AA),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF141414),
    onSurfaceVariant = Color(0xFFB3B3B8),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainerHigh = Color(0xFF1A1A1A),
    outline = Color(0xFF2E2E32),
    outlineVariant = Color(0xFF1E1E22),
    error = Color(0xFFFF5A5F),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3B0D11),
    onErrorContainer = Color(0xFFFFD6D9),
)

// 2) SNOW: Crisp gallery-grade snow white (#FFFFFF) with jet black text (#09090B)
private val SnowColorScheme = lightColorScheme(
    primary = Color(0xFF09090B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEDEDEF),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF27272A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4F4F5),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFF52525B),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF09090B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF09090B),
    surfaceVariant = Color(0xFFF4F4F6),
    onSurfaceVariant = Color(0xFF52525B),
    surfaceContainer = Color(0xFFF7F7F8),
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainerHigh = Color(0xFFEEEEF0),
    outline = Color(0xFFD4D4D8),
    outlineVariant = Color(0xFFE4E4E7),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

// 3) NEON CYPHERPUNK: Deep obsidian terminal (#05060D) + matrix neon green (#00FF9C) + electric cyan (#00F0FF) + hot magenta (#FF2A85)
private val CypherpunkColorScheme = darkColorScheme(
    primary = Color(0xFF00FF9C),
    onPrimary = Color(0xFF02160E),
    primaryContainer = Color(0xFF082D24),
    onPrimaryContainer = Color(0xFF7CFFCE),
    secondary = Color(0xFF00F0FF),
    onSecondary = Color(0xFF021A1F),
    secondaryContainer = Color(0xFF0B2233),
    onSecondaryContainer = Color(0xFF8FF8FF),
    tertiary = Color(0xFFFF2A85),
    onTertiary = Color(0xFF1E0210),
    background = Color(0xFF05060D),
    onBackground = Color(0xFFE6FFF5),
    surface = Color(0xFF0A0D18),
    onSurface = Color(0xFFE6FFF5),
    surfaceVariant = Color(0xFF111629),
    onSurfaceVariant = Color(0xFF7EE0C7),
    surfaceContainer = Color(0xFF0E1324),
    surfaceContainerLow = Color(0xFF080B14),
    surfaceContainerHigh = Color(0xFF161D36),
    outline = Color(0xFF1E4D45),
    outlineVariant = Color(0xFF143038),
    error = Color(0xFFFF2A85),
    onError = Color(0xFF1B000B),
    errorContainer = Color(0xFF3A0720),
    onErrorContainer = Color(0xFFFFB3D1),
)

private val ModernShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val CypherpunkShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

private fun buildTypography(mode: AppThemeMode): Typography {
    val headingFamily = if (mode == AppThemeMode.CYPHERPUNK) FontFamily.Monospace else FontFamily.SansSerif
    val labelFamily = if (mode == AppThemeMode.CYPHERPUNK) FontFamily.Monospace else FontFamily.SansSerif
    return Typography(
        headlineSmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = if (mode == AppThemeMode.CYPHERPUNK) 0.5.sp else (-0.3).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = 24.sp,
            letterSpacing = if (mode == AppThemeMode.CYPHERPUNK) 0.4.sp else (-0.2).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 21.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 23.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        bodySmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 17.sp,
        ),
        labelLarge = TextStyle(
            fontFamily = labelFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = labelFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = labelFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        ),
    )
}

@Composable
fun OfflineTranslatorTheme(
    themeMode: AppThemeMode = AppThemeMode.CARBON,
    applySystemBars: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.CARBON -> CarbonColorScheme
        AppThemeMode.SNOW -> SnowColorScheme
        AppThemeMode.CYPHERPUNK -> CypherpunkColorScheme
    }
    val extras = when (themeMode) {
        AppThemeMode.CARBON -> AppThemeExtras(
            mode = AppThemeMode.CARBON,
            isDark = true,
            cardBorder = Color(0xFF262629),
            accentBorder = Color(0xFFFFFFFF),
            subtleSurface = Color(0xFF111113),
            statusGreen = Color(0xFF4ADE80),
            donateAccent = Color(0xFFFBBF24),
            liveAccent = Color(0xFFFFFFFF),
            monoAccent = false,
            cardRadiusDp = 16,
        )
        AppThemeMode.SNOW -> AppThemeExtras(
            mode = AppThemeMode.SNOW,
            isDark = false,
            cardBorder = Color(0xFFE4E4E7),
            accentBorder = Color(0xFF09090B),
            subtleSurface = Color(0xFFF7F7F8),
            statusGreen = Color(0xFF15803D),
            donateAccent = Color(0xFFD97706),
            liveAccent = Color(0xFF09090B),
            monoAccent = false,
            cardRadiusDp = 16,
        )
        AppThemeMode.CYPHERPUNK -> AppThemeExtras(
            mode = AppThemeMode.CYPHERPUNK,
            isDark = true,
            cardBorder = Color(0xFF174F46),
            accentBorder = Color(0xFF00FF9C),
            subtleSurface = Color(0xFF0D1221),
            statusGreen = Color(0xFF00FF9C),
            donateAccent = Color(0xFFFF2A85),
            liveAccent = Color(0xFF00F0FF),
            monoAccent = true,
            cardRadiusDp = 8,
        )
    }

    if (applySystemBars) {
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    @Suppress("DEPRECATION")
                    window.statusBarColor = colorScheme.background.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = colorScheme.surface.toArgb()
                    val ctrl = WindowCompat.getInsetsController(window, view)
                    ctrl.isAppearanceLightStatusBars = !extras.isDark
                    ctrl.isAppearanceLightNavigationBars = !extras.isDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalAppThemeExtras provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(themeMode),
            shapes = if (themeMode == AppThemeMode.CYPHERPUNK) CypherpunkShapes else ModernShapes,
            content = content,
        )
    }
}
