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
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.drcrck.snowpaw.MainActivity
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.analysis.Activity
import io.github.drcrck.snowpaw.analysis.SessionStats
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.SnowpawRepository
import io.github.drcrck.snowpaw.location.LocationSource
import io.github.drcrck.snowpaw.location.LocationSources
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
        private const val ACTION_PAUSE = "io.github.drcrck.snowpaw.PAUSE"
        private const val ACTION_RESUME = "io.github.drcrck.snowpaw.RESUME"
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

        /** In pausa basta una posizione al minuto: serve solo ad accorgersi che si riparte. */
        private const val PAUSE_INTERVAL_MS = 60_000L
        /** Ci si è allontanati dalla baita (m in pianta o di quota): la pausa finisce da sola. */
        private const val RESUME_DISTANCE_M = 120.0
        private const val RESUME_CLIMB_M = 30.0
        /** Oltre questa velocità ci si muove in auto, non sugli sci: la pausa resta (13 m/s ≈ 47 km/h). */
        private const val CAR_SPEED_MS = 13.0
        /** Pausa così lunga che forse la giornata è finita: la notifica propone di terminarla. */
        private const val LONG_PAUSE_MS = 90 * 60_000L
        /** Per quanto la notifica dice "ripresa da sola". */
        private const val AUTO_RESUMED_SHOW_MS = 5 * 60_000L
        const val EXTRA_FINISH = "io.github.drcrck.snowpaw.FINISH"
        /** Ogni quanto si aggiorna la notifica anche senza nuovi punti (GPS perso, pausa che scorre). */
        private const val NOTIFY_TICK_MS = 30_000L
        private const val GPS_LOST_MS = 30_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, TrackingService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }

        fun pause(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_PAUSE))
        }

        fun resume(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_RESUME))
        }

        fun hasLocationPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var repo: SnowpawRepository
    private lateinit var location: LocationSource

    private var running = false
    private var beginJob: Job? = null
    private var consumer: Job? = null
    private var ticker: Job? = null
    @Volatile private var channel: Channel<TrackPoint>? = null

    // Usati solo dal consumer (una coroutine alla volta)
    private var sessionId = 0L
    private val points = ArrayList<TrackPoint>()
    private var lastSaved: TrackPoint? = null
    private var sinceAnalysis = 0
    private var lastStats: SessionStats? = null

    // Pausa: cambiata solo sul thread principale
    @Volatile private var paused = false
    private var pauseAnchor: TrackPoint? = null
    private var pausePrev: TrackPoint? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        repo = SnowpawRepository.get(this)
        location = LocationSources.create(this)
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW).apply {
            description = getString(R.string.notification_channel_text)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                setPaused(true)
                return START_STICKY
            }
            ACTION_RESUME -> {
                setPaused(false)
                return START_STICKY
            }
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
                    track = points.toList(),
                    stats = SkiAnalyzer.analyze(points),
                ),
            )
            val ch = Channel<TrackPoint>(Channel.UNLIMITED)
            channel = ch
            // nello scope del servizio, non figlio di beginJob: stopTracking() attende beginJob prima di chiudere il canale
            consumer = scope.launch { for (p in ch) handle(p) }
            withContext(Dispatchers.Main) { requestUpdates() }
            // la notifica deve dire "nessun segnale" o il tempo di pausa anche quando non arrivano punti
            // nello scope del servizio: un figlio infinito di beginJob bloccherebbe stopTracking()
            ticker = scope.launch {
                while (true) {
                    delay(NOTIFY_TICK_MS)
                    notifyState()
                }
            }
        }
    }

    /** Pausa (pranzo in baita): GPS al minimo. Si chiama sul thread principale. */
    private fun setPaused(value: Boolean, auto: Boolean = false) {
        if (!running || paused == value) return
        paused = value
        val now = System.currentTimeMillis()
        if (value) {
            pauseAnchor = TrackingState.state.value.lastFix ?: lastSaved
            pausePrev = pauseAnchor
            TrackingState.update { it.copy(paused = true, pausedSince = now) }
        } else {
            pauseAnchor = null
            pausePrev = null
            TrackingState.update {
                it.copy(paused = false, autoResumedAt = if (auto) now else 0L, pausedTotalMs = it.pausedTotalMs + (now - it.pausedSince).coerceAtLeast(0L))
            }
        }
        location.stop()
        requestUpdates()
        notifyState()
    }

    private fun requestUpdates() {
        try {
            location.start(if (paused) PAUSE_INTERVAL_MS else INTERVAL_MS) { p -> channel?.trySend(p) }
        } catch (_: SecurityException) {
            stopTracking()
        }
    }

    private suspend fun handle(p: TrackPoint) {
        TrackingState.update { it.copy(lastFix = p, lastFixAt = System.currentTimeMillis()) }
        // ripartenza dopo la baita: ci si è allontanati, quindi la pausa è finita anche senza toccare nulla
        val anchor = pauseAnchor
        if (paused && anchor != null && (p.accuracy ?: 0f) <= MAX_ACCURACY_M) {
            val climb = if (anchor.altitude != null && p.altitude != null) kotlin.math.abs(p.altitude - anchor.altitude) else 0.0
            // in auto verso casa non si riprende: chi ha toccato Pausa invece di Stop non si ritrova il viaggio
            val prev = pausePrev
            val speed = p.speed?.toDouble()
                ?: if (prev != null && p.time > prev.time) SkiAnalyzer.distance(prev, p) / ((p.time - prev.time) / 1000.0) else 0.0
            pausePrev = p
            val movedOff = SkiAnalyzer.distance(anchor, p) > RESUME_DISTANCE_M || climb > RESUME_CLIMB_M
            if (movedOff && speed < CAR_SPEED_MS) {
                withContext(Dispatchers.Main) { setPaused(false, auto = true) }
            }
        }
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
            val track = points.toList()
            TrackingState.update { it.copy(stats = stats, track = track, pointCount = points.size) }
            lastStats = stats
            activity = SkiAnalyzer.currentActivity(points)
            notifyState()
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
        paused = false
        pauseAnchor = null
        scope.launch {
            beginJob?.join()
            ticker?.cancel()
            withContext(Dispatchers.Main) { location.stop() }
            channel?.close()
            channel = null
            consumer?.join()
            if (sessionId != 0L) TrackingState.finished(repo.finishSession(sessionId))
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
        location.stop()
        scope.cancel()
        super.onDestroy()
    }

    @Volatile private var activity: Activity? = null

    private fun notifyState() {
        if (!running) return
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(lastStats))
    }

    /**
     * La notifica è l'occhiata vera coi guanti: si legge dalla schermata di blocco senza sbloccare.
     * Titolo = cosa sto facendo (o pausa, o GPS perso), testo = la giornata. Unica azione: Pausa/Riprendi;
     * lo Stop si fa dall'app, con la conferma, perché qui basterebbe un tocco per sbaglio.
     */
    private fun buildNotification(stats: SessionStats?): Notification {
        val state = TrackingState.state.value
        val now = System.currentTimeMillis()
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggle = PendingIntent.getService(
            this, 1,
            Intent(this, TrackingService::class.java).setAction(if (paused) ACTION_RESUME else ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val gpsLost = state.lastFixAt > 0 && now - state.lastFixAt > GPS_LOST_MS && !paused
        val longPause = paused && now - state.pausedSince > LONG_PAUSE_MS
        val title = when {
            longPause -> getString(R.string.paused_long, Format.elapsed(now - state.pausedSince))
            paused -> getString(R.string.paused_for, Format.elapsed(now - state.pausedSince))
            state.autoResumedAt > 0 && now - state.autoResumedAt < AUTO_RESUMED_SHOW_MS -> getString(R.string.resumed_auto)
            state.lastFix == null -> getString(R.string.notification_waiting)
            gpsLost -> getString(R.string.gps_lost)
            activity == Activity.LIFT -> getString(R.string.activity_lift)
            activity == Activity.RUN -> getString(R.string.activity_run)
            activity == Activity.STOPPED -> getString(R.string.activity_stopped)
            else -> getString(R.string.notification_title)
        }
        val text = if (stats == null) {
            getString(R.string.notification_title)
        } else {
            getString(
                R.string.notification_day,
                resources.getQuantityString(R.plurals.runs_count, stats.runCount, stats.runCount),
                Format.meters(stats.verticalDrop),
            )
        }
        // dopo una pausa lunga forse la giornata è finita: si apre l'app, che chiede conferma
        val finish = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(EXTRA_FINISH, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_snowpaw)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .addAction(0, getString(if (paused) R.string.resume else R.string.pause), toggle)
            .apply { if (longPause) addAction(0, getString(R.string.stop_confirm), finish) }
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }
}
