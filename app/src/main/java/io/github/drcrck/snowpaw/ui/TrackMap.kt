package io.github.drcrck.snowpaw.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Point
import android.view.MotionEvent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.drcrck.snowpaw.analysis.Segment
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.analysis.TrackPoint
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

/**
 * Mappa OpenStreetMap con il tracciato: discese nel colore della pista, risalite tratteggiate in grigio,
 * il tratto selezionato in arancione (e la mappa ci si centra sopra).
 */
@Composable
fun TrackMap(
    points: List<TrackPoint>,
    segments: List<Segment>,
    /** Colore di ogni tratto (stesso ordine di [segments]). */
    colors: List<Color>,
    selected: Int?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val map = rememberMapView()

    LaunchedEffect(points, segments, colors, selected) {
        val geo = points.map { GeoPoint(it.lat, it.lon) }
        map.clearTrack()
        map.addTrack(geo, segments, colors, selected, density)
        map.overlays += CopyrightOverlay(context)
        map.invalidate()

        val focus = selected?.let { segments.getOrNull(it) }?.let { geo.subList(it.startIndex, it.endIndex + 1) } ?: geo
        map.fitTo(focus, (32 * density).toInt())
    }

    // senza clip la mappa disegnerebbe fuori dal suo riquadro, sopra il resto della schermata
    AndroidView(factory = { map }, modifier = modifier.clipToBounds())
}

/**
 * Mappa durante la registrazione: la traccia fin qui e la posizione attuale.
 * Segue la posizione finché [follow] è vero; trascinare la mappa chiama [onUserMoved].
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun LiveMap(
    points: List<TrackPoint>,
    segments: List<Segment>,
    position: TrackPoint?,
    /** La posizione è vecchia (GPS perso o in pausa): il pallino diventa un anello grigio. */
    stale: Boolean,
    follow: Boolean,
    onUserMoved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val map = rememberMapView()
    val here = remember { PositionOverlay(context) }
    val userMoved by rememberUpdatedState(onUserMoved)

    LaunchedEffect(map) {
        map.controller.setZoom(16.0)
        map.setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_MOVE) userMoved()
            false // la mappa gestisce comunque il gesto
        }
    }

    LaunchedEffect(points, segments) {
        val geo = points.map { GeoPoint(it.lat, it.lon) }
        map.clearTrack()
        map.addTrack(geo, segments, segments.map { if (it.type == SegmentType.LIFT) TrackColors.lift else TrackColors.run }, null, density)
        map.overlays += here
        map.overlays += CopyrightOverlay(context)
        map.invalidate()
    }

    LaunchedEffect(position, follow, stale) {
        here.position = position
        here.stale = stale
        if (position != null && follow) {
            val p = GeoPoint(position.lat, position.lon)
            if (map.width > 0) map.controller.animateTo(p) else map.controller.setCenter(p)
        }
        map.invalidate()
    }

    AndroidView(factory = { map }, modifier = modifier.clipToBounds())
}

@Composable
private fun rememberMapView(): MapView {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val map = remember(dark) {
        MapView(context).apply {
            // stessa mappa OSM, ma con il credito di entrambe le fonti (osmdroid scrive quello della sorgente)
            setTileSource(
                XYTileSource(
                    "Mapnik", 0, 19, 256, ".png", arrayOf("https://tile.openstreetmap.org/"),
                    context.getString(io.github.drcrck.snowpaw.R.string.osm_live_attribution),
                ),
            )
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            maxZoomLevel = 18.0
            overlays += pistesOverlay(context)
            // col tema scuro la mappa chiara abbaglierebbe: la si attenua un po'
            // mappa di base sbiadita: piste e traccia risaltano anche al sole (col tema scuro anche attenuata)
            overlayManager.tilesOverlay.setColorFilter(if (dark) DIM_FILTER else MUTE_FILTER)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            map.onDetach()
        }
    }
    return map
}

/**
 * Piste da sci disegnate da OpenSnowMap.org (strato trasparente sopra OpenStreetMap, che le piste non le mostra).
 * Colori per difficoltà, impianti in nero.
 */
private fun pistesOverlay(context: Context) = TilesOverlay(
    MapTileProviderBasic(
        context,
        XYTileSource("OpenSnowMapPistes", 1, 18, 256, ".png", arrayOf("https://tiles.opensnowmap.org/pistes/"), "© OpenSnowMap.org"),
    ),
    context,
).apply {
    loadingBackgroundColor = android.graphics.Color.TRANSPARENT
    loadingLineColor = android.graphics.Color.TRANSPARENT
}

