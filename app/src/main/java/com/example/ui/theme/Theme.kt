package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DymerkaDarkColorScheme = darkColorScheme(
    primary = SunsetGold,
    onPrimary = DeepTwilight,
    primaryContainer = SunsetAmber,
    onPrimaryContainer = DeepTwilight,
    secondary = SkyCyan,
    onSecondary = DeepTwilight,
    tertiary = VillageMint,
    onTertiary = DeepTwilight,
    background = DeepTwilight,
    onBackground = WarmCream,
    surface = SurfaceElevated,
    onSurface = WarmCream,
    surfaceVariant = MidnightGlass,
    onSurfaceVariant = SoftSlate,
    outline = SubtleBorder
)

@Composable
fun DymerkaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DymerkaDarkColorScheme,
        typography = Typography,
        content = content
    )
}
