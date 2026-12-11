package io.github.drcrck.snowpaw.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.drcrck.snowpaw.analysis.Difficulty
import io.github.drcrck.snowpaw.analysis.Segment
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.analysis.SkiWay

private val Light = lightColorScheme(
    // blu un po' più scuro del classico: pulsanti e icone restano sopra 7:1 anche al sole
    primary = Color(0xFF0A4E7A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFE6F7),
    onPrimaryContainer = Color(0xFF00344F),
    secondary = Color(0xFF4F6372),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3E4F0),
    onSecondaryContainer = Color(0xFF0C1F2C),
    tertiary = Color(0xFFE5622B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCC),
    onTertiaryContainer = Color(0xFF3A0B00),
    inverseSurface = Color(0xFF1B2832),
    inverseOnSurface = Color(0xFFEAF0F6),
    inversePrimary = Color(0xFF8DCDFF),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F4F8),
    surfaceContainerHighest = Color(0xFFDAE3EC),
    background = Color(0xFFF6F9FC),
    surface = Color(0xFFF6F9FC),
    surfaceContainer = Color(0xFFEAF0F6),
    surfaceContainerHigh = Color(0xFFE2EAF2),
    // ruoli lasciati prima ai grigio-viola di Material: ora nella stessa famiglia blu notte,
    // scuri abbastanza da leggersi al sole sulla neve
    onBackground = Color(0xFF0E1A24),
    onSurface = Color(0xFF0E1A24),
    onSurfaceVariant = Color(0xFF34434F),
    outline = Color(0xFF56646F),
    outlineVariant = Color(0xFFC3CDD6),
    surfaceVariant = Color(0xFFDCE4EB),
    error = Color(0xFFA3191E),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410004),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8DCDFF),
    onPrimary = Color(0xFF00344F),
    primaryContainer = Color(0xFF0B4A70),
    onPrimaryContainer = Color(0xFFCFE6F7),
    secondary = Color(0xFFB6C9D8),
    onSecondary = Color(0xFF203240),
    secondaryContainer = Color(0xFF364956),
    onSecondaryContainer = Color(0xFFD3E4F0),
    tertiary = Color(0xFFFF9A6C),
    onTertiary = Color(0xFF5C1900),
    tertiaryContainer = Color(0xFF7E2D0D),
    onTertiaryContainer = Color(0xFFFFDBCC),
    inverseSurface = Color(0xFFE4EBF1),
    inverseOnSurface = Color(0xFF1B2832),
    inversePrimary = Color(0xFF0A4E7A),
    surfaceContainerLowest = Color(0xFF080E13),
    surfaceContainerLow = Color(0xFF121B23),
    surfaceContainerHighest = Color(0xFF26323C),
    background = Color(0xFF0D141B),
    surface = Color(0xFF0D141B),
    surfaceContainer = Color(0xFF162029),
    surfaceContainerHigh = Color(0xFF1D2933),
    onBackground = Color(0xFFE4EBF1),
    onSurface = Color(0xFFE4EBF1),
    onSurfaceVariant = Color(0xFFC6D2DC),
    outline = Color(0xFF8D9BA7),
    outlineVariant = Color(0xFF3A4752),
    surfaceVariant = Color(0xFF26323C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF5C0008),
    errorContainer = Color(0xFF8C1116),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun SnowpawTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** Colori dei tratti sulla mappa e nell'elenco. */
object TrackColors {
    /**
     * Blu notte del marchio: la tua traccia quando la pista non è nota, e la tua posizione.
     * Mai il blu delle piste facili, che sulla mappa ha già un significato.
     */
    val run = Color(0xFF0E3A5C)
    val lift = Color(0xFF78909C)
    val selected = Color(0xFFFF9800)

    /** Colore della pista secondo la convenzione europea (verde, blu, rossa, nera). */
    fun difficulty(d: Difficulty?): Color = when (d) {
        Difficulty.NOVICE -> Color(0xFF2E7D32)
        Difficulty.EASY -> Color(0xFF1E88E5)
        Difficulty.INTERMEDIATE -> Color(0xFFE53935)
        Difficulty.ADVANCED, Difficulty.EXPERT -> Color(0xFF212121)
        Difficulty.FREERIDE -> Color(0xFFF9A825)
        Difficulty.UNKNOWN, null -> run
    }

    /** Colore di ogni tratto (discesa per difficoltà, risalita grigia). */
    fun forSegments(segments: List<Segment>, labels: List<SkiWay?>?): List<Color> =
        segments.mapIndexed { i, s ->
            if (s.type == SegmentType.LIFT) lift else difficulty(labels?.getOrNull(i)?.difficulty)
        }
}

object TrackColorsArgb {
    const val RUN = 0xFF1E88E5.toInt()
}
