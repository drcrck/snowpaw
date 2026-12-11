package io.github.drcrck.snowpaw.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveStateTest {
    private val min = 60_000L

    @Test
    fun `active time leaves out the lunch break`() {
        val start = 1_000_000L
        // 2 h di giornata, di cui una pausa conclusa di 40 min
        val afterLunch = LiveState(recording = true, startTime = start, pausedTotalMs = 40 * min)
        assertEquals(80 * min, afterLunch.activeMs(start + 120 * min))

        // in pausa da 15 min: il tempo attivo è fermo
        val atLunch = afterLunch.copy(paused = true, pausedSince = start + 105 * min)
        assertEquals(65 * min, atLunch.activeMs(start + 120 * min))
        assertEquals(65 * min, atLunch.activeMs(start + 150 * min))
    }
}
