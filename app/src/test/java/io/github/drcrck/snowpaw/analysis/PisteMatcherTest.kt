package io.github.drcrck.snowpaw.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PisteMatcherTest {
    private val m = 1 / 111_320.0 // un metro in gradi di latitudine

    /** Discesa verso sud lungo la longitudine [lon], 100 punti, spostata di [offsetM] metri verso est. */
    private fun run(lon: Double, offsetM: Double = 0.0): Pair<List<TrackPoint>, Segment> {
        val dLon = offsetM / (111_320.0 * Math.cos(Math.toRadians(46.0)))
        val pts = (0 until 100).map { i ->
            TrackPoint(i * 2000L, 46.0 - i * 10 * m, lon + dLon, 2500.0 - i * 3, 10f, 5f)
        }
        val seg = Segment(SegmentType.RUN, 0, 99, 0, 198_000, 990.0, 297.0, 10.0, 5.0, 2500.0, 2203.0)
        return pts to seg
    }

    private fun piste(id: Long, name: String?, lon: Double, difficulty: String? = "intermediate") = SkiWay(
        id, WayKind.PISTE, name, null, Difficulty.fromOsm(difficulty), null,
        listOf(46.0 + 20 * m to lon, 46.0 - 1100 * m to lon),
    )

    @Test
    fun `run is matched to the piste it follows`() {
        val (pts, seg) = run(10.0, offsetM = 15.0)
        val ways = listOf(piste(1, "Ventina", 10.0), piste(2, "Bontadini", 10.01))
        val match = PisteMatcher.match(pts, seg, ways)
        assertEquals("Ventina", match?.name)
        assertEquals(Difficulty.INTERMEDIATE, match?.difficulty)
    }

    @Test
    fun `no match when the nearest piste is too far`() {
        val (pts, seg) = run(10.0, offsetM = 200.0)
        assertNull(PisteMatcher.match(pts, seg, listOf(piste(1, "Ventina", 10.0))))
    }

    @Test
    fun `lifts are not matched to runs`() {
        val (pts, seg) = run(10.0)
        val lift = SkiWay(9, WayKind.LIFT, "Seggiovia", null, Difficulty.UNKNOWN, "chair_lift",
            listOf(46.0 to 10.0, 45.99 to 10.0))
        assertNull(PisteMatcher.match(pts, seg, listOf(lift)))
    }

    @Test
    fun `piste split in several ways votes by name`() {
        val (pts, seg) = run(10.0)
        // la stessa pista in due tratti, più un'altra che la tocca solo all'inizio
        val upper = SkiWay(1, WayKind.PISTE, "Ventina", null, Difficulty.UNKNOWN, null, listOf(46.0 to 10.0, 46.0 - 500 * m to 10.0))
        val lower = SkiWay(2, WayKind.PISTE, "Ventina", null, Difficulty.INTERMEDIATE, null, listOf(46.0 - 500 * m to 10.0, 46.0 - 1100 * m to 10.0))
        val crossing = SkiWay(3, WayKind.PISTE, "Cretaz", null, Difficulty.EASY, null, listOf(46.0 + 50 * m to 10.0, 46.0 - 100 * m to 10.0))
        val match = PisteMatcher.match(pts, seg, listOf(crossing, upper, lower))
        assertEquals("Ventina", match?.name)
        assertEquals(Difficulty.INTERMEDIATE, match?.difficulty) // preferisce il tratto con la difficoltà
    }

    @Test
    fun `distance to polyline`() {
        val geometry = listOf(46.0 to 10.0, 46.01 to 10.0)
        val east100 = 10.0 + 100 / (111_320.0 * Math.cos(Math.toRadians(46.005)))
        assertEquals(100.0, PisteMatcher.distanceToWay(46.005, east100, geometry), 1.0)
    }
}
