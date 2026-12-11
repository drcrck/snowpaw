package io.github.drcrck.snowpaw.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.drcrck.snowpaw.analysis.TrackPoint

/** Versione "play": Fused Location Provider (primo fix più rapido, unisce GPS, Wi-Fi e sensori). */
object LocationSources {
    fun create(context: Context): LocationSource = FusedSource(context)
}

private class FusedSource(context: Context) : LocationSource {
    private val client = LocationServices.getFusedLocationProviderClient(context)
    private var callback: LocationCallback? = null

    @SuppressLint("MissingPermission") // il servizio controlla il permesso prima di avviare
    override fun start(intervalMs: Long, onFix: (TrackPoint) -> Unit) {
        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { onFix(it.toTrackPoint()) }
            }
        }
        callback = cb
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateIntervalMillis(intervalMs / 2)
            .setWaitForAccurateLocation(false)
            .build()
        client.requestLocationUpdates(request, cb, Looper.getMainLooper())
    }

    override fun stop() {
        callback?.let { client.removeLocationUpdates(it) }
        callback = null
    }
}
