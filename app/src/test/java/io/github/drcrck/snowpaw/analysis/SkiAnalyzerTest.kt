package io.github.drcrck.snowpaw.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SkiAnalyzerTest {

    /** Costruisce una traccia sintetica: ogni tappa sposta in avanti di [metres] e cambia quota di [dAlt]. */
    private class TrackBuilder(seed: Int = 42) {
        val points = mutableListOf<TrackPoint>()
        private val rnd = Random(seed)
        private var time = 1_700_000_000_000L
        private var lat = 46.0
        private var alt = 1600.0

        /** Tratto lungo [seconds], a velocità orizzontale [speed] m/s, con variazione di quota [dAlt]. */
        fun leg(
            seconds: Int, speed: Double, dAlt: Double, stepS: Int = 2, noise: Double = 3.0,
            speedNoise: Double = 0.5, posNoiseM: Double = 0.0,
        ): TrackBuilder {
            val steps = seconds / stepS
            repeat(steps) {
                time += stepS * 1000L
                lat += speed * stepS / 111_320.0
                alt += dAlt / steps
                points += TrackPoint(
                    time = time,
                    lat = lat + (rnd.nextDouble() * 2 - 1) * posNoiseM / 111_320.0,
                    lon = 10.0,
                    altitude = alt + (rnd.nextDouble() * 2 - 1) * noise,
                    speed = (speed + (rnd.nextDouble() * 2 - 1) * speedNoise).coerceAtLeast(0.0).toFloat(),
                    accuracy = 5f,
                )
            }
            return this
        }

        fun pause(seconds: Int) = leg(seconds, 0.0, 0.0)
        /** Sosta "reale": posizione che oscilla di qualche metro e velocità GPS rumorosa. */
        fun noisyPause(seconds: Int) = leg(seconds, 0.0, 0.0, speedNoise = 1.5, posNoiseM = 3.0)
        fun gap(ms: Long) = apply { time += ms }
        /** Salto di posizione e quota in un solo fix, senza buco di tempo. */
        fun jump(metres: Double, dAlt: Double) = apply { lat += metres / 111_320.0; alt += dAlt }
    }

    @Test
    fun `three lift and run laps are detected`() {
        val b = TrackBuilder()
        repeat(3) {
            b.pause(120)                    // coda all'impianto
            b.leg(600, 3.0, +400.0)         // seggiovia
            b.pause(60)                     // sosta in cima
            b.leg(180, 15.0, -400.0)        // discesa a 54 km/h
        }
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(3, stats.runCount)
        assertEquals(3, stats.lifts.size)
        assertEquals(1200.0, stats.verticalDrop, 60.0)
        // la discesa dura 180 s: la sosta in cima non deve essere conteggiata
        stats.runs.forEach { assertEquals(180_000.0, it.durationMs.toDouble(), 20_000.0) }
        assertEquals(15.0, stats.maxSpeed, 1.0)
        assertEquals(3 * 180 * 15.0, stats.skiDistance, 300.0)
    }

    @Test
    fun `small bumps inside a run do not split it`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(60, 12.0, -150.0)
        b.leg(20, 4.0, +8.0)      // breve risalita di 8 m (sotto la soglia)
        b.leg(60, 12.0, -150.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(1, stats.runCount)
        assertEquals(292.0, stats.runs.single().vertical, 20.0)
    }

    @Test
    fun `flat walking produces no segments`() {
        val b = TrackBuilder()
        b.leg(1800, 1.2, 0.0, noise = 4.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(0, stats.segments.size)
        assertTrue(stats.totalDistance > 2000)
    }

    @Test
    fun `long gap splits the track`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(60, 12.0, -100.0)
        b.gap(60 * 60_000L)       // un'ora senza segnale (rifugio)
        b.leg(60, 12.0, -100.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(2, stats.runCount)
        // la distanza percorsa durante il buco non viene sommata
        assertEquals(300 * 3.0 + 2 * 60 * 12.0, stats.totalDistance, 150.0)
    }

    @Test
    fun `gps speed spikes are ignored for max speed`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(120, 14.0, -300.0)
        val i = b.points.size - 30
        b.points[i] = b.points[i].copy(speed = 40f) // picco isolato a 144 km/h
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(14.0, stats.maxSpeed, 1.0)
    }

    @Test
    fun `no altitude means no segments but distance still counted`() {
        val b = TrackBuilder()
        b.leg(300, 10.0, -300.0)
        val pts = b.points.map { it.copy(altitude = null) }
        val stats = SkiAnalyzer.analyze(pts)

        assertEquals(0, stats.segments.size)
        assertEquals(3000.0, stats.totalDistance, 100.0)
    }

    @Test
    fun `bogus altitude on first fix is ignored`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(60, 12.0, -300.0)
        b.points[0] = b.points[0].copy(altitude = 5.0) // fix iniziale con quota sbagliata
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(1, stats.runCount)
        assertEquals(1, stats.lifts.size)
        assertEquals(1600.0, stats.minAltitude!!, 10.0)
    }

    @Test
    fun `queue time before a lift is measured`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        b.leg(60, 2.5, 0.0)             // pattinando fino all'impianto
        b.pause(240)                    // 4 minuti in coda
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(2, stats.lifts.size)
        assertEquals(240_000.0, stats.lifts[1].waitMs.toDouble(), 20_000.0)
        assertEquals(300_000.0, stats.lifts[1].durationMs.toDouble(), 20_000.0)
        assertEquals(stats.lifts.sumOf { it.waitMs }, stats.waitTimeMs)
        assertEquals(600_000.0, stats.liftTimeMs.toDouble(), 40_000.0)
    }

    @Test
    fun `noisy lunch break is neither part of the run nor queue time`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        b.noisyPause(2700)              // 45 minuti di pranzo, GPS che "balla"
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        b.noisyPause(180)               // 3 minuti in coda
        b.leg(300, 3.0, +300.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(2, stats.runCount)
        stats.runs.forEach { assertEquals(120_000.0, it.durationMs.toDouble(), 20_000.0) }
        assertEquals(0L, stats.lifts[1].waitMs)
        assertEquals(180_000.0, stats.lifts[2].waitMs.toDouble(), 20_000.0)
    }

    @Test
    fun `impossible position jump does not stretch a run`() {
        val b = TrackBuilder()
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        b.pause(60)
        b.jump(3000.0, -450.0)          // primo fix "lontano" dopo una perdita di segnale
        b.pause(60)
        b.leg(300, 3.0, +300.0)
        b.leg(120, 12.0, -300.0)
        val stats = SkiAnalyzer.analyze(b.points)

        assertEquals(2, stats.runCount)
        stats.runs.forEach { assertEquals(300.0, it.vertical, 30.0) }
    }

    @Test
    fun `haversine distance`() {
        // un grado di latitudine ≈ 111,2 km
        assertEquals(111_195.0, SkiAnalyzer.distance(46.0, 10.0, 47.0, 10.0), 50.0)
    }

    @Test
    fun `current activity tells lift, run and stop apart`() {
        val lift = TrackBuilder().pause(60).leg(120, 3.0, +80.0).points
        assertEquals(Activity.LIFT, SkiAnalyzer.currentActivity(lift))

        val run = TrackBuilder().leg(120, 3.0, +80.0).leg(60, 12.0, -120.0).points
        assertEquals(Activity.RUN, SkiAnalyzer.currentActivity(run))

        val stopped = TrackBuilder().leg(60, 12.0, -120.0).noisyPause(90).points
        assertEquals(Activity.STOPPED, SkiAnalyzer.currentActivity(stopped))

        // fondovalle in piano: si scivola veloci senza perdere quota
        val flat = TrackBuilder().leg(90, 6.0, 0.0).points
        assertEquals(Activity.RUN, SkiAnalyzer.currentActivity(flat))

        assertEquals(null, SkiAnalyzer.currentActivity(emptyList()))
    }

    @Test
    fun `live run measures the descent in progress from the top`() {
        // risalita di 200 m, poi 60 s di discesa a 12 m/s perdendo 120 m: la discesa non è ancora finita
        val points = TrackBuilder().leg(300, 3.0, +200.0).leg(60, 12.0, -120.0).points
        val live = SkiAnalyzer.liveRun(points, SkiAnalyzer.analyze(points))!!
        assertEquals(120.0, live.vertical, 10.0)
        assertEquals(60_000.0, live.durationMs.toDouble(), 6_000.0)
        assertEquals(12.0, live.speedNow, 1.5)

        assertEquals(null, SkiAnalyzer.liveRun(emptyList(), SessionStats.EMPTY))
    }

    @Test
    fun `a GPS that reports zero speed while moving does not hide the top speed`() {
        // risalita e discesa a 12 m/s, ma il telefono dichiara sempre velocità 0
        val points = TrackBuilder().leg(300, 3.0, +200.0).leg(90, 12.0, -180.0).points.map { it.copy(speed = 0f) }
        val stats = SkiAnalyzer.analyze(points)
        assertEquals(1, stats.runCount)
        assertEquals(12.0, stats.maxSpeed, 2.0)
        assertEquals(12.0, SkiAnalyzer.liveRun(points, stats)!!.maxSpeed, 2.0)
    }
}
