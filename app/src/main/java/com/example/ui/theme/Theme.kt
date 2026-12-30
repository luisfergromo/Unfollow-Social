package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DepuraLightColorScheme = lightColorScheme(
    primary = CoralPrimary,
    onPrimary = CoralOnPrimary,
    primaryContainer = CoralContainer,
    onPrimaryContainer = OnCoralContainer,
    secondary = IndigoSecondary,
    onSecondary = IndigoOnSecondary,
    secondaryContainer = IndigoContainer,
    onSecondaryContainer = OnIndigoContainer,
    tertiary = SageSuccess,
    onTertiary = PureSurface,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = PorcelainBackground,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SubtleSurface,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = PorcelainBackground,
    surfaceContainer = SubtleSurface,
    surfaceContainerHigh = SurfaceContainerHigh,
    outline = StrongOutline,
    outlineVariant = HairlineOutline,
    error = CoralPrimary,
    onError = CoralOnPrimary,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer
)

private val DepuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun DepuraTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DepuraLightColorScheme,
        typography = DepuraTypography,
        shapes = DepuraShapes,
        content = content
    )
}
