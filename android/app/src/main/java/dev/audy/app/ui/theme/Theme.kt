package dev.audy.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.audy.design.AudyTokens

@Immutable
data class AudyColors(
    val background: Color,
    val surface: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val outline: Color,
    val error: Color,
    val isDark: Boolean,
)

private val LightAudyColors = AudyColors(
    background = AudyTokens.Light.Background,
    surface = AudyTokens.Light.Surface,
    surfaceContainer = AudyTokens.Light.SurfaceContainer,
    surfaceContainerHigh = AudyTokens.Light.SurfaceContainerHigh,
    onSurface = AudyTokens.Light.OnSurface,
    onSurfaceVariant = AudyTokens.Light.OnSurfaceVariant,
    primary = AudyTokens.Light.Primary,
    onPrimary = AudyTokens.Light.OnPrimary,
    accent = AudyTokens.Light.Accent,
    outline = AudyTokens.Light.Outline,
    error = Color(0xFFDC2626),
    isDark = false,
)

private val DarkAudyColors = AudyColors(
    background = AudyTokens.Dark.Background,
    surface = AudyTokens.Dark.Surface,
    surfaceContainer = AudyTokens.Dark.SurfaceContainer,
    surfaceContainerHigh = AudyTokens.Dark.SurfaceContainerHigh,
    onSurface = AudyTokens.Dark.OnSurface,
    onSurfaceVariant = AudyTokens.Dark.OnSurfaceVariant,
    primary = AudyTokens.Dark.Primary,
    onPrimary = AudyTokens.Dark.OnPrimary,
    accent = AudyTokens.Dark.Accent,
    outline = AudyTokens.Dark.Outline,
    error = Color(0xFFF87171),
    isDark = true,
)

val LocalAudyColors = staticCompositionLocalOf { DarkAudyColors }

private val AudyShapes = Shapes(
    small = RoundedCornerShape(AudyTokens.Radius.Sm),
    medium = RoundedCornerShape(AudyTokens.Radius.Md),
    large = RoundedCornerShape(AudyTokens.Radius.Lg),
    extraLarge = RoundedCornerShape(AudyTokens.Radius.Xl),
)

@Composable
fun AudyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkAudyColors else LightAudyColors
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceContainer,
            onSurfaceVariant = palette.onSurfaceVariant,
            outline = palette.outline,
            error = palette.error,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            secondary = palette.accent,
            background = palette.background,
            onBackground = palette.onSurface,
            surface = palette.surface,
            onSurface = palette.onSurface,
            surfaceVariant = palette.surfaceContainer,
            onSurfaceVariant = palette.onSurfaceVariant,
            outline = palette.outline,
            error = palette.error,
        )
    }

    CompositionLocalProvider(LocalAudyColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = AudyShapes,
            typography = Typography(),
            content = content,
        )
    }
}
