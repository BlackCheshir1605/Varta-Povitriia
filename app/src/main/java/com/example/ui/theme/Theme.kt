package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TacticalDarkColorScheme = darkColorScheme(
    primary = SonarCyan,
    secondary = RadarGreen,
    tertiary = WarningOrange,
    background = SolidBlack,
    surface = ObsidianDark,
    onPrimary = SolidBlack,
    onSecondary = SolidBlack,
    onBackground = MutedSlate,
    onSurface = MutedSlate,
    error = AlertRed
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true, // We enforce dark theme for the tactical night map
    dynamicColor: Boolean = false, // We use our crafted corporate tactical styling
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography = Typography,
        content = content
    )
}
