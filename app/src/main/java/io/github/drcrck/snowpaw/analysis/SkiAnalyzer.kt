package io.github.drcrck.snowpaw.analysis

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Un punto GPS registrato. Velocità in m/s, quota e precisione in metri. */
data class TrackPoint(
    val time: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double?,
    val speed: Float?,
    val accuracy: Float?,
)

enum class SegmentType { RUN, LIFT }

/** Una discesa o una risalita. Indici (inclusivi) riferiti alla lista di punti analizzata. */
data class Segment(
    val type: SegmentType,
    val startIndex: Int,
    val endIndex: Int,
    val startTime: Long,
    val endTime: Long,
    /** Distanza orizzontale in metri. */
    val distance: Double,
    /** Dislivello (sempre positivo) in metri. */
    val vertical: Double,
    /** m/s */
    val maxSpeed: Double,
    /** m/s */
    val avgSpeed: Double,
    val topAltitude: Double,
    val bottomAltitude: Double,
) {
    val durationMs: Long get() = endTime - startTime
}

data class SessionStats(
    val segments: List<Segment>,
    /** Distanza orizzontale di tutta la giornata, in metri. */
    val totalDistance: Double,
    val maxAltitude: Double?,
    val minAltitude: Double?,
    val durationMs: Long,
) {
    val runs: List<Segment> get() = segments.filter { it.type == SegmentType.RUN }
    val lifts: List<Segment> get() = segments.filter { it.type == SegmentType.LIFT }
    val runCount: Int get() = runs.size
    val verticalDrop: Double get() = runs.sumOf { it.vertical }
    val skiDistance: Double get() = runs.sumOf { it.distance }
    val maxSpeed: Double get() = runs.maxOfOrNull { it.maxSpeed } ?: 0.0
    val skiTimeMs: Long get() = runs.sumOf { it.durationMs }

    companion object {
        val EMPTY = SessionStats(emptyList(), 0.0, null, null, 0L)
    }
}

/**
 * Divide una giornata in discese e risalite guardando l'andamento della quota.
 *
 * 1. La quota GPS è rumorosa: la si liscia con una media mobile su ±10 s.
 * 2. Si cercano i punti di svolta (filtro "zig-zag"): una nuova svolta viene confermata solo quando
 *    la quota si allontana di almeno [PIVOT_THRESHOLD_M] dall'ultimo estremo. Così le piccole risalite
 *    dentro una pista non spezzano la discesa.
 * 3. Ogni tratto tra due svolte che scende di almeno [MIN_SEGMENT_VERTICAL_M] è una discesa,
 *    ogni tratto che sale altrettanto è una risalita (impianto). Il resto viene ignorato.
 * 4. Le soste all'inizio e alla fine di ogni tratto (coda all'impianto, pausa in cima) vengono tolte.
 * 5. Un buco nel tracciato più lungo di [MAX_GAP_MS] (GPS perso, rifugio) chiude il tratto in corso.
 */
object SkiAnalyzer {
    const val PIVOT_THRESHOLD_M = 15.0
    const val MIN_SEGMENT_VERTICAL_M = 30.0
    const val MAX_GAP_MS = 5 * 60_000L
    /** Lisciatura forte, per trovare i punti di svolta senza farsi ingannare dal rumore. */
    const val SMOOTH_HALF_WINDOW_MS = 10_000L
    /** Lisciatura leggera, per misurare il dislivello senza "arrotondare" cime e fondi. */
    const val LIGHT_SMOOTH_HALF_WINDOW_MS = 4_000L
    /** Attorno a ogni svolta si cerca il vero estremo entro questo intervallo. */
    const val PIVOT_REFINE_MS = 20_000L
    /** Sotto questa velocità (m/s) si considera fermi. */
    const val STOPPED_SPEED_MS = 0.8
    /** Velocità oltre i 200 km/h: errore GPS. */
    const val MAX_PLAUSIBLE_SPEED_MS = 55.0
    /** Punti meno precisi di così non contano per la velocità massima. */
    const val MAX_ACCURACY_FOR_SPEED_M = 25f