/** Toglie tracciato e segnaposti, lascia lo strato delle piste. */
private fun MapView.clearTrack() = overlays.removeAll { it !is TilesOverlay }

private fun MapView.addTrack(
    geo: List<GeoPoint>,
    segments: List<Segment>,
    colors: List<Color>,
    selected: Int?,
    density: Float,
) {
    if (geo.size < 2) return
    fun line(from: Int, to: Int, color: Color, widthDp: Float, dashed: Boolean = false) = Polyline(this).apply {
        setPoints(geo.subList(from, to + 1))
        outlinePaint.color = color.toArgb()
        outlinePaint.strokeWidth = widthDp * density
        outlinePaint.strokeCap = Paint.Cap.ROUND
        if (dashed) outlinePaint.pathEffect = DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f)
        isGeodesic = false
        infoWindow = null
    }

    // tutto il percorso, sotto, sottile (i tratti piani e le soste)
    overlays += line(0, geo.lastIndex, Color(0x99607D8B), 2f)
    segments.forEachIndexed { i, s ->
        if (i == selected || s.endIndex > geo.lastIndex) return@forEachIndexed
        val color = colors.getOrElse(i) { TrackColors.run }
        if (s.type == SegmentType.LIFT) {
            overlays += line(s.startIndex, s.endIndex, color, 3f, dashed = true)
        } else {
            // bordo bianco: la traccia si stacca dalle piste di OpenSnowMap disegnate sotto
            overlays += line(s.startIndex, s.endIndex, Color.White, 7f)
            overlays += line(s.startIndex, s.endIndex, color, 4f)
        }
    }
    selected?.let { segments.getOrNull(it) }?.let { s ->
        // bordo bianco sotto, così il tratto scelto si stacca da qualunque colore di pista
        overlays += line(s.startIndex, s.endIndex, Color.White, 9f)
        overlays += line(s.startIndex, s.endIndex, TrackColors.selected, 5f)
    }
}

private val MUTE_FILTER = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.25f) })

private val DIM_FILTER = ColorMatrixColorFilter(
    ColorMatrix().apply {
        setSaturation(0.25f)
        postConcat(ColorMatrix().apply { setScale(0.72f, 0.72f, 0.74f, 1f) })
    },
)

/** Pallino blu notte della posizione attuale, con il cerchio della precisione GPS. */
private class PositionOverlay(context: Context) : Overlay() {
    var position: TrackPoint? = null
    var stale = false
    private val density = context.resources.displayMetrics.density
    private val accuracyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x260E3A5C; style = Paint.Style.FILL }
    private val accuracyStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x800E3A5C.toInt(); style = Paint.Style.STROKE; strokeWidth = density
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TrackColors.run.toArgb() }
    private val staleRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF6B7883.toInt(); style = Paint.Style.STROKE; strokeWidth = 3 * context.resources.displayMetrics.density
    }
    private val pt = Point()

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val p = position ?: return
        val proj = mapView.projection
        proj.toPixels(GeoPoint(p.lat, p.lon), pt)
        if (stale) {
            // posizione non più attuale: solo un anello grigio vuoto, nessun cerchio di precisione
            canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 9 * density, ring)
            canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 7f * density, staleRing)
            return
        }
        p.accuracy?.let { acc ->
            val r = proj.metersToPixels(acc)
            if (r > 10 * density) {
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, accuracyFill)
                canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), r, accuracyStroke)
            }
        }
        canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 10 * density, ring)
        canvas.drawCircle(pt.x.toFloat(), pt.y.toFloat(), 7f * density, dot)
    }
}

private fun MapView.fitTo(geo: List<GeoPoint>, paddingPx: Int) {
    if (geo.isEmpty()) return
    val box = BoundingBox.fromGeoPointsSafe(geo)
    val apply = {
        if (box.latitudeSpan < 1e-4 && box.longitudeSpan < 1e-4) {
            controller.setZoom(16.0)
            controller.setCenter(geo.first())
        } else {
            zoomToBoundingBox(box, false, paddingPx)
        }
    }
    if (width > 0 && height > 0) apply() else addOnFirstLayoutListener { _, _, _, _, _ -> apply() }
}
