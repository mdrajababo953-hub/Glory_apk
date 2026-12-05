package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CyberDarkColorScheme =
  darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = TextIce,
    secondary = NeonEmerald,
    onSecondary = OnNeonEmerald,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = TextIce,
    tertiary = CyberViolet,
    tertiaryContainer = VioletContainer,
    background = VoidObsidian,
    onBackground = TextIce,
    surface = TerminalSurface,
    onSurface = TextIce,
    surfaceVariant = ElevatedSlate,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = ConsoleWell,
    surfaceContainerLow = TerminalSurface,
    surfaceContainer = ElevatedSlate,
    surfaceContainerHigh = ColorTokens.SurfaceHigh,
    outline = OutlineSubtle,
    outlineVariant = OutlineSubtle,
    error = SignalCrimson,
    errorContainer = CrimsonContainer,
    onErrorContainer = TextIce,
  )

private object ColorTokens {
  val SurfaceHigh = androidx.compose.ui.graphics.Color(0xFF1D283E)
}

@Composable
fun PyRunnerTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = CyberDarkColorScheme,
    typography = Typography,
    content = content,
  )
}
