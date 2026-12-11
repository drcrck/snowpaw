package io.github.drcrck.snowpaw.data

import android.content.Context
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Unico punto di accesso ai dati. Oggi salva solo in locale (e Android ne fa il backup su Google);
 * quando arriverà l'account cloud, la sincronizzazione si aggancerà qui.
 */
class SnowpawRepository private constructor(private val dao: SessionDao) {

    fun observeSessions(): Flow<List<SessionEntity>> = dao.observeFinished()

    suspend fun session(id: Long): SessionEntity? = dao.getSession(id)

    suspend fun startSession(time: Long): Long = dao.insertSession(SessionEntity(startTime = time))

    /** La registrazione rimasta aperta (es. il servizio è stato riavviato dal sistema). */
    suspend fun openSession(): SessionEntity? = dao.openSessions().firstOrNull()

    suspend fun addPoint(sessionId: Long, point: TrackPoint) = dao.insertPoint(point.toEntity(sessionId))

    suspend fun points(sessionId: Long): List<TrackPoint> = dao.points(sessionId).map { it.toTrackPoint() }

    /**
     * Chiude la giornata e ne salva le statistiche, che restituisce. Una registrazione senza discese
     * e più corta di [MIN_KEPT_MS] (una prova, un avvio per sbaglio) viene cancellata: in quel caso null.
     */
    suspend fun finishSession(id: Long): SessionEntity? {
        val session = dao.getSession(id) ?: return null
        val points = points(id)
        if (points.size < 2) {
            dao.deleteSession(id)
            return null
        }
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        if (stats.runCount == 0 && points.last().time - points.first().time < MIN_KEPT_MS) {
            dao.deleteSession(id)
            return null
        }
        val finished = session.withStats(stats, endTime = points.last().time)
        dao.updateSession(finished)
        return finished
    }

    /** Riallinea le statistiche salvate a quelle appena calcolate (es. dopo un miglioramento dell'analisi). */
    suspend fun refreshStats(session: SessionEntity, stats: SessionStats): SessionEntity {
        val updated = session.withStats(stats, endTime = session.endTime ?: return session)
        if (updated != session) dao.updateSession(updated)
        return updated
    }

    /** Chiude le registrazioni rimaste aperte dopo un arresto anomalo dell'app. */
    suspend fun finalizeOrphans() {
        dao.openSessions().forEach { finishSession(it.id) }
    }

    suspend fun delete(id: Long) = dao.deleteSession(id)

    suspend fun rename(session: SessionEntity, name: String?) =
        dao.updateSession(session.copy(name = name?.trim()?.ifBlank { null }))

    suspend fun setResort(session: SessionEntity, resort: String?): SessionEntity {
        if (resort == null || session.resort == resort) return session
        return session.copy(resort = resort).also { dao.updateSession(it) }
    }

    /** Tutte le giornate concluse, con i loro punti, per il backup. */
    suspend fun allForBackup(): List<Pair<SessionEntity, List<TrackPoint>>> =
        dao.allFinished().map { it to points(it.id) }

    /** Importa una giornata da backup; le giornate già presenti (stessa ora d'inizio) vengono saltate. */
    suspend fun importSession(session: SessionEntity, points: List<TrackPoint>): Boolean {
        if (dao.countByStart(session.startTime) > 0) return false
        val id = dao.insertSession(session.copy(id = 0))
        points.chunked(2_000).forEach { chunk -> dao.insertPoints(chunk.map { it.toEntity(id) }) }
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        dao.updateSession(session.copy(id = id).withStats(stats, endTime = session.endTime ?: points.last().time))
        return true
    }

    private fun SessionEntity.withStats(stats: SessionStats, endTime: Long) = copy(
        endTime = endTime,
        runCount = stats.runCount,
        verticalDrop = stats.verticalDrop,
        skiDistance = stats.skiDistance,
        totalDistance = stats.totalDistance,
        maxSpeed = stats.maxSpeed,
        maxAltitude = stats.maxAltitude,
        minAltitude = stats.minAltitude,
        skiTimeMs = stats.skiTimeMs,
    )

    companion object {
        /** Sotto questa durata, senza discese, una registrazione non si tiene. */
        const val MIN_KEPT_MS = 5 * 60_000L

        @Volatile
        private var instance: SnowpawRepository? = null

        fun get(context: Context): SnowpawRepository = instance ?: synchronized(this) {
            instance ?: SnowpawRepository(AppDatabase.get(context).sessionDao()).also { instance = it }
        }
    }
}
