package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val HorizonDarkColorScheme = darkColorScheme(
    primary = AmberSignal,
    onPrimary = ObsidianBg,
    primaryContainer = AmberDim,
    onPrimaryContainer = AmberSignal,
    secondary = HorizonMint,
    onSecondary = ObsidianBg,
    secondaryContainer = HorizonMintDim,
    onSecondaryContainer = HorizonMint,
    error = CoralAlert,
    onError = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = DividerHairline,
)

private val HorizonShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HorizonLockTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = HorizonDarkColorScheme,
        typography = HorizonTypography,
        shapes = HorizonShapes,
        content = content,
    )
}
