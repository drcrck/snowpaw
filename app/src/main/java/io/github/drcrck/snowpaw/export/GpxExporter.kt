package io.github.drcrck.snowpaw.export

import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import java.io.File
import java.time.Instant
import java.util.Locale

/** Esporta una giornata in GPX 1.1, apribile da Strava, Google Earth, Komoot, ecc. */
object GpxExporter {

    fun write(file: File, name: String, points: List<TrackPoint>) {
        file.parentFile?.mkdirs()
        file.bufferedWriter().use { w ->
            w.write("""<?xml version="1.0" encoding="UTF-8"?>""")
            w.write("\n<gpx version=\"1.1\" creator=\"Snowpaw\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
            w.write("  <metadata><name>${escape(name)}</name>")
            points.firstOrNull()?.let { w.write("<time>${Instant.ofEpochMilli(it.time)}</time>") }
            w.write("</metadata>\n")
            w.write("  <trk>\n    <name>${escape(name)}</name>\n    <type>skiing</type>\n    <trkseg>\n")
            var prev: TrackPoint? = null
            for (p in points) {
                // un buco lungo nel tracciato apre un nuovo segmento
                if (prev != null && p.time - prev.time > SkiAnalyzer.MAX_GAP_MS) {
                    w.write("    </trkseg>\n    <trkseg>\n")
                }
                w.write(String.format(Locale.US, "      <trkpt lat=\"%.7f\" lon=\"%.7f\">", p.lat, p.lon))
                p.altitude?.let { w.write(String.format(Locale.US, "<ele>%.1f</ele>", it)) }
                w.write("<time>${Instant.ofEpochMilli(p.time)}</time></trkpt>\n")
                prev = p
            }
            w.write("    </trkseg>\n  </trk>\n</gpx>\n")
        }
    }

    private fun escape(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
