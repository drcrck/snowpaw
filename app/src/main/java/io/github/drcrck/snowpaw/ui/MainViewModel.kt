package io.github.drcrck.snowpaw.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.analysis.PisteMatcher
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.SkiWay
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.OsmSkiData
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.data.SnowpawRepository
import io.github.drcrck.snowpaw.export.BackupFile
import io.github.drcrck.snowpaw.export.GpxExporter
import io.github.drcrck.snowpaw.export.ShareCard
import io.github.drcrck.snowpaw.export.ShareCardText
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
import java.time.Instant
import java.time.ZoneId

data class SessionDetail(
    val session: SessionEntity,
    val points: List<TrackPoint>,
    val stats: SessionStats,
)

/** Pista o impianto abbinato a ciascun tratto (stesso ordine di stats.segments), null se sconosciuto. */
data class PisteInfo(val resort: String?, val labels: List<SkiWay?>)

data class SeasonSummary(
    val label: String,
    val days: Int,
    val runs: Int,
    val verticalDrop: Double,
    val skiDistance: Double,
    val maxSpeed: Double,
)

data class Records(
    val lifetime: SeasonSummary,
    val seasons: List<SeasonSummary>,
    val topSpeed: SessionEntity?,
    val mostVertical: SessionEntity?,
    val mostRuns: SessionEntity?,
    val longestDay: SessionEntity?,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = SnowpawRepository.get(app)
    private val osm = OsmSkiData(app)

    val live: StateFlow<LiveState> = TrackingState.state

    val sessions: StateFlow<List<SessionEntity>> = repo.observeSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Riepilogo della stagione più recente. */
    val season: StateFlow<SeasonSummary?> = repo.observeSessions()
        .map { list ->
            val latest = list.firstOrNull() ?: return@map null
            val year = Format.seasonStartYear(latest.startTime)
            summary(Format.seasonLabel(year), list.filter { Format.seasonStartYear(it.startTime) == year })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val records: StateFlow<Records?> = repo.observeSessions()
        .map { list ->
            if (list.isEmpty()) return@map null
            Records(
                lifetime = summary("", list),
                seasons = list.groupBy { Format.seasonStartYear(it.startTime) }
                    .toSortedMap(compareByDescending { it })
                    .map { (year, days) -> summary(Format.seasonLabel(year), days) },
                topSpeed = list.maxByOrNull { it.maxSpeed },
                mostVertical = list.maxByOrNull { it.verticalDrop },
                mostRuns = list.maxByOrNull { it.runCount },
                longestDay = list.maxByOrNull { it.skiDistance },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun summary(label: String, days: List<SessionEntity>) = SeasonSummary(
        label = label,
        days = days.size,
        runs = days.sumOf { it.runCount },
        verticalDrop = days.sumOf { it.verticalDrop },
        skiDistance = days.sumOf { it.skiDistance },
        maxSpeed = days.maxOfOrNull { it.maxSpeed } ?: 0.0,
    )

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

    /** Nomi di piste e impianti da OpenStreetMap (serve la rete la prima volta, poi resta in cache). */
    suspend fun loadPistes(detail: SessionDetail): PisteInfo? {
        val data = osm.load(detail.session.id, detail.points) ?: return null
        val labels = withContext(Dispatchers.Default) {
            detail.stats.segments.map { PisteMatcher.match(detail.points, it, data.ways) }
        }
        repo.setResort(detail.session, data.resort)
        return PisteInfo(data.resort, labels)
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repo.delete(id)
            osm.forget(id)
        }
    }

    fun rename(session: SessionEntity, name: String) {
        viewModelScope.launch { repo.rename(session, name) }
    }

    private fun exportDir() = File(getApplication<Application>().cacheDir, "exports").apply {
        listFiles()?.forEach { it.delete() }
    }

    private fun stamp(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Scrive il GPX nella cache dell'app e restituisce il file da condividere. */
    suspend fun exportGpx(id: Long): File? = withContext(Dispatchers.IO) {
        val session = repo.session(id) ?: return@withContext null
        val points = repo.points(id)
        if (points.isEmpty()) return@withContext null
        val name = session.name ?: "Snowpaw – ${Format.day(session.startTime)}"
        File(exportDir(), "snowpaw-${stamp(session.startTime)}.gpx").also { GpxExporter.write(it, name, points) }
    }

    /** Genera l'immagine della giornata da condividere. */
    suspend fun shareImage(detail: SessionDetail, pistes: PisteInfo?, runColors: List<Int>): File =
        withContext(Dispatchers.Default) {
            val ctx = getApplication<Application>()
            val s = detail.session
            val stats = detail.stats
            val text = ShareCardText(
                title = s.name ?: Format.day(s.startTime),
                subtitle = listOfNotNull(
                    if (s.name != null) Format.day(s.startTime) else null,
                    pistes?.resort ?: s.resort,
                ).joinToString(" · ").ifBlank { null },
                stats = listOf(
                    ctx.getString(R.string.stat_runs) to stats.runCount.toString(),
                    ctx.getString(R.string.stat_vertical) to Format.meters(stats.verticalDrop),
                    ctx.getString(R.string.stat_top_speed) to Format.speed(stats.maxSpeed),
                    ctx.getString(R.string.stat_ski_distance) to Format.distance(stats.skiDistance),
                    ctx.getString(R.string.stat_ski_time) to Format.duration(stats.skiTimeMs),
                    ctx.getString(R.string.stat_max_altitude) to Format.meters(stats.maxAltitude),
                ),
                footer = ctx.getString(R.string.share_footer),
            )
            val colors = stats.segments.withIndex()
                .filter { it.value.type == SegmentType.RUN }
                .map { runColors.getOrElse(it.index) { TrackColorsArgb.RUN } }
            ShareCard.render(detail.points, stats, colors, text, File(exportDir(), "snowpaw-${stamp(s.startTime)}.png"))
        }

    /** Backup di tutte le giornate nel file scelto dall'utente. Restituisce quante giornate. */
    suspend fun exportBackup(uri: Uri): Int = withContext(Dispatchers.IO) {
        val all = repo.allForBackup()
        getApplication<Application>().contentResolver.openOutputStream(uri)?.use { BackupFile.write(it, all) }
            ?: error("cannot open file")
        all.size
    }

    /** Importa un backup; restituisce (importate, già presenti). */
    suspend fun importBackup(uri: Uri): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var added = 0
        var skipped = 0
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
            BackupFile.read(input) { session, points ->
                if (repo.importSession(session, points)) added++ else skipped++
            }
        } ?: error("cannot open file")
        added to skipped
    }
}
