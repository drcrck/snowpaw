package io.github.drcrck.snowpaw.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.data.SnowpawRepository
import io.github.drcrck.snowpaw.export.GpxExporter
import io.github.drcrck.snowpaw.tracking.LiveState
import io.github.drcrck.snowpaw.tracking.TrackingState
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class SessionDetail(
    val session: SessionEntity,
    val points: List<TrackPoint>,
    val stats: SessionStats,
)

data class SeasonSummary(
    val label: String,
    val days: Int,
    val runs: Int,
    val verticalDrop: Double,
    val skiDistance: Double,
    val maxSpeed: Double,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SnowpawRepository.get(app)

    val live: StateFlow<LiveState> = TrackingState.state

    val sessions: StateFlow<List<SessionEntity>> = repo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Riepilogo della stagione più recente. */
    val season: StateFlow<SeasonSummary?> = repo.observeSessions()
        .map { list ->
            val latest = list.firstOrNull() ?: return@map null
            val year = Format.seasonStartYear(latest.startTime)
            val inSeason = list.filter { Format.seasonStartYear(it.startTime) == year }
            SeasonSummary(
                label = Format.seasonLabel(year),
                days = inSeason.size,
                runs = inSeason.sumOf { it.runCount },
                verticalDrop = inSeason.sumOf { it.verticalDrop },
                skiDistance = inSeason.sumOf { it.skiDistance },
                maxSpeed = inSeason.maxOfOrNull { it.maxSpeed } ?: 0.0,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        // Registrazioni rimaste aperte dopo un crash, senza servizio attivo: si chiudono.
        viewModelScope.launch {
            if (!TrackingState.state.value.recording) repo.finalizeOrphans()
        }
    }

    suspend fun loadDetail(id: Long): SessionDetail? {
        val session = repo.session(id) ?: return null
        val points = repo.points(id)
        val stats = withContext(Dispatchers.Default) { SkiAnalyzer.analyze(points) }
        return SessionDetail(repo.refreshStats(session, stats), points, stats)
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.delete(id) }
    }

    /** Scrive il GPX nella cache dell'app e restituisce il file da condividere. */
    suspend fun exportGpx(id: Long): File? = withContext(Dispatchers.IO) {
        val session = repo.session(id) ?: return@withContext null
        val points = repo.points(id)
        if (points.isEmpty()) return@withContext null
        val name = session.name ?: "Snowpaw – ${Format.day(session.startTime)}"
        val stamp = java.time.Instant.ofEpochMilli(session.startTime)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val dir = File(getApplication<Application>().cacheDir, "exports")
        dir.listFiles()?.forEach { it.delete() }
        File(dir, "snowpaw-$stamp.gpx").also { GpxExporter.write(it, name, points) }
    }
}
