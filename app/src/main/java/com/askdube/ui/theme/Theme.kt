package com.askdube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.askdube.core.datastore.ThemeMode

private val AskDubeLightScheme = lightColorScheme(
    primary = PrimaryNavy,
    onPrimary = WhiteSurface,
    primaryContainer = PaleNeutralSurface,
    onPrimaryContainer = PrimaryNavy,
    secondary = SecondaryNavy,
    onSecondary = WhiteSurface,
    secondaryContainer = SoftGoldSurface,
    onSecondaryContainer = AccessibleGold,
    tertiary = WarmGold,
    onTertiary = PrimaryNavy,
    background = SoftNeutralBackground,
    onBackground = CharcoalText,
    surface = WhiteSurface,
    onSurface = CharcoalText,
    surfaceVariant = PaleNeutralSurface,
    onSurfaceVariant = SlateSecondaryText,
    outline = BorderNeutral,
    error = SemanticError,
    onError = WhiteSurface,
    errorContainer = SemanticErrorContainer,
    onErrorContainer = SemanticError
)

private val AskDubeDarkScheme = darkColorScheme(
    primary = WarmGold,
    onPrimary = PrimaryNavy,
    primaryContainer = SecondaryNavy,
    onPrimaryContainer = DarkTextPrimary,
    secondary = SecondaryNavy,
    onSecondary = DarkTextPrimary,
    secondaryContainer = DarkElevatedSurface,
    onSecondaryContainer = WarmGold,
    tertiary = WarmGold,
    onTertiary = PrimaryNavy,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevatedSurface,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    error = SemanticError,
    onError = WhiteSurface,
    errorContainer = SemanticErrorContainer,
    onErrorContainer = SemanticError
)

val AskDubeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AskDubeTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scaledTypography = remember(fontScaleMultiplier) {
        val m = fontScaleMultiplier.coerceIn(0.85f, 1.4f)
        if (m == 1.0f) {
            AskDubeTypography
        } else {
            Typography(
                displayLarge = AskDubeTypography.displayLarge.copy(fontSize = AskDubeTypography.displayLarge.fontSize * m),
                headlineLarge = AskDubeTypography.headlineLarge.copy(fontSize = AskDubeTypography.headlineLarge.fontSize * m),
                headlineMedium = AskDubeTypography.headlineMedium.copy(fontSize = AskDubeTypography.headlineMedium.fontSize * m),
                titleLarge = AskDubeTypography.titleLarge.copy(fontSize = AskDubeTypography.titleLarge.fontSize * m),
                titleMedium = AskDubeTypography.titleMedium.copy(fontSize = AskDubeTypography.titleMedium.fontSize * m),
                titleSmall = AskDubeTypography.titleSmall.copy(fontSize = AskDubeTypography.titleSmall.fontSize * m),
                bodyLarge = AskDubeTypography.bodyLarge.copy(fontSize = AskDubeTypography.bodyLarge.fontSize * m),
                bodyMedium = AskDubeTypography.bodyMedium.copy(fontSize = AskDubeTypography.bodyMedium.fontSize * m),
                bodySmall = AskDubeTypography.bodySmall.copy(fontSize = AskDubeTypography.bodySmall.fontSize * m),
                labelLarge = AskDubeTypography.labelLarge.copy(fontSize = AskDubeTypography.labelLarge.fontSize * m),
                labelMedium = AskDubeTypography.labelMedium.copy(fontSize = AskDubeTypography.labelMedium.fontSize * m),
                labelSmall = AskDubeTypography.labelSmall.copy(fontSize = AskDubeTypography.labelSmall.fontSize * m)
            )
        }
    }
    MaterialTheme(
        colorScheme = if (useDark) AskDubeDarkScheme else AskDubeLightScheme,
        typography = scaledTypography,
        shapes = AskDubeShapes,
        content = content
    )
}
