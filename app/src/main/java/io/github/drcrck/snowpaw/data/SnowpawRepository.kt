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
     * Chiude la giornata e ne salva le statistiche. Una registrazione con meno di 2 punti
     * non serve a nulla e viene cancellata: in quel caso restituisce false.
     */
    suspend fun finishSession(id: Long): Boolean {
        val session = dao.getSession(id) ?: return false
        val points = points(id)
        if (points.size < 2) {
            dao.deleteSession(id)
            return false
        }
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        dao.updateSession(session.withStats(stats, endTime = points.last().time))
        return true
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
        @Volatile
        private var instance: SnowpawRepository? = null

        fun get(context: Context): SnowpawRepository = instance ?: synchronized(this) {
            instance ?: SnowpawRepository(AppDatabase.get(context).sessionDao()).also { instance = it }
        }
    }
}
