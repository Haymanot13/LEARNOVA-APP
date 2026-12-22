package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = OnPrimary,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = OnPrimaryContainer,
    secondary = SecondarySlate,
    onSecondary = OnSecondary,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    tertiary = GoldAccent,
    onTertiary = TextPrimary,
    tertiaryContainer = TertiaryContainer,
    background = SurfaceCanvas,
    onBackground = TextPrimary,
    surface = SurfaceCanvas,
    onSurface = TextPrimary,
    surfaceVariant = SecondarySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceCard,
    surfaceContainerLow = SurfaceCanvas,
    surfaceContainer = SecondarySurface,
    surfaceContainerHigh = SecondarySurface,
    outline = BordersLight,
    outlineVariant = OutlineVariantColor,
    error = ErrorRed,
    errorContainer = ErrorContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = PrimaryGreenDarkTheme,
    onPrimary = PrimaryGreenDark,
    primaryContainer = PrimaryGreenDark,
    onPrimaryContainer = PrimaryGreenDarkTheme,
    secondary = TextSecondaryDark,
    onSecondary = BackgroundDark,
    secondaryContainer = SecondarySurfaceDark,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = AccentGoldDark,
    onTertiary = BackgroundDark,
    background = BackgroundDark,
    onBackground = TextPrimaryDark,
    surface = BackgroundDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = CardSurfaceDark,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = CardSurfaceDark,
    surfaceContainerLow = BackgroundDark,
    surfaceContainer = SecondarySurfaceDark,
    surfaceContainerHigh = SecondarySurfaceDark,
    outline = BordersDark,
    outlineVariant = BordersDark,
    error = ErrorRed,
    errorContainer = ErrorContainer
)

@Composable
fun LearnovaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = colorScheme.surface.toArgb()
            window.navigationBarColor = colorScheme.surface.toArgb()
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

// Keep alias for compatibility with template
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) = LearnovaTheme(darkTheme = darkTheme, content = content)
