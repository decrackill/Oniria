package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val OniriaDarkColorScheme = darkColorScheme(
    primary = MoonLavender,
    onPrimary = OnMoonLavender,
    primaryContainer = MoonLavenderContainer,
    onPrimaryContainer = OnMoonLavenderContainer,
    secondary = StarlightGold,
    onSecondary = OnStarlightGold,
    secondaryContainer = StarlightGoldContainer,
    onSecondaryContainer = OnStarlightGoldContainer,
    tertiary = LucidCyan,
    onTertiary = NightVoid,
    tertiaryContainer = LucidCyanContainer,
    onTertiaryContainer = InkPrimary,
    background = NightVoid,
    onBackground = InkPrimary,
    surface = NightAbyss,
    onSurface = InkPrimary,
    surfaceVariant = NightSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = NightVoid,
    surfaceContainerLow = NightAbyss,
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceElevated,
    surfaceContainerHighest = NightSurfaceHighest,
    outline = NightOutline,
    outlineVariant = NightOutlineSubtle,
    error = NightmareCoral,
    onError = NightVoid,
    errorContainer = NightmareCoralContainer,
    onErrorContainer = InkPrimary
)

private val OniriaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun OniriaTheme(
    content: @Composable () -> Unit
) {
    val reducedMotion = rememberSystemReducedMotion()
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = OniriaDarkColorScheme,
            typography = OniriaTypography,
            shapes = OniriaShapes,
            content = content
        )
    }
}
