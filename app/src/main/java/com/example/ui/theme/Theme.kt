package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = DeepNavy,
    onPrimary = CrispWhite,
    primaryContainer = NavyLight,
    onPrimaryContainer = CrispWhite,
    secondary = LiveGreen,
    onSecondary = CrispWhite,
    secondaryContainer = LiveGreenBg,
    onSecondaryContainer = LiveGreen,
    tertiary = PortalBlue,
    onTertiary = CrispWhite,
    tertiaryContainer = PortalBlueBg,
    onTertiaryContainer = PortalBlue,
    background = CanvasWhite,
    onBackground = InkDark,
    surface = CrispWhite,
    onSurface = InkDark,
    surfaceVariant = SlateSurface,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = CrispWhite,
    surfaceContainerLow = CanvasWhite,
    surfaceContainer = SlateSurface,
    surfaceContainerHigh = ColorTokens.SurfaceHighLight,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = UrgentRed,
    onError = CrispWhite,
    errorContainer = UrgentRedBg,
    onErrorContainer = UrgentRed
)

private val DarkColors = darkColorScheme(
    primary = ColorTokens.DarkPrimary,
    onPrimary = DeepNavy,
    primaryContainer = NavyLight,
    onPrimaryContainer = CrispWhite,
    secondary = LiveGreenBright,
    onSecondary = DeepNavy,
    secondaryContainer = ColorTokens.DarkGreenContainer,
    onSecondaryContainer = LiveGreenBright,
    tertiary = ColorTokens.DarkBlueAccent,
    onTertiary = DeepNavy,
    background = DarkCanvas,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkCanvas,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkCard,
    surfaceContainerHigh = NavyLight,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = ColorTokens.DarkError,
    onError = DeepNavy,
    errorContainer = ColorTokens.DarkErrorContainer,
    onErrorContainer = ColorTokens.DarkError
)

private object ColorTokens {
    val SurfaceHighLight = androidx.compose.ui.graphics.Color(0xFFE2E8F0)
    val DarkPrimary = androidx.compose.ui.graphics.Color(0xFF93C5FD)
    val DarkGreenContainer = androidx.compose.ui.graphics.Color(0xFF064E3B)
    val DarkBlueAccent = androidx.compose.ui.graphics.Color(0xFF60A5FA)
    val DarkError = androidx.compose.ui.graphics.Color(0xFFFCA5A5)
    val DarkErrorContainer = androidx.compose.ui.graphics.Color(0xFF450A0A)
}

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun IndiaTenderHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
