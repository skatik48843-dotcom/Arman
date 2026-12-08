package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CarromDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = CyanMuted,
    onPrimaryContainer = TextPrimary,
    secondary = ChampionshipGold,
    onSecondary = ObsidianBg,
    secondaryContainer = ColorTokens.GoldMuted,
    onSecondaryContainer = TextPrimary,
    tertiary = QueenCrimson,
    onTertiary = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = TacticalCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = TacticalCard,
    surfaceContainerHigh = ElevatedControl,
    outline = BorderHairline,
    outlineVariant = BoardGridLine,
    error = QueenCrimson,
    onError = TextPrimary
)

private object ColorTokens {
    val GoldMuted = androidx.compose.ui.graphics.Color(0xFF473500)
}

val CarromShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun CarromShotAssistantTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CarromDarkColorScheme,
        typography = CarromTypography,
        shapes = CarromShapes,
        content = content
    )
}
