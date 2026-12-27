package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

data class SemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val errorAccent: Color,
    val errorContainer: Color,
    val border: Color,
    val isDark: Boolean
)

val LocalSemanticColors = staticCompositionLocalOf {
    SemanticColors(
        success = EmeraldSuccess,
        onSuccess = StudioBg,
        successContainer = EmeraldContainerDark,
        warning = AmberWarning,
        onWarning = StudioBg,
        warningContainer = AmberContainerDark,
        errorAccent = CoralError,
        errorContainer = CoralContainerDark,
        border = StudioBorder,
        isDark = true
    )
}

private val StudioDarkColorScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = Color(0xFF062033),
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = TealSecondary,
    onSecondary = Color(0xFF042622),
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = AmberWarning,
    onTertiary = Color(0xFF2E1E00),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = StudioBg,
    onBackground = TextPrimaryDark,
    surface = StudioSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF070A10),
    surfaceContainerLow = Color(0xFF101621),
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceElevated,
    surfaceContainerHighest = StudioSurfaceVariant,
    outline = StudioBorder,
    outlineVariant = Color(0xFF1E293B),
    error = CoralError,
    onError = Color(0xFF330A0E),
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFECACA)
)

private val PaperLightColorScheme = lightColorScheme(
    primary = StudioBluePrimary,
    onPrimary = Color.White,
    primaryContainer = StudioBlueContainerLight,
    onPrimaryContainer = Color(0xFF075985),
    secondary = TealLight,
    onSecondary = Color.White,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = Color(0xFF115E59),
    tertiary = AmberLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF92400E),
    background = PaperBg,
    onBackground = TextPrimaryLight,
    surface = PaperSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = PaperSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = PaperSurface,
    surfaceContainerHigh = PaperSurfaceElevated,
    surfaceContainerHighest = Color(0xFFE2E8F0),
    outline = PaperBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = CoralLight,
    onError = Color.White,
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF991B1B)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

@Composable
fun SmartDetectorTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) StudioDarkColorScheme else PaperLightColorScheme
    val semanticColors = if (useDark) {
        SemanticColors(
            success = EmeraldSuccess,
            onSuccess = Color(0xFF04221A),
            successContainer = EmeraldContainerDark,
            warning = AmberWarning,
            onWarning = Color(0xFF2E1E00),
            warningContainer = AmberContainerDark,
            errorAccent = CoralError,
            errorContainer = CoralContainerDark,
            border = StudioBorder,
            isDark = true
        )
    } else {
        SemanticColors(
            success = EmeraldLight,
            onSuccess = Color.White,
            successContainer = EmeraldContainerLight,
            warning = AmberLight,
            onWarning = Color.White,
            warningContainer = AmberContainerLight,
            errorAccent = CoralLight,
            errorContainer = CoralContainerLight,
            border = PaperBorder,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalSemanticColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
