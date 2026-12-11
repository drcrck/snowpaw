package io.github.drcrck.snowpaw.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.TrackPoint
import java.io.File
import kotlin.math.cos
import kotlin.math.min

/** Testi già tradotti e formattati da mettere sull'immagine. */
data class ShareCardText(
    val title: String,
    val subtitle: String?,
    val stats: List<Pair<String, String>>,
    val footer: String,
)

/**
 * Immagine 1080×1350 (formato verticale dei social) con il tracciato della giornata e le statistiche.
 * Disegnata interamente sul telefono, senza mappa di sfondo: niente rete, niente tile da scaricare.
 */
object ShareCard {
    private const val W = 1080
    private const val H = 1350
    private const val NAVY = 0xFF0E3A5C.toInt()
    private const val NAVY_DARK = 0xFF071C2D.toInt()
    private const val ICE = 0xFF8DCDFF.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val LIFT = 0x99B0BEC5.toInt()

    fun render(
        points: List<TrackPoint>,
        stats: SessionStats,
        runColors: List<Int>,
        text: ShareCardText,
        file: File,
    ): File {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H.toFloat(), NAVY, NAVY_DARK, Shader.TileMode.CLAMP)
        })

        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun textPaint(size: Float, color: Int, typeface: Typeface = Typeface.DEFAULT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; this.typeface = typeface }

        // Intestazione: zampa + nome dell'app
        drawPaw(c, 92f, 92f, 34f)
        c.drawText("Snowpaw", 150f, 112f, textPaint(54f, WHITE, bold))
        c.drawText(text.title, 72f, 230f, textPaint(52f, WHITE, bold).fitTo(text.title, W - 144f))
        text.subtitle?.let { c.drawText(it, 72f, 290f, textPaint(38f, ICE).fitTo(it, W - 144f)) }

        drawTrack(c, points, stats, runColors, left = 72f, top = 340f, right = W - 72f, bottom = 900f)

        // Statistiche: 3 colonne × 2 righe
        val colW = (W - 144f) / 3
        text.stats.take(6).forEachIndexed { i, (label, value) ->
            val x = 72f + (i % 3) * colW
            val y = 1000f + (i / 3) * 150f
            c.drawText(value, x, y, textPaint(60f, WHITE, bold).fitTo(value, colW - 16))
            c.drawText(label, x, y + 46f, textPaint(32f, ICE).fitTo(label, colW - 16))
        }
        c.drawText(text.footer, 72f, H - 56f, textPaint(28f, 0xB3FFFFFF.toInt()))

        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun drawTrack(
        c: Canvas, points: List<TrackPoint>, stats: SessionStats, runColors: List<Int>,
        left: Float, top: Float, right: Float, bottom: Float,
    ) {
        if (points.size < 2) return
        val minLat = points.minOf { it.lat }
        val maxLat = points.maxOf { it.lat }
        val minLon = points.minOf { it.lon }
        val maxLon = points.maxOf { it.lon }
        val kx = cos(Math.toRadians((minLat + maxLat) / 2)) // i gradi di longitudine sono più corti
        val spanX = ((maxLon - minLon) * kx).coerceAtLeast(1e-6)
        val spanY = (maxLat - minLat).coerceAtLeast(1e-6)
        val scale = min((right - left) / spanX, (bottom - top) / spanY)
        val ox = left + ((right - left) - spanX * scale).toFloat() / 2
        val oy = top + ((bottom - top) - spanY * scale).toFloat() / 2
        fun x(p: TrackPoint) = ox + ((p.lon - minLon) * kx * scale).toFloat()
        fun y(p: TrackPoint) = oy + ((maxLat - p.lat) * scale).toFloat()
        fun path(from: Int, to: Int) = Path().apply {
            moveTo(x(points[from]), y(points[from]))
            for (i in from + 1..to) lineTo(x(points[i]), y(points[i]))
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        c.drawPath(path(0, points.lastIndex), stroke.apply { color = 0x40FFFFFF; strokeWidth = 3f })
        var run = 0
        stats.segments.forEach { s ->
            if (s.type == SegmentType.LIFT) {
                c.drawPath(path(s.startIndex, s.endIndex), Paint(stroke).apply {
                    color = LIFT; strokeWidth = 5f; pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
                })
            } else {
                c.drawPath(path(s.startIndex, s.endIndex), Paint(stroke).apply {
                    color = runColors.getOrElse(run) { ICE }; strokeWidth = 9f
                })
                run++
            }
        }
    }

    /** Zampa stilizzata: cuscinetto e quattro dita. */
    private fun drawPaw(c: Canvas, cx: Float, cy: Float, r: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ICE }
        c.drawOval(cx - r * 0.75f, cy - r * 0.05f, cx + r * 0.75f, cy + r * 0.85f, p)
        listOf(-0.95f to -0.25f, -0.38f to -0.8f, 0.38f to -0.8f, 0.95f to -0.25f).forEach { (dx, dy) ->
            c.drawCircle(cx + dx * r, cy + dy * r, r * 0.3f, p)
        }
    }

    /** Riduce la dimensione del testo finché ci sta in [maxWidth]. */
    private fun Paint.fitTo(text: String, maxWidth: Float): Paint {
        while (measureText(text) > maxWidth && textSize > 12f) textSize -= 2f
        return this
    }
}
