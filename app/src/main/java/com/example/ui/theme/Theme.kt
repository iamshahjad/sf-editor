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

enum class ThemeMode { LIGHT, DARK, SYSTEM }

private val SfLightColorScheme = lightColorScheme(
    primary = BrandPrimary,
    onPrimary = PureWhite,
    primaryContainer = ExamLavender100,
    onPrimaryContainer = BrandDeepPurple,
    secondary = BrandSecondary,
    onSecondary = BrandTextPrimary,
    secondaryContainer = ExamLavender100,
    onSecondaryContainer = BrandDeepPurple,
    tertiary = BrandDeepPurple,
    onTertiary = PureWhite,
    tertiaryContainer = BrandSurfaceTintLight,
    onTertiaryContainer = BrandDeepPurple,
    background = BrandBackgroundLight,
    onBackground = BrandTextPrimary,
    surface = BrandCardLight,
    onSurface = BrandTextPrimary,
    surfaceVariant = BrandSurfaceTintLight,
    onSurfaceVariant = BrandTextSecondary,
    surfaceContainerLowest = BrandCardLight,
    surfaceContainerLow = BrandBackgroundLight,
    surfaceContainer = BrandCardLight,
    surfaceContainerHigh = BrandSurfaceTintLight,
    surfaceContainerHighest = BrandBorderLight,
    outline = BrandBorderLight,
    outlineVariant = BrandSecondary,
    error = BrandError,
    onError = PureWhite,
    errorContainer = CrimsonSoft,
    onErrorContainer = BrandError
)

private val SfDarkColorScheme = darkColorScheme(
    primary = BrandDarkPrimary,
    onPrimary = BrandDarkOnPrimary,
    primaryContainer = BrandDarkPrimaryContainer,
    onPrimaryContainer = ExamLavender100,
    secondary = BrandSecondary,
    onSecondary = BrandDarkOnPrimary,
    secondaryContainer = BrandDarkPrimaryContainer,
    onSecondaryContainer = ExamLavender100,
    tertiary = BrandPrimary,
    onTertiary = PureWhite,
    tertiaryContainer = BrandDarkSurfaceVariant,
    onTertiaryContainer = BrandSecondary,
    background = BrandDarkBackground,
    onBackground = BrandDarkTextPrimary,
    surface = BrandDarkSurface,
    onSurface = BrandDarkTextPrimary,
    surfaceVariant = BrandDarkSurfaceVariant,
    onSurfaceVariant = BrandDarkTextSecondary,
    surfaceContainerLowest = BrandDarkBackground,
    surfaceContainerLow = BrandDarkSurface,
    surfaceContainer = BrandDarkSurface,
    surfaceContainerHigh = BrandDarkSurfaceVariant,
    surfaceContainerHighest = BrandDarkBorder,
    outline = BrandDarkBorder,
    outlineVariant = Color(0xFF473C6B),
    error = BrandErrorDark,
    onError = BrandDarkBackground,
    errorContainer = BrandErrorContainerDark,
    onErrorContainer = CrimsonSoft
)

val SfEditorShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SfEditorTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (darkTheme) SfDarkColorScheme else SfLightColorScheme,
        typography = SfEditorTypography,
        shapes = SfEditorShapes,
        content = content
    )
}
