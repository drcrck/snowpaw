package io.github.drcrck.snowpaw.ui

import android.graphics.DashPathEffect
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Polyline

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
    val map = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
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

    LaunchedEffect(points, segments, colors, selected) {
        val geo = points.map { GeoPoint(it.lat, it.lon) }
        map.overlays.clear()

        fun line(from: Int, to: Int, color: Color, widthDp: Float, dashed: Boolean = false) = Polyline(map).apply {
            setPoints(geo.subList(from, to + 1))
            outlinePaint.color = color.toArgb()
            outlinePaint.strokeWidth = widthDp * density
            outlinePaint.strokeCap = Paint.Cap.ROUND
            if (dashed) outlinePaint.pathEffect = DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f)
            isGeodesic = false
            infoWindow = null
        }

        if (geo.size >= 2) {
            // tutto il percorso, sotto, sottile (i tratti piani e le soste)
            map.overlays += line(0, geo.lastIndex, Color(0x99607D8B), 2f)
            segments.forEachIndexed { i, s ->
                if (i == selected) return@forEachIndexed
                val color = colors.getOrElse(i) { TrackColors.run }
                if (s.type == SegmentType.LIFT) map.overlays += line(s.startIndex, s.endIndex, color, 3f, dashed = true)
                else map.overlays += line(s.startIndex, s.endIndex, color, 4f)
            }
            selected?.let { segments.getOrNull(it) }?.let { s ->
                // bordo bianco sotto, così il tratto scelto si stacca da qualunque colore di pista
                map.overlays += line(s.startIndex, s.endIndex, Color.White, 9f)
                map.overlays += line(s.startIndex, s.endIndex, TrackColors.selected, 5f)
            }
        }
        map.overlays += CopyrightOverlay(context)
        map.invalidate()

        val focus = selected?.let { segments.getOrNull(it) }?.let { geo.subList(it.startIndex, it.endIndex + 1) } ?: geo
        map.fitTo(focus, (32 * density).toInt())
    }

    // senza clip la mappa disegnerebbe fuori dal suo riquadro, sopra il resto della schermata
    AndroidView(factory = { map }, modifier = modifier.clipToBounds())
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
