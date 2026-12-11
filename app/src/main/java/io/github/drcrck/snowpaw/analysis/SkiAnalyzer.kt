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

/** Cosa sta facendo lo sciatore adesso, per la schermata dal vivo. */
enum class Activity { RUN, LIFT, STOPPED }

/** La discesa in corso, finché non è conclusa: dislivello dalla cima, durata, velocità adesso (m/s). */
data class LiveRun(
    val vertical: Double,
    val durationMs: Long,
    val speedNow: Double,
    /** Velocità massima della discesa finora (m/s), mediana su 3 punti come per le discese concluse. */
    val maxSpeed: Double = 0.0,
    /** L'analisi l'ha già registrata come ultima discesa: allora l'"ultima" conclusa è la precedente. */
    val countedAsLastRun: Boolean = false,
)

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
    /** Solo per le risalite: tempo da fermi prima di partire (coda all'impianto), in ms. */
    val waitMs: Long = 0,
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
    val liftTimeMs: Long get() = lifts.sumOf { it.durationMs }
    val waitTimeMs: Long get() = lifts.sumOf { it.waitMs }
    /** La discesa più lunga (distanza), se c'è. */
    val longestRun: Segment? get() = runs.maxByOrNull { it.distance }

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
    private const val ACTIVITY_WINDOW_MS = 45_000L
    /** Sotto questa velocità media (m/s) si è fermi. */
    private const val STOP_SPEED_MS = 0.8
    /** Velocità verticale (m/s) oltre la quale si sale o si scende davvero, non è rumore del GPS. */
    private const val VERTICAL_RATE_MS = 0.35
    /** In piano, sopra questa velocità (m/s) si sta sciando, non camminando. */
    private const val FLAT_SKI_SPEED_MS = 2.5
    /** Sopra questa velocità (m/s) calcolata, uno 0 dichiarato dal GPS non è credibile. */
    private const val ZERO_SPEED_DOUBT_MS = 3.0
    /** Un segmento che finisce entro questi punti dalla fine è ancora in corso. */
    private const val LIVE_TAIL_POINTS = 6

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
    /** Mezza finestra per decidere se si è fermi. */
    const val STOP_WINDOW_MS = 10_000L
    /** Una sosta più lunga prima di un impianto è una pausa, non una coda. */
    const val MAX_QUEUE_MS = 30 * 60_000L
    /** Velocità oltre i 200 km/h: errore GPS. */
    const val MAX_PLAUSIBLE_SPEED_MS = 55.0
    /** Un salto più lungo di così, a velocità impossibile, spezza la traccia. */
    const val MIN_JUMP_M = 200.0
    /** Salita oltre la quale si è sicuramente sull'impianto (oltre il rumore della quota GPS). */
    const val LIFT_CLIMB_M = 8.0
    /** Punti meno precisi di così non contano per la velocità massima. */
    const val MAX_ACCURACY_FOR_SPEED_M = 25f

    fun analyze(points: List<TrackPoint>): SessionStats {
        if (points.isEmpty()) return SessionStats.EMPTY
        val duration = points.last().time - points.first().time
        if (points.size < 2) return SessionStats.EMPTY.copy(durationMs = duration)

        var totalDistance = 0.0
        for (i in 1 until points.size) {
            if (points[i].time - points[i - 1].time <= MAX_GAP_MS) {
                totalDistance += distance(points[i - 1], points[i])
            }
        }

        // Ogni pezzo di traccia (separato da buchi o salti) si analizza da solo: i filtri sulla quota
        // non devono "attraversare" un salto.
        val segments = mutableListOf<Segment>()
        var maxAlt: Double? = null
        var minAlt: Double? = null
        for (chunk in chunks(points)) {
            val off = chunk.first
            val sub = points.subList(chunk.first, chunk.last + 1)
            if (sub.size < 2) continue
            val raw = cleanAltitudes(sub)
            if (raw[0].isNaN()) continue
            val alt = smoothedAltitudes(sub, raw, SMOOTH_HALF_WINDOW_MS)
            val altLight = smoothedAltitudes(sub, raw, LIGHT_SMOOTH_HALF_WINDOW_MS)
            val speeds = DoubleArray(sub.size) { pointSpeed(sub, it) }
            val stopped = stoppedFlags(sub)
            maxAlt = maxOf(maxAlt ?: Double.NEGATIVE_INFINITY, altLight.max())
            minAlt = minOf(minAlt ?: Double.POSITIVE_INFINITY, altLight.min())

            val all = sub.indices
            val pivots = zigzag(alt, all.first, all.last)
            var lastEnd = 0
            for (k in 0 until pivots.size - 1) {
                val seg = buildSegment(sub, alt, altLight, speeds, stopped, all, pivots[k], pivots[k + 1]) ?: continue
                val wait = if (seg.type == SegmentType.LIFT) queueTime(sub, stopped, lastEnd, seg.startIndex) else 0L
                segments += seg.copy(startIndex = seg.startIndex + off, endIndex = seg.endIndex + off, waitMs = wait)
                lastEnd = seg.endIndex
            }
        }

        return SessionStats(
            segments = segments,
            totalDistance = totalDistance,
            maxAltitude = maxAlt,
            minAltitude = minAlt,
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
    /** Salto di posizione impossibile (es. primo fix dopo un tunnel o una stazione al chiuso). */
    private fun isJump(a: TrackPoint, b: TrackPoint, dt: Long): Boolean {
        val d = distance(a, b)
        return d > MIN_JUMP_M && d / (dt.coerceAtLeast(1) / 1000.0) > MAX_PLAUSIBLE_SPEED_MS
    }

    private fun chunks(points: List<TrackPoint>): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        for (i in 1 until points.size) {
            val dt = points[i].time - points[i - 1].time
            if (dt > MAX_GAP_MS || isJump(points[i - 1], points[i], dt)) {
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
        stopped: BooleanArray,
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
        while (s < e && stopped[s + 1]) s++
        while (e > s && stopped[e]) e--
        if (type == SegmentType.LIFT) {
            // Un impianto sale sempre: la risalita parte dall'ultima sosta (la coda) prima che la quota salga
            // davvero, e finisce alla prima sosta dopo che ha smesso di salire. Così il tratto in piano fatto
            // pattinando fino alla partenza non finisce nella risalita.
            var low = s
            var c = s
            while (c < e && altLight[c] <= altLight[low] + LIFT_CLIMB_M) { if (altLight[c] < altLight[low]) low = c; c++ }
            var k = c
            while (k > s && !stopped[k]) k--
            s = if (stopped[k]) min(k + 1, e) else low

            var high = e
            c = e
            while (c > s && altLight[c] >= altLight[high] - LIFT_CLIMB_M) { if (altLight[c] > altLight[high]) high = c; c-- }
            k = c
            while (k < e && !stopped[k]) k++
            e = if (stopped[k]) max(k - 1, s) else high
        }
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

    /**
     * Coda prima di un impianto: la sosta continua subito prima della partenza, a ritroso fino a [from].
     * Oltre [MAX_QUEUE_MS] non è una coda ma una pausa (pranzo, rifugio) e non si conta.
     */
    private fun queueTime(points: List<TrackPoint>, stopped: BooleanArray, from: Int, to: Int): Long {
        var i = to
        while (i > from && stopped[i - 1] && points[i].time - points[i - 1].time <= MAX_GAP_MS) i--
        val ms = points[to].time - points[i].time
        return if (ms > MAX_QUEUE_MS) 0 else ms
    }

    /**
     * Per ogni punto: fermo o in movimento, dalla velocità media sulla posizione in una finestra di ±[STOP_WINDOW_MS].
     * Più robusto della velocità istantanea del GPS, che da fermi oscilla e a volte supera la soglia.
     */
    internal fun stoppedFlags(points: List<TrackPoint>): BooleanArray {
        val out = BooleanArray(points.size)
        var lo = 0
        var hi = 0
        for (i in points.indices) {
            val t = points[i].time
            while (points[lo].time < t - STOP_WINDOW_MS) lo++
            if (hi < i) hi = i
            while (hi + 1 < points.size && points[hi + 1].time <= t + STOP_WINDOW_MS) hi++
            val a = minOf(lo, maxOf(0, i - 1))
            val b = maxOf(hi, minOf(points.lastIndex, i + 1))
            val dt = (points[b].time - points[a].time) / 1000.0
            out[i] = dt <= 0 || distance(points[a], points[b]) / dt < STOPPED_SPEED_MS
        }
        return out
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
        val moved = movedSpeed(points, i)
        // alcuni GPS dichiarano 0 anche in movimento: se la posizione si è spostata chiaramente, vale lo spostamento
        if (measured != null && measured <= MAX_PLAUSIBLE_SPEED_MS && !(measured == 0.0 && moved > ZERO_SPEED_DOUBT_MS)) {
            return measured
        }
        return moved
    }

    /** Velocità ricavata dallo spostamento rispetto al punto precedente (0 se non plausibile). */
    private fun movedSpeed(points: List<TrackPoint>, i: Int): Double {
        if (i == 0) return 0.0
        val p = points[i]
        val prev = points[i - 1]
        val dt = (p.time - prev.time) / 1000.0
        if (dt <= 0 || dt * 1000 > MAX_GAP_MS) return 0.0
        val v = distance(prev, p) / dt
        return if (v <= MAX_PLAUSIBLE_SPEED_MS) v else 0.0
    }

    /** Distanza orizzontale (formula dell'emisenoverso) in metri. */
    /**
     * Stima rapida di cosa sta succedendo negli ultimi [windowMs]: in risalita (sale a velocità costante),
     * in discesa (scende, o si muove svelto in piano), fermo. Null se i punti non bastano per dirlo.
     * Non usa i tratti dell'analisi completa, che vengono confermati solo a cose fatte.
     */
    fun currentActivity(points: List<TrackPoint>, windowMs: Long = ACTIVITY_WINDOW_MS): Activity? {
        if (points.size < 2) return null
        val last = points.last()
        val window = points.subList(points.indexOfFirst { it.time >= last.time - windowMs }, points.size)
        // da fermi si salva un punto ogni 30 s: pochi punti in finestra vuol dire fermo
        if (window.size < 3) return if (window.size == 2 || points.size > 2) Activity.STOPPED else null
        val seconds = (window.last().time - window.first().time) / 1000.0
        if (seconds < 10) return null
        var meters = 0.0
        for (i in 1 until window.size) meters += distance(window[i - 1], window[i])
        val speed = meters / seconds
        if (speed < STOP_SPEED_MS) return Activity.STOPPED

        val alts = window.mapNotNull { it.altitude }
        if (alts.size >= 6) {
            val third = alts.size / 3
            val climb = alts.takeLast(third).average() - alts.take(third).average()
            val rate = climb / seconds
            if (rate > VERTICAL_RATE_MS) return Activity.LIFT
            if (rate < -VERTICAL_RATE_MS) return Activity.RUN
        }
        return if (speed > FLAT_SKI_SPEED_MS) Activity.RUN else Activity.STOPPED
    }

    /**
     * La discesa in corso: dal punto più alto dopo l'ultima risalita fino ad adesso.
     * Se l'analisi ha già aperto la discesa come segmento (finisce in fondo alla traccia), si parte da lì.
     */
    fun liveRun(points: List<TrackPoint>, stats: SessionStats): LiveRun? {
        if (points.size < 3) return null
        val last = stats.segments.lastOrNull()
        val ongoing = last != null && last.type == SegmentType.RUN && last.endIndex >= points.size - LIVE_TAIL_POINTS
        val from = when {
            last == null -> 0
            ongoing -> last.startIndex
            else -> last.endIndex
        }.coerceIn(0, points.size - 2)
        val window = points.subList(from, points.size)
        val topIndex = window.indices.filter { window[it].altitude != null }.maxByOrNull { window[it].altitude!! } ?: return null
        val top = window[topIndex]
        val now = points.last()
        val vertical = (top.altitude!! - (now.altitude ?: return null)).coerceAtLeast(0.0)
        // velocità del telefono se c'è, altrimenti dagli spostamenti degli ultimi ~10 s
        val prev = points[(points.size - 6).coerceAtLeast(from)]
        val moved = if (now.time > prev.time) distance(prev, now) / ((now.time - prev.time) / 1000.0) else 0.0
        val speed = now.speed?.toDouble()?.takeIf { it > 0.0 } ?: moved
        val speeds = (topIndex until window.size).map { pointSpeed(window, it) }
        val maxSpeed = speeds.indices.maxOfOrNull { i ->
            val a = speeds[maxOf(0, i - 1)]; val b = speeds[i]; val c = speeds[minOf(speeds.size - 1, i + 1)]
            maxOf(minOf(a, b), minOf(maxOf(a, b), c))
        } ?: 0.0
        return LiveRun(vertical, (now.time - top.time).coerceAtLeast(0L), speed, maxSpeed, countedAsLastRun = ongoing)
    }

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
