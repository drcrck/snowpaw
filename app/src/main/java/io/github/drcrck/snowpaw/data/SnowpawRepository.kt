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
     * Chiude la giornata e ne salva le statistiche. Non tiene una registrazione senza posizioni
     * (il GPS non ha mai preso) né una senza discese più corta di [MIN_KEPT_MS] (una prova, un avvio
     * per sbaglio): in quei casi la cancella e dice perché.
     */
    suspend fun finishSession(id: Long): FinishResult {
        val session = dao.getSession(id) ?: return FinishResult(null, DiscardReason.NO_GPS)
        val points = points(id)
        if (points.size < 2) {
            dao.deleteSession(id)
            return FinishResult(null, DiscardReason.NO_GPS)
        }
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        if (isTooShort(points.last().time - points.first().time, stats.runCount)) {
            dao.deleteSession(id)
            return FinishResult(null, DiscardReason.TOO_SHORT)
        }
        val finished = session.withStats(stats, endTime = points.last().time)
        dao.updateSession(finished)
        return FinishResult(finished, null)
    }

    /**
     * Cosa farebbe [finishSession] adesso, senza chiudere nulla: null se la giornata verrebbe tenuta.
     * Il dialogo di Stop lo usa al posto delle statistiche live, che il servizio ricalcola solo ogni
     * qualche punto e possono non vedere ancora una discesa che il salvataggio troverà.
     */
    suspend fun discardReason(id: Long): DiscardReason? {
        val points = points(id)
        if (points.size < 2) return DiscardReason.NO_GPS
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        return if (isTooShort(points.last().time - points.first().time, stats.runCount)) DiscardReason.TOO_SHORT else null
    }

    /** Riallinea le statistiche salvate a quelle appena calcolate (es. dopo un miglioramento dell'analisi). */
    suspend fun refreshStats(session: SessionEntity, stats: SessionStats): SessionEntity {
        val updated = session.withStats(stats, endTime = session.endTime ?: return session)
        if (updated != session) dao.updateSession(updated)
        return updated
    }

    /** Chiude le registrazioni rimaste aperte dopo un arresto anomalo dell'app. */
    suspend fun finalizeOrphans() {
        dao.openSessions().forEach {
            // una giornata rimasta aperta: il servizio è stato ucciso senza riavviarsi
            val result = finishSession(it.id)
            io.github.drcrck.snowpaw.util.DiagLog.log(
                "SVC", "orphan session ${it.id} closed at app start: ${result.session?.let { s -> "${s.runCount} runs" } ?: "discarded ${result.discarded}"}",
            )
        }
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

        /** La stessa regola di [finishSession], per avvisare prima di fermare. */
        fun isTooShort(durationMs: Long, runCount: Int) = runCount == 0 && durationMs < MIN_KEPT_MS

        @Volatile
        private var instance: SnowpawRepository? = null

        fun get(context: Context): SnowpawRepository = instance ?: synchronized(this) {
            instance ?: SnowpawRepository(AppDatabase.get(context).sessionDao()).also { instance = it }
        }
    }
}

/** Perché una registrazione non è stata tenuta. */
enum class DiscardReason { NO_GPS, TOO_SHORT }

/** Esito della chiusura: la giornata salvata, oppure il motivo per cui è stata scartata. */
data class FinishResult(val session: SessionEntity?, val discarded: DiscardReason?)
