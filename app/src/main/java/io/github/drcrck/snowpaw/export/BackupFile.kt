package io.github.drcrck.snowpaw.export

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.SessionEntity
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Backup completo su file: JSON compresso con gzip (estensione .snowpaw), formato aperto e documentato:
 *
 * ```
 * { "format": "snowpaw-backup", "version": 1,
 *   "sessions": [ { "startTime": …, "endTime": …, "name": …, "resort": …,
 *                   "points": [ [time, lat, lon, altitude|null, speed|null, accuracy|null], … ] } ] }
 * ```
 * Le statistiche non sono salvate: vengono ricalcolate all'importazione.
 */
object BackupFile {
    private const val FORMAT = "snowpaw-backup"
    private const val VERSION = 1

    fun write(out: OutputStream, sessions: List<Pair<SessionEntity, List<TrackPoint>>>) {
        JsonWriter(GZIPOutputStream(out).bufferedWriter()).use { w ->
            w.beginObject()
            w.name("format").value(FORMAT)
            w.name("version").value(VERSION.toLong())
            w.name("sessions").beginArray()
            for ((s, points) in sessions) {
                w.beginObject()
                w.name("startTime").value(s.startTime)
                w.name("endTime").value(s.endTime)
                w.name("name").value(s.name)
                w.name("resort").value(s.resort)
                w.name("points").beginArray()
                for (p in points) {
                    w.beginArray()
                    w.value(p.time).value(p.lat).value(p.lon)
                    if (p.altitude != null) w.value(p.altitude) else w.nullValue()
                    if (p.speed != null) w.value(p.speed.toDouble()) else w.nullValue()
                    if (p.accuracy != null) w.value(p.accuracy.toDouble()) else w.nullValue()
                    w.endArray()
                }
                w.endArray()
                w.endObject()
            }
            w.endArray()
            w.endObject()
        }
    }

    /** Legge il backup e passa ogni giornata a [onSession] man mano, senza tenere tutto in memoria. */
    suspend fun read(input: InputStream, onSession: suspend (SessionEntity, List<TrackPoint>) -> Unit) {
        JsonReader(GZIPInputStream(input).bufferedReader()).use { r ->
            r.beginObject()
            var format: String? = null
            while (r.hasNext()) {
                when (r.nextName()) {
                    "format" -> format = r.nextString()
                    "sessions" -> {
                        require(format == FORMAT) { "Not a Snowpaw backup" }
                        r.beginArray()
                        while (r.hasNext()) readSession(r, onSession)
                        r.endArray()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
        }
    }

    private suspend fun readSession(r: JsonReader, onSession: suspend (SessionEntity, List<TrackPoint>) -> Unit) {
        var start = 0L
        var end: Long? = null
        var name: String? = null
        var resort: String? = null
        val points = ArrayList<TrackPoint>()
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "startTime" -> start = r.nextLong()
                "endTime" -> end = r.nullableLong()
                "name" -> name = r.nullableString()
                "resort" -> resort = r.nullableString()
                "points" -> {
                    r.beginArray()
                    while (r.hasNext()) {
                        r.beginArray()
                        points += TrackPoint(
                            time = r.nextLong(),
                            lat = r.nextDouble(),
                            lon = r.nextDouble(),
                            altitude = r.nullableDouble(),
                            speed = r.nullableDouble()?.toFloat(),
                            accuracy = r.nullableDouble()?.toFloat(),
                        )
                        r.endArray()
                    }
                    r.endArray()
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        if (points.size >= 2) {
            onSession(SessionEntity(startTime = start, endTime = end ?: points.last().time, name = name, resort = resort), points)
        }
    }

    private fun JsonReader.nullableString(): String? = if (peek() == JsonToken.NULL) { nextNull(); null } else nextString()
    private fun JsonReader.nullableLong(): Long? = if (peek() == JsonToken.NULL) { nextNull(); null } else nextLong()
    private fun JsonReader.nullableDouble(): Double? = if (peek() == JsonToken.NULL) { nextNull(); null } else nextDouble()
}
