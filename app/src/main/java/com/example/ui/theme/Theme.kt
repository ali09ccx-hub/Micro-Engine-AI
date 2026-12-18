package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val MicroEngineDarkScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = BoneText,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonBright,
    secondary = PhosphorGreen,
    onSecondary = ObsidianBg,
    secondaryContainer = PhosphorContainer,
    onSecondaryContainer = PhosphorGreen,
    tertiary = AmberLock,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberLock,
    background = ObsidianBg,
    onBackground = BoneText,
    surface = SlateSurface,
    onSurface = BoneText,
    surfaceVariant = ElevatedCard,
    onSurfaceVariant = MutedText,
    surfaceContainerHigh = HighCard,
    outline = BorderSubtle,
    error = CrimsonBright,
    onError = ObsidianBg
)

private val MicroEngineShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun MicroEngineTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = MicroEngineDarkScheme,
            typography = Typography,
            shapes = MicroEngineShapes,
            content = content
        )
    }
}
