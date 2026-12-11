package io.github.drcrck.snowpaw.location

import android.location.Location
import android.os.Build
import io.github.drcrck.snowpaw.analysis.TrackPoint

/**
 * Sorgente dei fix GPS durante la registrazione. Ogni versione ha la sua implementazione:
 *  - foss: LocationManager di Android (nessuna libreria Google)
 *  - play: Fused Location Provider di Google Play services
 */
interface LocationSource {
    /** Avvia gli aggiornamenti; [onFix] viene chiamato sul thread principale. Lancia SecurityException senza permesso. */
    fun start(intervalMs: Long, onFix: (TrackPoint) -> Unit)
    fun stop()
}

fun Location.toTrackPoint(): TrackPoint {
    // Quota sul livello del mare se il telefono la fornisce (Android 14+), altrimenti quella GPS (ellissoide).
    val alt = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMslAltitude() -> mslAltitudeMeters
        hasAltitude() -> altitude
        else -> null
    }
    return TrackPoint(
        time = time,
        lat = latitude,
        lon = longitude,
        altitude = alt,
        speed = if (hasSpeed()) speed else null,
        accuracy = if (hasAccuracy()) accuracy else null,
    )
}
