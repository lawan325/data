package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MlaLightColorScheme = lightColorScheme(
    primary = MlaNavyPrimary,
    onPrimary = MlaWhite,
    primaryContainer = MlaNavyContainer,
    onPrimaryContainer = MlaNavyDeep,
    secondary = MlaElectricGreenDark,
    onSecondary = MlaWhite,
    secondaryContainer = MlaGreenContainer,
    onSecondaryContainer = MlaGreenDarkContainer,
    tertiary = MlaTealAccent,
    onTertiary = MlaWhite,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = StatusFailed,
    onError = MlaWhite,
    errorContainer = StatusFailedBg,
    onErrorContainer = StatusFailed
)

private val MlaDarkColorScheme = darkColorScheme(
    primary = MlaElectricGreen,
    onPrimary = MlaNavyDeep,
    primaryContainer = MlaNavyElevated,
    onPrimaryContainer = MlaWhite,
    secondary = MlaElectricGreen,
    onSecondary = MlaNavyDeep,
    secondaryContainer = MlaGreenDarkContainer,
    onSecondaryContainer = MlaElectricGreen,
    tertiary = MlaTealAccent,
    onTertiary = MlaNavyDeep,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = StatusFailed,
    onError = MlaWhite,
    errorContainer = StatusFailedBg,
    onErrorContainer = StatusFailed
)

val MlaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MlaDataHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MlaDarkColorScheme else MlaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MlaTypography,
        shapes = MlaShapes,
        content = content
    )
}
