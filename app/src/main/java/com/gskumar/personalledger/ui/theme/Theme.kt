package com.gskumar.personalledger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

val LedgerGold = Color(0xFFFFD60A)
val GaveRed = Color(0xFFCF222E)
val GotGreen = Color(0xFF1A7F37)
val OverdueAmber = Color(0xFFD97706)

private val LightColors = lightColorScheme(
    primary = Color(0xFFB45309),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFEF3C7),
    onPrimaryContainer = Color(0xFF78350F),
    secondary = Color(0xFF57606A),
    background = Color(0xFFF6F8FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFF0F3F6),
    onBackground = Color(0xFF1F2328),
    onSurface = Color(0xFF1F2328),
    onSurfaceVariant = Color(0xFF57606A),
    outline = Color(0xFFD0D7DE)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFD60A),
    onPrimary = Color(0xFF1E1E2E),
    primaryContainer = Color(0xFF332D10),
    onPrimaryContainer = Color(0xFFFFD60A),
    secondary = Color(0xFF9CA3AF),
    background = Color(0xFF111216),
    surface = Color(0xFF181920),
    surfaceVariant = Color(0xFF22242E),
    onBackground = Color(0xFFF3F4F6),
    onSurface = Color(0xFFF3F4F6),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF2E313D)
)

@Composable
fun PersonalLedgerTheme(
    textSizePercent: Int = 100,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors

    val currentDensity = LocalDensity.current
    val scale = textSizePercent / 100f
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = currentDensity.fontScale * scale
    )

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
