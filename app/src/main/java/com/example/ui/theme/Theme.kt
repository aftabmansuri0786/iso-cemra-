package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CameraDarkColorScheme = darkColorScheme(
    primary = LiquidGold,
    onPrimary = OledBlack,
    primaryContainer = LiquidGoldSoft,
    onPrimaryContainer = LiquidGold,
    secondary = TitaniumWhite,
    onSecondary = OledBlack,
    secondaryContainer = GlassPillActiveFill,
    onSecondaryContainer = TitaniumWhite,
    tertiary = FocusGreen,
    onTertiary = OledBlack,
    error = RecordCrimson,
    onError = PureWhite,
    background = OledBlack,
    onBackground = TitaniumWhite,
    surface = GlassBaseDark,
    onSurface = TitaniumWhite,
    surfaceVariant = GlassSurfaceElevated,
    onSurfaceVariant = TitaniumSecondary,
    outline = GlassRimMid,
    outlineVariant = GlassDivider
)

private val CameraLightColorScheme = lightColorScheme(
    primary = LiquidGoldDark,
    onPrimary = PureWhite,
    primaryContainer = LiquidGoldSoft,
    onPrimaryContainer = LightInk,
    secondary = LightInk,
    onSecondary = PureWhite,
    error = RecordCrimson,
    onError = PureWhite,
    background = LightCanvas,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightCanvas,
    onSurfaceVariant = LightInkSecondary,
    outline = GlassDivider
)

val CameraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun IPhoneCameraProTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CameraDarkColorScheme else CameraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = CameraShapes,
        content = content
    )
}
