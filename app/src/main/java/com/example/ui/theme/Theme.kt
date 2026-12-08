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
    primary = InkPrimaryLight,
    onPrimary = InkOnPrimaryLight,
    primaryContainer = InkPrimaryContainerLight,
    onPrimaryContainer = InkOnPrimaryContainerLight,
    secondary = GraphiteSecondaryLight,
    onSecondary = GraphiteOnSecondaryLight,
    secondaryContainer = GraphiteSecondaryContainerLight,
    onSecondaryContainer = GraphiteOnSecondaryContainerLight,
    tertiary = UmberTertiaryLight,
    onTertiary = UmberOnTertiaryLight,
    tertiaryContainer = UmberTertiaryContainerLight,
    onTertiaryContainer = UmberOnTertiaryContainerLight,
    background = PaperBackgroundLight,
    onBackground = PaperOnBackgroundLight,
    surface = PaperSurfaceLight,
    onSurface = PaperOnBackgroundLight,
    surfaceVariant = PaperSurfaceVariantLight,
    onSurfaceVariant = PaperOnSurfaceVariantLight,
    surfaceContainerLow = PaperSurfaceContainerLowLight,
    surfaceContainer = PaperSurfaceLight,
    surfaceContainerHigh = PaperSurfaceContainerHighLight,
    outline = PaperOutlineLight,
    outlineVariant = PaperOutlineVariantLight,
    error = BrickErrorLight,
    onError = BrickOnErrorLight,
    errorContainer = BrickErrorContainerLight,
    onErrorContainer = BrickOnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = InkPrimaryDark,
    onPrimary = InkOnPrimaryDark,
    primaryContainer = InkPrimaryContainerDark,
    onPrimaryContainer = InkOnPrimaryContainerDark,
    secondary = GraphiteSecondaryDark,
    onSecondary = GraphiteOnSecondaryDark,
    secondaryContainer = GraphiteSecondaryContainerDark,
    onSecondaryContainer = GraphiteOnSecondaryContainerDark,
    tertiary = UmberTertiaryDark,
    onTertiary = UmberOnTertiaryDark,
    tertiaryContainer = UmberTertiaryContainerDark,
    onTertiaryContainer = UmberOnTertiaryContainerDark,
    background = PaperBackgroundDark,
    onBackground = PaperOnBackgroundDark,
    surface = PaperSurfaceDark,
    onSurface = PaperOnBackgroundDark,
    surfaceVariant = PaperSurfaceVariantDark,
    onSurfaceVariant = PaperOnSurfaceVariantDark,
    surfaceContainerLow = PaperSurfaceContainerLowDark,
    surfaceContainer = PaperSurfaceDark,
    surfaceContainerHigh = PaperSurfaceContainerHighDark,
    outline = PaperOutlineDark,
    outlineVariant = PaperOutlineVariantDark,
    error = BrickErrorDark,
    onError = BrickOnErrorDark,
    errorContainer = BrickErrorContainerDark,
    onErrorContainer = BrickOnErrorContainerDark
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BillCraftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Matte Charcoal Ink & Warm Paper editorial accounting palette
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
