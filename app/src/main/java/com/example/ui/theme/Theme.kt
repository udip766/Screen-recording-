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

private val LightColors = lightColorScheme(
    primary = OneUiBlue,
    onPrimary = Color.White,
    primaryContainer = OneUiBlueContainerLight,
    onPrimaryContainer = OneUiBlueDark,
    secondary = Color(0xFF4C596E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1E6EF),
    onSecondaryContainer = Color(0xFF1A222E),
    tertiary = RecordRed,
    onTertiary = Color.White,
    tertiaryContainer = RecordRedContainerLight,
    onTertiaryContainer = Color(0xFF7D150F),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = Color(0xFFE5E9F0),
    error = RecordRed,
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = OneUiBlueSky,
    onPrimary = Color(0xFF002D5C),
    primaryContainer = OneUiBlueContainerDark,
    onPrimaryContainer = Color(0xFFCCE4FF),
    secondary = Color(0xFFA6B2C5),
    onSecondary = Color(0xFF161E2B),
    secondaryContainer = Color(0xFF28313F),
    onSecondaryContainer = Color(0xFFDCE3EF),
    tertiary = Color(0xFFFF6961),
    onTertiary = Color(0xFF4C0804),
    tertiaryContainer = RecordRedContainerDark,
    onTertiaryContainer = Color(0xFFFFDAD6),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF222731),
    error = Color(0xFFFF6961),
    onError = Color(0xFF4C0804),
)

private val OneUiShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ScreenRecorderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = ScreenRecorderTypography,
        shapes = OneUiShapes,
        content = content,
    )
}
