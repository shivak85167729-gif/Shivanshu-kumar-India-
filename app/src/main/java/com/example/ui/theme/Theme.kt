package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val IaioDarkColorScheme = darkColorScheme(
    primary = SkyIndigoDark,
    onPrimary = AshokaNavy,
    primaryContainer = MidnightSurfaceContainerHigh,
    onPrimaryContainer = AshokaNavySoft,
    secondary = SaffronDarkAccent,
    onSecondary = Color(0xFF3E1F00),
    secondaryContainer = SaffronContainerDark,
    onSecondaryContainer = SaffronContainerLight,
    tertiary = EmeraldDarkAccent,
    onTertiary = Color(0xFF003818),
    tertiaryContainer = IndiaGreenContainerDark,
    onTertiaryContainer = IndiaGreenContainerLight,
    background = MidnightBackground,
    onBackground = InkOnDark,
    surface = MidnightSurface,
    onSurface = InkOnDark,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = InkMutedOnDark,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurfaceVariant,
    surfaceContainerHigh = MidnightSurfaceContainerHigh,
    outline = OutlineDark,
    error = ErrorDark,
    errorContainer = ErrorContainerDark
)

private val IaioLightColorScheme = lightColorScheme(
    primary = AshokaNavyLight,
    onPrimary = Color.White,
    primaryContainer = AshokaNavySoft,
    onPrimaryContainer = AshokaNavy,
    secondary = SaffronDeep,
    onSecondary = Color.White,
    secondaryContainer = SaffronContainerLight,
    onSecondaryContainer = Color(0xFF4A2100),
    tertiary = IndiaGreenDeep,
    onTertiary = Color.White,
    tertiaryContainer = IndiaGreenContainerLight,
    onTertiaryContainer = Color(0xFF053816),
    background = IvoryBackground,
    onBackground = InkOnLight,
    surface = IvorySurface,
    onSurface = InkOnLight,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = InkMutedOnLight,
    surfaceContainerLow = IvoryBackground,
    surfaceContainer = IvorySurface,
    surfaceContainerHigh = IvorySurfaceContainerHigh,
    outline = OutlineLight,
    error = ErrorLight,
    errorContainer = ErrorContainerLight
)

val IaioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IaioAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) IaioDarkColorScheme else IaioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = IaioShapes,
        content = content
    )
}
