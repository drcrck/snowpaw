package io.github.drcrck.snowpaw.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import io.github.drcrck.snowpaw.MainActivity
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.SnowpawRepository
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Registra la posizione in primo piano (notifica fissa), anche a schermo spento.
 * I punti arrivano dal GPS su un canale e vengono scritti nel database uno alla volta, in ordine.
 * Se Android uccide il processo, START_STICKY lo fa ripartire e la registrazione aperta prosegue.
 */
class TrackingService : Service() {

    companion object {
        private const val ACTION_START = "io.github.drcrck.snowpaw.START"
        private const val ACTION_STOP = "io.github.drcrck.snowpaw.STOP"
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 1

        private const val INTERVAL_MS = 2_000L
        /** Fix meno precisi di così vengono scartati. */
        private const val MAX_ACCURACY_M = 30f
        /** Da fermi si salva un punto ogni 30 s invece che ogni 2 s: il database resta piccolo. */
        private const val MIN_MOVE_M = 3.0
        private const val STATIONARY_SAVE_MS = 30_000L
        private const val ANALYZE_EVERY = 5
        private const val STALE_FIX_MS = 30_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, TrackingService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }

        fun hasLocationPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repo: SnowpawRepository
    private lateinit var fused: FusedLocationProviderClient

    private var running = false
    private var beginJob: Job? = null
    private var consumer: Job? = null
    @Volatile private var channel: Channel<TrackPoint>? = null

    // Usati solo dal consumer (una coroutine alla volta)
    private var sessionId = 0L
    private val points = ArrayList<TrackPoint>()
    private var lastSaved: TrackPoint? = null
    private var sinceAnalysis = 0

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val ch = channel ?: return
            result.locations.forEach { ch.trySend(it.toTrackPoint()) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        repo = SnowpawRepository.get(this)
        fused = LocationServices.getFusedLocationProviderClient(this)
        val channel = NotificationChannel(CHANNEL_ID, "Registrazione", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Notifica fissa mentre Snowpaw registra la giornata"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }
        if (!hasLocationPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        // intent == null: riavvio dopo che il sistema ha ucciso il processo → si riprende la sessione aperta
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(null),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
        )
        if (!running) begin()
        return START_STICKY
    }

    private fun begin() {
        running = true
        TrackingState.set(LiveState(recording = true, startTime = System.currentTimeMillis()))
        beginJob = scope.launch {
            val open = repo.openSession()
            val now = System.currentTimeMillis()
            sessionId = open?.id ?: repo.startSession(now)
            points.clear()
            points.addAll(repo.points(sessionId))
            lastSaved = points.lastOrNull()
            TrackingState.set(
                LiveState(
                    recording = true,
                    sessionId = sessionId,
                    startTime = open?.startTime ?: now,
                    pointCount = points.size,
                    stats = SkiAnalyzer.analyze(points),
                ),
            )
            val ch = Channel<TrackPoint>(Channel.UNLIMITED)
            channel = ch
            // nello scope del servizio, non figlio di beginJob: stopTracking() attende beginJob prima di chiudere il canale
            consumer = scope.launch { for (p in ch) handle(p) }
            withContext(Dispatchers.Main) { requestUpdates() }
        }
    }

    private fun requestUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS)
            .setMinUpdateIntervalMillis(INTERVAL_MS / 2)
            .setWaitForAccurateLocation(false)
            .build()
        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            stopTracking()
        }
    }

    private suspend fun handle(p: TrackPoint) {
        TrackingState.update { it.copy(lastFix = p) }
        if ((p.accuracy ?: 0f) > MAX_ACCURACY_M) return
        // posizione rimasta in memoria dal GPS, non attuale
        if (System.currentTimeMillis() - p.time > STALE_FIX_MS) return
        val last = lastSaved
        if (last != null) {
            if (p.time <= last.time) return
            val moved = SkiAnalyzer.distance(last, p)
            if (moved < MIN_MOVE_M && p.time - last.time < STATIONARY_SAVE_MS) return
        }
        repo.addPoint(sessionId, p)
        points += p
        lastSaved = p

        if (++sinceAnalysis >= ANALYZE_EVERY || points.size <= ANALYZE_EVERY) {
            sinceAnalysis = 0
            val stats = SkiAnalyzer.analyze(points)
            TrackingState.update { it.copy(stats = stats, pointCount = points.size) }
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(stats))
        } else {
            TrackingState.update { it.copy(pointCount = points.size) }
        }
    }

    private fun stopTracking() {
        if (!running) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        running = false
        scope.launch {
            beginJob?.join()
            withContext(Dispatchers.Main) { fused.removeLocationUpdates(callback) }
            channel?.close()
            channel = null
            consumer?.join()
            if (sessionId != 0L) repo.finishSession(sessionId)
            sessionId = 0L
            points.clear()
            TrackingState.set(LiveState())
            withContext(Dispatchers.Main) {
                ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        fused.removeLocationUpdates(callback)
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(stats: SessionStats?): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, TrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = if (stats == null) {
            "In attesa del segnale GPS…"
        } else {
            "${Format.runs(stats.runCount)} · ${Format.meters(stats.verticalDrop)} · max ${Format.speed(stats.maxSpeed)}"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_snowpaw)
            .setContentTitle("Snowpaw sta registrando")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, "Termina", stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}

private fun Location.toTrackPoint(): TrackPoint {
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
