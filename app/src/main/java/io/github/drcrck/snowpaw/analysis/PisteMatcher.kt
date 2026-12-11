package io.github.drcrck.snowpaw.analysis

import kotlin.math.cos
import kotlin.math.hypot

/** Difficoltà di una pista secondo OpenStreetMap (piste:difficulty). */
enum class Difficulty {
    NOVICE, EASY, INTERMEDIATE, ADVANCED, EXPERT, FREERIDE, UNKNOWN;

    companion object {
        fun fromOsm(value: String?): Difficulty = when (value) {
            "novice" -> NOVICE
            "easy" -> EASY
            "intermediate" -> INTERMEDIATE
            "advanced" -> ADVANCED
            "expert", "extreme" -> EXPERT
            "freeride" -> FREERIDE
            else -> UNKNOWN
        }
    }
}

enum class WayKind { PISTE, LIFT }

/** Una pista o un impianto di OpenStreetMap, con la geometria come lista di (lat, lon). */
data class SkiWay(
    val id: Long,
    val kind: WayKind,
    val name: String?,
    val ref: String?,
    val difficulty: Difficulty,
    /** Valore di aerialway (chair_lift, gondola, drag_lift…), solo per gli impianti. */
    val liftType: String?,
    val geometry: List<Pair<Double, Double>>,
) {
    /** Chiave con cui si contano i voti: tratti diversi della stessa pista hanno lo stesso nome. */
    internal val voteKey: String get() = name ?: ref?.let { "ref:$it" } ?: "id:$id"
}

/**
 * Abbina le discese alle piste e le risalite agli impianti di OpenStreetMap.
 *
 * Per ogni tratto si prendono fino a [SAMPLES] punti; ciascuno "vota" la pista (o l'impianto) più vicina
 * entro una distanza massima. Vince la più votata, se ha almeno [MIN_SHARE] dei voti: così una discesa che
 * attraversa brevemente un'altra pista resta assegnata a quella su cui ha passato più tempo.
 */
object PisteMatcher {
    const val SAMPLES = 30
    const val MAX_PISTE_DISTANCE_M = 50.0
    const val MAX_LIFT_DISTANCE_M = 40.0
    const val MIN_SHARE = 0.3

    fun match(points: List<TrackPoint>, segment: Segment, ways: List<SkiWay>): SkiWay? {
        val kind = if (segment.type == SegmentType.RUN) WayKind.PISTE else WayKind.LIFT
        val candidates = ways.filter { it.kind == kind && it.geometry.size >= 2 }
        if (candidates.isEmpty()) return null
        val maxDistance = if (kind == WayKind.PISTE) MAX_PISTE_DISTANCE_M else MAX_LIFT_DISTANCE_M

        val count = segment.endIndex - segment.startIndex + 1
        val step = maxOf(1, count / SAMPLES)
        val votes = HashMap<String, Int>()
        val best = HashMap<String, SkiWay>()
        var samples = 0
        var i = segment.startIndex
        while (i <= segment.endIndex) {
            samples++
            val p = points[i]
            var nearest: SkiWay? = null
            var nearestDist = maxDistance
            for (way in candidates) {
                val d = distanceToWay(p.lat, p.lon, way.geometry)
                if (d < nearestDist) { nearestDist = d; nearest = way }
            }
            nearest?.let {
                votes.merge(it.voteKey, 1, Int::plus)
                // a parità di nome preferisce il tratto con più informazioni
                val prev = best[it.voteKey]
                if (prev == null || (prev.difficulty == Difficulty.UNKNOWN && it.difficulty != Difficulty.UNKNOWN)) {
                    best[it.voteKey] = it
                }
            }
            i += step
        }
        val winner = votes.maxByOrNull { it.value } ?: return null
        return if (winner.value >= samples * MIN_SHARE) best[winner.key] else null
    }

    /** Distanza in metri da un punto alla spezzata (proiezione locale equirettangolare). */
    internal fun distanceToWay(lat: Double, lon: Double, geometry: List<Pair<Double, Double>>): Double {
        val mLat = 111_320.0
        val mLon = 111_320.0 * cos(Math.toRadians(lat))
        var best = Double.MAX_VALUE
        for (k in 0 until geometry.size - 1) {
            val ax = (geometry[k].second - lon) * mLon
            val ay = (geometry[k].first - lat) * mLat
            val bx = (geometry[k + 1].second - lon) * mLon
            val by = (geometry[k + 1].first - lat) * mLat
            val dx = bx - ax
            val dy = by - ay
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / len2).coerceIn(0.0, 1.0)
            val d = hypot(ax + t * dx, ay + t * dy)
            if (d < best) best = d
        }
        return best
    }
}
