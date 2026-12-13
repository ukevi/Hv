package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = StudioCyanLight,
    onPrimary = StudioOnCyanDark,
    primaryContainer = StudioCyanContainerDark,
    onPrimaryContainer = StudioOnCyanContainerDark,
    secondary = StudioVioletLight,
    onSecondary = StudioOnVioletDark,
    secondaryContainer = StudioVioletContainerDark,
    onSecondaryContainer = StudioOnVioletContainerDark,
    tertiary = StudioEmeraldLight,
    onTertiary = StudioOnEmeraldDark,
    tertiaryContainer = StudioEmeraldContainerDark,
    onTertiaryContainer = StudioOnEmeraldContainerDark,
    background = StudioBgDark,
    onBackground = StudioTextPrimaryDark,
    surface = StudioSurfaceDark,
    onSurface = StudioTextPrimaryDark,
    surfaceVariant = StudioSurfaceElevatedDark,
    onSurfaceVariant = StudioTextMutedDark,
    surfaceContainerLowest = StudioBgDark,
    surfaceContainerLow = StudioSurfaceDark,
    surfaceContainer = StudioSurfaceElevatedDark,
    surfaceContainerHigh = StudioSurfaceHighestDark,
    outline = StudioOutlineDark,
    outlineVariant = StudioSurfaceHighestDark,
    error = StudioErrorDark,
    onError = StudioOnErrorDark,
    errorContainer = StudioErrorContainerDark,
    onErrorContainer = StudioOnErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = StudioCyanDark,
    onPrimary = StudioOnCyanLight,
    primaryContainer = StudioCyanContainerLight,
    onPrimaryContainer = StudioOnCyanContainerLight,
    secondary = StudioVioletDark,
    onSecondary = StudioOnVioletLight,
    secondaryContainer = StudioVioletContainerLight,
    onSecondaryContainer = StudioOnVioletContainerLight,
    tertiary = StudioEmeraldDark,
    onTertiary = StudioOnEmeraldLight,
    tertiaryContainer = StudioEmeraldContainerLight,
    onTertiaryContainer = StudioOnEmeraldContainerLight,
    background = StudioBgLight,
    onBackground = StudioTextPrimaryLight,
    surface = StudioSurfaceLight,
    onSurface = StudioTextPrimaryLight,
    surfaceVariant = StudioSurfaceElevatedLight,
    onSurfaceVariant = StudioTextMutedLight,
    surfaceContainerLowest = StudioSurfaceLight,
    surfaceContainerLow = StudioBgLight,
    surfaceContainer = StudioSurfaceElevatedLight,
    surfaceContainerHigh = StudioSurfaceHighestLight,
    outline = StudioOutlineLight,
    outlineVariant = StudioSurfaceHighestLight,
    error = StudioErrorLight,
    onError = StudioOnErrorLight,
    errorContainer = StudioErrorContainerLight,
    onErrorContainer = StudioOnErrorContainerLight
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun Text2VidFreeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StudioShapes,
        content = content
    )
}
