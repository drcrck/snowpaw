package io.github.drcrck.snowpaw.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0B5E91),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6F7),
    onPrimaryContainer = Color(0xFF00344F),
    secondary = Color(0xFF4F6372),
    tertiary = Color(0xFFE5622B),
    background = Color(0xFFF6F9FC),
    surface = Color(0xFFF6F9FC),
    surfaceContainer = Color(0xFFEAF0F6),
    surfaceContainerHigh = Color(0xFFE2EAF2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8DCDFF),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0B4A70),
    onPrimaryContainer = Color(0xFFCFE6F7),
    secondary = Color(0xFFB6C9D8),
    tertiary = Color(0xFFFF9A6C),
    background = Color(0xFF0D141B),
    surface = Color(0xFF0D141B),
    surfaceContainer = Color(0xFF162029),
    surfaceContainerHigh = Color(0xFF1D2933),
)

@Composable
fun SnowpawTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Colori dei tratti sulla mappa e nell'elenco. */
object TrackColors {
    val run = Color(0xFF1E88E5)
    val lift = Color(0xFF78909C)
    val selected = Color(0xFFE5622B)
}