    fun analyze(points: List<TrackPoint>): SessionStats {
        if (points.isEmpty()) return SessionStats.EMPTY
        val duration = points.last().time - points.first().time
        if (points.size < 2) return SessionStats.EMPTY.copy(durationMs = duration)

        val raw = cleanAltitudes(points)
        val alt = smoothedAltitudes(points, raw, SMOOTH_HALF_WINDOW_MS)
        val altLight = smoothedAltitudes(points, raw, LIGHT_SMOOTH_HALF_WINDOW_MS)
        val speeds = DoubleArray(points.size) { pointSpeed(points, it) }

        var totalDistance = 0.0
        for (i in 1 until points.size) {
            if (points[i].time - points[i - 1].time <= MAX_GAP_MS) {
                totalDistance += distance(points[i - 1], points[i])
            }
        }

        val segments = mutableListOf<Segment>()
        if (!alt[0].isNaN()) {
            for (chunk in chunks(points)) {
                val pivots = zigzag(alt, chunk.first, chunk.last)
                for (k in 0 until pivots.size - 1) {
                    buildSegment(points, alt, altLight, speeds, chunk, pivots[k], pivots[k + 1])?.let(segments::add)
                }
            }
        }

        val known = altLight.filter { !it.isNaN() }
        return SessionStats(
            segments = segments,
            totalDistance = totalDistance,
            maxAltitude = known.maxOrNull(),
            minAltitude = known.minOrNull(),
            durationMs = duration,
        )
    }

    /**
     * Quote grezze ripulite: i valori mancanti presi dal punto noto più vicino, poi un filtro mediano
     * su 5 punti che elimina i picchi isolati (es. il primo fix all'avvio con una quota assurda).
     * Tutto NaN se nessun punto ha la quota.
     */
    internal fun cleanAltitudes(points: List<TrackPoint>): DoubleArray {
        val n = points.size
        val raw = DoubleArray(n) { points[it].altitude ?: Double.NaN }
        var last = Double.NaN
        for (i in 0 until n) if (raw[i].isNaN()) raw[i] = last else last = raw[i]
        last = Double.NaN
        for (i in n - 1 downTo 0) if (raw[i].isNaN()) raw[i] = last else last = raw[i]
        if (n == 0 || raw[0].isNaN()) return raw
        return DoubleArray(n) { i ->
            val window = DoubleArray(min(n - 1, i + 2) - max(0, i - 2) + 1) { raw[max(0, i - 2) + it] }
            window.sort()
            if (window.size % 2 == 1) window[window.size / 2]
            else (window[window.size / 2 - 1] + window[window.size / 2]) / 2
        }
    }

    /** Media mobile nel tempo (±[halfWindowMs]) delle quote ripulite. */
    internal fun smoothedAltitudes(points: List<TrackPoint>, raw: DoubleArray, halfWindowMs: Long): DoubleArray {
        val n = points.size
        if (n == 0 || raw[0].isNaN()) return raw
        val out = DoubleArray(n)
        var lo = 0
        var hi = 0 // finestra [lo, hi)
        var sum = 0.0
        for (i in 0 until n) {
            val t = points[i].time
            while (hi < n && points[hi].time <= t + halfWindowMs) sum += raw[hi++]
            while (points[lo].time < t - halfWindowMs) sum -= raw[lo++]
            out[i] = sum / (hi - lo)
        }
        return out
    }

    /** Intervalli di indici senza buchi più lunghi di [MAX_GAP_MS]. */
    private fun chunks(points: List<TrackPoint>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        for (i in 1 until points.size) {
            if (points[i].time - points[i - 1].time > MAX_GAP_MS) {
                out += start until i
                start = i
            }
        }
        out += start until points.size
        return out
    }

    /** Indici dei punti di svolta della quota tra [a] e [b], estremi compresi. */
    internal fun zigzag(alt: DoubleArray, a: Int, b: Int): List<Int> {
        val pivots = mutableListOf(a)
        if (b <= a) return pivots
        var dir = 0 // 1 sale, -1 scende, 0 ancora non si sa
        var hi = a
        var lo = a
        var ext = a
        for (i in a + 1..b) {
            val h = alt[i]
            when (dir) {
                0 -> {
                    if (h > alt[hi]) hi = i
                    if (h < alt[lo]) lo = i
                    if (alt[hi] - alt[lo] >= PIVOT_THRESHOLD_M) {
                        if (lo < hi) {
                            if (lo != a) pivots += lo
                            dir = 1; ext = hi
                        } else {
                            if (hi != a) pivots += hi
                            dir = -1; ext = lo
                        }
                    }
                }
                1 -> if (h >= alt[ext]) ext = i else if (alt[ext] - h >= PIVOT_THRESHOLD_M) {
                    pivots += ext; dir = -1; ext = i
                }
                else -> if (h <= alt[ext]) ext = i else if (h - alt[ext] >= PIVOT_THRESHOLD_M) {
                    pivots += ext; dir = 1; ext = i
                }
            }
        }
        if (dir != 0 && ext != pivots.last()) pivots += ext
        if (b != pivots.last()) pivots += b
        return pivots
    }

