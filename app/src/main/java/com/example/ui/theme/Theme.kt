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

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

private val CbtLightColorScheme = lightColorScheme(
    primary = AccentPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = AccentPrimaryContainerLight,
    onPrimaryContainer = AccentOnPrimaryContainerLight,
    secondary = StatusSuccessLight,
    onSecondary = Color.White,
    secondaryContainer = StatusSuccessContainerLight,
    onSecondaryContainer = StatusSuccessOnContainerLight,
    tertiary = StatusWarningLight,
    onTertiary = Color.White,
    tertiaryContainer = StatusWarningContainerLight,
    onTertiaryContainer = StatusWarningOnContainerLight,
    error = StatusErrorLight,
    onError = Color.White,
    errorContainer = StatusErrorContainerLight,
    onErrorContainer = StatusErrorOnContainerLight,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline,
)

private val CbtDarkColorScheme = darkColorScheme(
    primary = AccentPrimaryDark,
    onPrimary = Color(0xFF082113),
    primaryContainer = AccentPrimaryContainerDark,
    onPrimaryContainer = AccentOnPrimaryContainerDark,
    secondary = StatusSuccessDark,
    onSecondary = Color(0xFF082113),
    secondaryContainer = StatusSuccessContainerDark,
    onSecondaryContainer = StatusSuccessOnContainerDark,
    tertiary = StatusWarningDark,
    onTertiary = Color(0xFF3E2D0B),
    tertiaryContainer = StatusWarningContainerDark,
    onTertiaryContainer = StatusWarningOnContainerDark,
    error = StatusErrorDark,
    onError = Color(0xFF451414),
    errorContainer = StatusErrorContainerDark,
    onErrorContainer = StatusErrorOnContainerDark,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
)

val CbtShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

@Composable
fun isThemeDark(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

@Composable
fun CbtTsamacoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = isThemeDark(themeMode)
    val colorScheme = if (darkTheme) CbtDarkColorScheme else CbtLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CbtTypography,
        shapes = CbtShapes,
        content = content,
    )
}
