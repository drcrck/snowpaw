package io.github.drcrck.snowpaw.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import io.github.drcrck.snowpaw.analysis.TrackPoint

/** Versione "foss": GPS di sistema, senza Google Play services. In montagna all'aperto il GPS puro basta. */
object LocationSources {
    fun create(context: Context): LocationSource = SystemGpsSource(context)
}

private class SystemGpsSource(context: Context) : LocationSource {
    private val manager = context.getSystemService(LocationManager::class.java)
    private var listener: LocationListener? = null

    @SuppressLint("MissingPermission") // il servizio controlla il permesso prima di avviare
    override fun start(intervalMs: Long, onFix: (TrackPoint) -> Unit) {
        val l = LocationListener { onFix(it.toTrackPoint()) }
        listener = l
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, intervalMs, 0f, l, Looper.getMainLooper())
    }

    override fun stop() {
        listener?.let { manager.removeUpdates(it) }
        listener = null
    }
}
