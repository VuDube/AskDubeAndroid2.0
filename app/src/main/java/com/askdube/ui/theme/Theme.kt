package com.askdube.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) AskDubeDarkScheme else AskDubeLightScheme,
        typography = AskDubeTypography,
        shapes = AskDubeShapes,
        content = content
    )
}
