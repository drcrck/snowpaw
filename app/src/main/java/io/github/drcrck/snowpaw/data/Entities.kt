package io.github.drcrck.snowpaw.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.drcrck.snowpaw.analysis.TrackPoint

/**
 * Una giornata sugli sci. Le statistiche sono una copia di quelle calcolate da SkiAnalyzer alla fine
 * della registrazione, così l'elenco delle giornate non deve rileggere migliaia di punti.
 */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTime: Long,
    /** null finché la registrazione è in corso. */
    val endTime: Long? = null,
    val name: String? = null,
    val runCount: Int = 0,
    val verticalDrop: Double = 0.0,
    val skiDistance: Double = 0.0,
    val totalDistance: Double = 0.0,
    /** m/s */
    val maxSpeed: Double = 0.0,
    val maxAltitude: Double? = null,
    val minAltitude: Double? = null,
    val skiTimeMs: Long = 0,
    /** Nome del comprensorio da OpenStreetMap, se trovato. */
    val resort: String? = null,
)

@Entity(
    tableName = "points",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val time: Long,
    val lat: Double,
    val lon: Double,
    val altitude: Double?,
    val speed: Float?,
    val accuracy: Float?,
)

fun TrackPointEntity.toTrackPoint() = TrackPoint(time, lat, lon, altitude, speed, accuracy)

fun TrackPoint.toEntity(sessionId: Long) =
    TrackPointEntity(sessionId = sessionId, time = time, lat = lat, lon = lon, altitude = altitude, speed = speed, accuracy = accuracy)
