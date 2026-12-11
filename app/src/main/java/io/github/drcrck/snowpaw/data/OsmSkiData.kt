package io.github.drcrck.snowpaw.data

import android.content.Context
import android.util.Log
import io.github.drcrck.snowpaw.BuildConfig
import io.github.drcrck.snowpaw.analysis.Difficulty
import io.github.drcrck.snowpaw.analysis.SkiWay
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.analysis.WayKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Piste, impianti e nome del comprensorio attorno a una giornata. */
data class SkiAreaData(val resort: String?, val ways: List<SkiWay>)

/**
 * Scarica da OpenStreetMap (Overpass API) piste e impianti nell'area della giornata, una sola volta:
 * la risposta resta in cache nei file dell'app. La registrazione non ne ha bisogno: serve solo per
 * dare un nome alle discese quando si apre una giornata, se c'è rete.
 */
class OsmSkiData(context: Context) {
    private val cacheDir = File(context.filesDir, "osm").apply { mkdirs() }

    suspend fun load(sessionId: Long, points: List<TrackPoint>): SkiAreaData? = withContext(Dispatchers.IO) {
        if (points.size < 2) return@withContext null
        val cache = File(cacheDir, "$sessionId.json")
        val json = if (cache.exists()) {
            cache.readText()
        } else {
            val text = download(points) ?: run { delay(RETRY_DELAY_MS); download(points) } ?: return@withContext null
            cache.writeText(text)
            text
        }
        runCatching { parse(json, points) }.getOrNull()
    }

    fun forget(sessionId: Long) {
        File(cacheDir, "$sessionId.json").delete()
    }

    /** Prova i server Overpass in ordine: quello principale è spesso pieno. */
    private fun download(points: List<TrackPoint>): String? {
        val query = query(points)
        for (url in OVERPASS_URLS) {
            try {
                return post(url, query)
            } catch (e: Exception) {
                Log.w(TAG, "Overpass $url: ${e.message}")
            }
        }
        return null
    }

    private fun query(points: List<TrackPoint>): String {
        val pad = 0.004 // circa 400 m attorno alla traccia
        val s = points.minOf { it.lat } - pad
        val n = points.maxOf { it.lat } + pad
        val w = points.minOf { it.lon } - pad
        val e = points.maxOf { it.lon } + pad
        val bbox = "$s,$w,$n,$e"
        val query = """
            [out:json][timeout:30];
            (way["piste:type"="downhill"]($bbox);way["aerialway"]["aerialway"!~"station|pylon|goods|zip_line"]($bbox);)->.s;
            .s out tags geom;
            (way["landuse"="winter_sports"]["name"]($bbox);relation["landuse"="winter_sports"]["name"]($bbox);)->.a;
            .a out tags center;
        """.trimIndent()
        return query
    }

    private fun post(url: String, query: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15_000
        conn.readTimeout = 45_000
        conn.doOutput = true
        conn.setRequestProperty("User-Agent", "Snowpaw/${BuildConfig.VERSION_NAME} (+https://github.com/drcrck/snowpaw)")
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            // una risposta valida ha sempre "elements"; i server pieni a volte rispondono 200 con un errore
            if (!text.contains("\"elements\"") || text.contains("\"remark\": \"runtime error")) error("bad response")
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(json: String, points: List<TrackPoint>): SkiAreaData {
        val elements = JSONObject(json).getJSONArray("elements")
        val ways = mutableListOf<SkiWay>()
        var resort: String? = null
        var resortDist = Double.MAX_VALUE
        val cLat = points.sumOf { it.lat } / points.size
        val cLon = points.sumOf { it.lon } / points.size
        for (i in 0 until elements.length()) {
            val el = elements.getJSONObject(i)
            val tags = el.optJSONObject("tags") ?: continue
            if (tags.optString("landuse") == "winter_sports") {
                val c = el.optJSONObject("center") ?: continue
                val d = (c.getDouble("lat") - cLat).let { it * it } + (c.getDouble("lon") - cLon).let { it * it }
                if (d < resortDist) { resortDist = d; resort = tags.optString("name").ifBlank { null } }
                continue
            }
            val geom = el.optJSONArray("geometry") ?: continue
            val geometry = (0 until geom.length()).map { k ->
                val g = geom.getJSONObject(k)
                g.getDouble("lat") to g.getDouble("lon")
            }
            val aerialway = tags.optString("aerialway").ifBlank { null }
            ways += SkiWay(
                id = el.getLong("id"),
                kind = if (aerialway != null) WayKind.LIFT else WayKind.PISTE,
                name = tags.optString("piste:name").ifBlank { tags.optString("name") }.ifBlank { null },
                ref = tags.optString("piste:ref").ifBlank { tags.optString("ref") }.ifBlank { null },
                difficulty = Difficulty.fromOsm(tags.optString("piste:difficulty").ifBlank { null }),
                liftType = aerialway,
                geometry = geometry,
            )
        }
        return SkiAreaData(resort, ways)
    }

    companion object {
        private const val TAG = "OsmSkiData"
        private const val RETRY_DELAY_MS = 4_000L
        private val OVERPASS_URLS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
        )
    }
}
