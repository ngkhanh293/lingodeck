package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = IvorySurface,
    primaryContainer = SageContainer,
    onPrimaryContainer = OnSageContainer,
    secondary = TerracottaSecondary,
    onSecondary = IvorySurface,
    secondaryContainer = BlushContainer,
    onSecondaryContainer = OnBlushContainer,
    tertiary = OchreTertiary,
    onTertiary = IvorySurface,
    tertiaryContainer = OchreContainer,
    onTertiaryContainer = EspressoText,
    background = CreamBackground,
    onBackground = EspressoText,
    surface = IvorySurface,
    onSurface = EspressoText,
    surfaceVariant = LinenContainer,
    onSurfaceVariant = SlateSecondaryText,
    surfaceContainerLowest = IvorySurface,
    surfaceContainerLow = ColorTokens.CreamLow,
    surfaceContainer = LinenContainer,
    surfaceContainerHigh = LinenHighContainer,
    surfaceContainerHighest = HairlineOutline,
    outline = HairlineOutline,
    outlineVariant = SubtleOutline,
    error = SrsAgainColor,
    onError = IvorySurface,
    errorContainer = SrsAgainContainer,
    onErrorContainer = SrsAgainColor,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkText,
    secondary = DarkSecondary,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkText,
    tertiary = DarkTertiary,
    onTertiary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkSecondaryText,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkOutline,
    outlineVariant = DarkSurfaceHigh,
    error = DarkSecondary,
    onError = DarkBackground,
)

private object ColorTokens {
    val CreamLow = androidx.compose.ui.graphics.Color(0xFFFBF8F2)
}

val LingoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun LingoDeckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = LingoShapes,
        content = content
    )
}