    private fun buildSegment(
        points: List<TrackPoint>,
        alt: DoubleArray,
        altLight: DoubleArray,
        speeds: DoubleArray,
        chunk: IntRange,
        from: Int,
        to: Int,
    ): Segment? {
        val delta = alt[to] - alt[from]
        val type = when {
            delta <= -MIN_SEGMENT_VERTICAL_M -> SegmentType.RUN
            delta >= MIN_SEGMENT_VERTICAL_M -> SegmentType.LIFT
            else -> return null
        }
        // Sposta le svolte sul vero estremo della quota poco lisciata: cima per l'inizio di una discesa, ecc.
        val sign = if (type == SegmentType.RUN) 1.0 else -1.0 // la discesa parte dal massimo e finisce al minimo
        var s = refine(points, altLight, chunk, from, sign)
        var e = refine(points, altLight, chunk, to, -sign)
        if (e <= s) return null
        // Togli le soste agli estremi
        while (s < e && speeds[s + 1] < STOPPED_SPEED_MS) s++
        while (e > s && speeds[e] < STOPPED_SPEED_MS) e--
        if (e <= s) return null

        var dist = 0.0
        for (i in s + 1..e) dist += distance(points[i - 1], points[i])

        // Velocità massima robusta: il massimo delle mediane su 3 punti, per scartare i picchi isolati.
        var maxSpeed = 0.0
        for (i in s..e) {
            if ((points[i].accuracy ?: 0f) > MAX_ACCURACY_FOR_SPEED_M) continue
            val a = speeds[max(s, i - 1)]
            val b = speeds[i]
            val c = speeds[min(e, i + 1)]
            val median = max(min(a, b), min(max(a, b), c))
            if (median > maxSpeed) maxSpeed = median
        }

        val vertical = abs(altLight[e] - altLight[s])
        // dopo la rifinitura il tratto potrebbe essere troppo piccolo (es. traccia interrotta a metà pista)
        if (vertical < MIN_SEGMENT_VERTICAL_M) return null

        val durationS = (points[e].time - points[s].time) / 1000.0
        val top = max(altLight[s], altLight[e])
        val bottom = min(altLight[s], altLight[e])
        return Segment(
            type = type,
            startIndex = s,
            endIndex = e,
            startTime = points[s].time,
            endTime = points[e].time,
            distance = dist,
            vertical = vertical,
            maxSpeed = maxSpeed,
            avgSpeed = if (durationS > 0) dist / durationS else 0.0,
            topAltitude = top,
            bottomAltitude = bottom,
        )
    }

    /** Indice del massimo (sign = 1) o del minimo (sign = -1) di [alt] entro [PIVOT_REFINE_MS] da [i]. */
    private fun refine(points: List<TrackPoint>, alt: DoubleArray, chunk: IntRange, i: Int, sign: Double): Int {
        val t = points[i].time
        var best = i
        var j = i
        while (j > chunk.first && t - points[j - 1].time <= PIVOT_REFINE_MS) j--
        while (j <= chunk.last && points[j].time - t <= PIVOT_REFINE_MS) {
            if (sign * alt[j] > sign * alt[best]) best = j
            j++
        }
        return best
    }

    /** Velocità del punto: quella misurata dal GPS (effetto Doppler) se c'è, altrimenti calcolata dal punto precedente. */
    private fun pointSpeed(points: List<TrackPoint>, i: Int): Double {
        val p = points[i]
        val measured = p.speed?.toDouble()
        if (measured != null && measured <= MAX_PLAUSIBLE_SPEED_MS) return measured
        if (i == 0) return 0.0
        val prev = points[i - 1]
        val dt = (p.time - prev.time) / 1000.0
        if (dt <= 0 || dt * 1000 > MAX_GAP_MS) return 0.0
        val v = distance(prev, p) / dt
        return if (v <= MAX_PLAUSIBLE_SPEED_MS) v else 0.0
    }

    /** Distanza orizzontale (formula dell'emisenoverso) in metri. */
    fun distance(a: TrackPoint, b: TrackPoint): Double = distance(a.lat, a.lon, b.lat, b.lon)

    fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(min(1.0, h)))
    }
}
