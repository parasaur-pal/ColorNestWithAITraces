package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.dp

private val ColorNestDarkSage = Color(0xFF2B3D2D)
private val ColorNestDarkOchre = Color(0xFF5D3E12)

private val ColorNestLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = CardWhite,
    primaryContainer = TerracottaSoft,
    onPrimaryContainer = TerracottaDark,
    secondary = SageSecondary,
    onSecondary = CardWhite,
    secondaryContainer = SageSoft,
    onSecondaryContainer = ColorNestDarkSage,
    tertiary = OchreTertiary,
    onTertiary = CardWhite,
    tertiaryContainer = OchreSoft,
    onTertiaryContainer = ColorNestDarkOchre,
    background = ParchmentBackground,
    onBackground = EspressoInk,
    surface = ParchmentBackground,
    onSurface = EspressoInk,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = UmberMuted,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = ParchmentBackground,
    surfaceContainer = ParchmentSidebar,
    surfaceContainerHigh = ParchmentSurfaceVariant,
    surfaceContainerHighest = PaperBorder,
    outline = PaperOutline,
    outlineVariant = PaperBorder,
    error = ErrorCrimson,
    onError = CardWhite,
    errorContainer = ErrorSoft,
    onErrorContainer = ErrorCrimson
)

private val ColorNestDarkColorScheme = darkColorScheme(
    primary = DarkTerracotta,
    onPrimary = DarkBackground,
    primaryContainer = DarkTerracottaContainer,
    onPrimaryContainer = DarkInk,
    secondary = DarkSage,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSageContainer,
    onSecondaryContainer = DarkSage,
    tertiary = DarkOchre,
    onTertiary = DarkBackground,
    tertiaryContainer = DarkOchreContainer,
    onTertiaryContainer = DarkOchre,
    background = DarkBackground,
    onBackground = DarkInk,
    surface = DarkBackground,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    surfaceContainerLowest = DarkCard,
    surfaceContainerLow = DarkBackground,
    surfaceContainer = DarkSidebar,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkBorder,
    outline = DarkOutline,
    outlineVariant = DarkBorder,
    error = DarkError,
    onError = DarkBackground,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError
)

/**
 * Render-only ColorFilter for Dark Mode line-art previews:
 * maps white paper (255,255,255) -> warm dark (#171412) and black ink (0,0,0) -> warm ivory (#F2ECE4)
 * without modifying the underlying stored PNG file.
 */
val DarkModeLineArtFilter: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.859f, 0f, 0f, 0f, 242f,
            0f, -0.847f, 0f, 0f, 236f,
            0f, 0f, -0.824f, 0f, 228f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

val LocalIsDarkMode = compositionLocalOf { false }

val ColorNestShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ColorNestTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) ColorNestDarkColorScheme else ColorNestLightColorScheme
    CompositionLocalProvider(LocalIsDarkMode provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ColorNestTypography,
            shapes = ColorNestShapes,
            content = content
        )
    }
}
