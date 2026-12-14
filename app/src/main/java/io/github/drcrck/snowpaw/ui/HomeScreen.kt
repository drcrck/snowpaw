package io.github.drcrck.snowpaw.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import io.github.drcrck.snowpaw.analysis.LiveRun
import io.github.drcrck.snowpaw.analysis.SessionStats
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PersonPinCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.ads.Ads
import io.github.drcrck.snowpaw.analysis.Activity
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.data.DiscardReason
import io.github.drcrck.snowpaw.data.FinishResult
import io.github.drcrck.snowpaw.data.SnowpawRepository
import io.github.drcrck.snowpaw.tracking.LiveState
import io.github.drcrck.snowpaw.tracking.TrackingService
import io.github.drcrck.snowpaw.tracking.TrackingState
import io.github.drcrck.snowpaw.util.Battery
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.delay

/** Dopo quanto tempo senza posizioni il GPS si considera perso. */
private const val GPS_LOST_MS = 30_000L
/** Precisione (m) entro cui il GPS è "buono". */
private const val GPS_GOOD_M = 12f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenSession: (Long) -> Unit,
    onOpenRecords: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val live by vm.live.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val season by vm.season.collectAsStateWithLifecycle()
    val finished by TrackingState.finished.collectAsStateWithLifecycle()
    val finishRequested by TrackingState.finishRequested.collectAsStateWithLifecycle()
    var permissionDenied by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    // il verdetto del dialogo di Stop viene dalla stessa analisi del salvataggio, non dai numeri live
    var stopVerdict by remember { mutableStateOf<StopVerdict?>(null) }
    LaunchedEffect(confirmStop) {
        stopVerdict = if (confirmStop) {
            // la giornata aperta nel database, la stessa che il servizio chiuderà
            val repo = SnowpawRepository.get(context)
            StopVerdict(repo.openSession()?.let { repo.discardReason(it.id) } ?: DiscardReason.NO_GPS)
        } else null
    }
    var batteryWarning by remember { mutableStateOf(false) }
    // si è andati nelle impostazioni della batteria: al ritorno la registrazione parte da sola
    var pendingStart by rememberSaveable { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    // prima la posizione (senza non si registra nulla), poi, solo se serve, l'avviso sulla batteria
    val startChecked = {
        if (Battery.shouldWarn(context)) batteryWarning = true else TrackingService.start(context)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) startChecked()
        else permissionDenied = true
    }
    val onStart = {
        if (TrackingService.hasLocationPermission(context)) startChecked() else launcher.launch(permissions)
    }
    // tornati dalle impostazioni (batteria o permesso): si parte da soli, senza richiedere nulla
    LifecycleResumeEffect(pendingStart) {
        if (pendingStart) {
            pendingStart = false
            if (TrackingService.hasLocationPermission(context)) {
                if (Battery.isUnrestricted(context)) {
                    Toast.makeText(context, R.string.battery_done, Toast.LENGTH_LONG).show()
                }
                TrackingService.start(context)
            }
        }
        onPauseOrDispose { }
    }

    // "Termina la giornata" dalla notifica: qui si conferma
    LaunchedEffect(finishRequested, live.recording) {
        if (finishRequested) {
            TrackingState.consumeFinishRequest()
            if (live.recording) confirmStop = true
        }
    }

    Scaffold(
        topBar = {
            // durante la registrazione la barra non serve: tutto lo spazio va a mappa e numeri
            if (!live.recording) {
                TopAppBar(
                    title = { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge) },
                    actions = {
                        IconButton(onClick = onOpenRecords) { Icon(Icons.Filled.EmojiEvents, stringResource(R.string.records)) }
                        IconButton(onClick = onOpenAbout) { Icon(Icons.Outlined.Info, stringResource(R.string.about)) }
                    },
                )
            }
        },
        // Pubblicità (solo versione Play): mai mentre si registra
        bottomBar = { if (!live.recording) Ads.Banner(Modifier.fillMaxWidth().navigationBarsPadding()) },
    ) { pad ->
        if (live.recording) {
            RecordingView(live, onStop = { confirmStop = true }, modifier = Modifier.fillMaxSize())
            return@Scaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { StartCard(onStart) }
            season?.let { s -> item { SeasonCard(s) } }
            item {
                Text(
                    stringResource(R.string.days_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
            }
            if (sessions.isEmpty()) {
                item { Text(stringResource(R.string.no_days), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(sessions, key = { it.id }) { SessionRow(it) { onOpenSession(it.id) } }
        }
    }

    if (permissionDenied) {
        SnowDialog(onDismiss = { permissionDenied = false }) {
            DialogText(stringResource(R.string.permission_title), stringResource(R.string.permission_text))
            DialogButtons(
                primary = stringResource(R.string.open_settings) to {
                    permissionDenied = false
                    pendingStart = true
                    Battery.openSettings(context)
                },
                secondary = stringResource(R.string.cancel) to { permissionDenied = false },
            )
        }
    }
    if (batteryWarning) {
        val hint = when (Battery.brand) {
            Battery.Brand.XIAOMI -> R.string.battery_hint_xiaomi
            Battery.Brand.HUAWEI -> R.string.battery_hint_huawei
            Battery.Brand.SAMSUNG -> R.string.battery_hint_samsung
            Battery.Brand.OTHER -> R.string.battery_hint_other
        }
        SnowDialog(onDismiss = { batteryWarning = false }) {
            DialogText(stringResource(R.string.battery_title), stringResource(R.string.battery_text))
            Spacer(Modifier.height(12.dp))
            Text(stringResource(hint), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.battery_back_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DialogButtons(
                primary = stringResource(R.string.battery_open_settings) to {
                    batteryWarning = false
                    Battery.markWarned(context)
                    pendingStart = true
                    Battery.openSettings(context)
                },
                secondary = stringResource(R.string.battery_record_anyway) to {
                    batteryWarning = false
                    Battery.markWarned(context)
                    TrackingService.start(context)
                },
            )
        }
    }
    val verdict = stopVerdict
    if (confirmStop && verdict != null) {
        SnowDialog(onDismiss = { confirmStop = false }) {
            val discard = when (verdict.discard) {
                DiscardReason.NO_GPS -> R.string.stop_text_discard_nogps
                DiscardReason.TOO_SHORT -> R.string.stop_text_discard_short
                null -> null
            }
            DialogText(stringResource(R.string.stop_title), stringResource(discard ?: R.string.stop_text))
            DialogButtons(
                primary = stringResource(if (discard != null) R.string.stop_and_discard else R.string.stop_confirm) to {
                    confirmStop = false
                    TrackingService.stop(context)
                },
                secondary = stringResource(R.string.keep_going) to { confirmStop = false },
                // rosso solo se si perde qualcosa: finire una giornata normale non è un pericolo
                destructive = discard != null,
            )
        }
    }
    val day = finished
    if (day != null && !live.recording) {
        DaySavedDialog(
            day,
            onOpen = { id ->
                TrackingState.consumeFinished()
                onOpenSession(id)
            },
            onDone = { TrackingState.consumeFinished() },
        )
    }
}

/** Esito previsto dello Stop: [discard] null se la giornata verrà tenuta. */
private data class StopVerdict(val discard: DiscardReason?)

// ---------------------------------------------------------------------------------------------
// Prima della registrazione

@Composable
private fun StartCard(onStart: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.ready_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.ready_text), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Filled.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.start), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun SeasonCard(s: SeasonSummary, title: String = stringResource(R.string.season_title, s.label)) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            StatGrid(
                listOf(
                    stringResource(R.string.stat_days) to s.days.toString(),
                    stringResource(R.string.stat_runs) to s.runs.toString(),
                    stringResource(R.string.stat_vertical) to Format.meters(s.verticalDrop),
                ),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.season_secondary, Format.distance(s.skiDistance), Format.speed(s.maxSpeed)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun SessionRow(s: SessionEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(s.name ?: Format.day(s.startTime), style = MaterialTheme.typography.titleMedium)
            val times = stringResource(R.string.time_range, Format.time(s.startTime), s.endTime?.let(Format::time) ?: "")
            Text(
                listOfNotNull(if (s.name != null) Format.shortDay(s.startTime) else null, s.resort, times).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    R.string.day_summary,
                    pluralStringResource(R.plurals.runs_count, s.runCount, s.runCount),
                    Format.meters(s.verticalDrop),
                    Format.distance(s.skiDistance),
                    Format.speed(s.maxSpeed),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Durante la registrazione: in alto la mappa, sotto la risposta all'occhiata in seggiovia

private const val PREF_PANEL_EXPANDED = "panel_expanded"
private const val PREF_PANEL_DAY = "panel_expanded_day"

/** Dopo quanto tempo in attesa del primo fix si suggerisce di uscire all'aperto. */
private const val OUTDOORS_TIP_MS = 30_000L

@Composable
private fun RecordingView(live: LiveState, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // lo schermo mostra minuti: basta ridisegnare ogni 5 s (risparmia batteria col freddo)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(5_000) }
    }
    var follow by rememberSaveable { mutableStateOf(true) }
    val fix = live.lastFix
    val gpsLostMs = if (live.lastFixAt > 0) now - live.lastFixAt else 0L
    val gpsLost = fix != null && gpsLostMs > GPS_LOST_MS && !live.paused
    val activity = remember(live.track) { SkiAnalyzer.currentActivity(live.track) }

    // pannello espanso o compatto: si ricorda l'ultima scelta anche alla prossima occhiata
    val prefs = remember { context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE) }
    // ogni nuova giornata riparte compatta: la prima occhiata del mattino non è il muro di numeri
    var expanded by rememberSaveable(live.startTime) {
        mutableStateOf(prefs.getLong(PREF_PANEL_DAY, 0L) == live.startTime && prefs.getBoolean(PREF_PANEL_EXPANDED, false))
    }
    val mapShare by animateFloatAsState(if (expanded) MAP_SHARE_EXPANDED else MAP_SHARE_COMPACT, label = "map")

    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(mapShare)) {
            if (fix == null && live.track.isEmpty()) {
                // senza posizione la mappa mostrerebbe il mare al largo dell'Africa (0, 0)
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        if (now - live.startTime > OUTDOORS_TIP_MS) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                stringResource(R.string.gps_outdoors_tip),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                LiveMap(
                    points = live.track,
                    segments = live.stats.segments,
                    position = fix ?: live.track.lastOrNull(),
                    stale = gpsLost || live.paused,
                    follow = follow,
                    onUserMoved = { follow = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // la mappa arriva sotto la barra di stato: senza questa fascia ora e batteria sparirebbero sulla mappa
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
            )
            StatusPill(
                fix = fix,
                paused = live.paused,
                gpsLost = gpsLost,
                gpsLostMs = gpsLostMs,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp),
            )
            if (!follow && (fix != null || live.track.isNotEmpty())) {
                FloatingActionButton(
                    onClick = { follow = true },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(64.dp),
                ) { Icon(Icons.Filled.MyLocation, stringResource(R.string.recenter)) }
            }
        }
        LivePanel(
            live, activity = activity, gpsLost = gpsLost, now = now,
            expanded = expanded,
            onExpandedChange = {
                expanded = it
                prefs.edit().putBoolean(PREF_PANEL_EXPANDED, it).putLong(PREF_PANEL_DAY, live.startTime).apply()
            },
            onPause = { TrackingService.pause(context) },
            onResume = { TrackingService.resume(context) },
            onStop = onStop,
            modifier = Modifier.weight(1f - mapShare),
        )
    }
}

/**
 * In alto sulla mappa: sta registrando, e com'è il GPS. La zampa pulsa solo mentre arrivano posizioni.
 * Il rosso resta solo a Stop: sulla mappa il rosso è già il colore delle piste rosse.
 */
@Composable
private fun StatusPill(fix: TrackPoint?, paused: Boolean, gpsLost: Boolean, gpsLostMs: Long, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = if (gpsLost) colors.inverseSurface else colors.surface,
        contentColor = if (gpsLost) colors.inverseOnSurface else colors.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                gpsLost -> Icon(Icons.Filled.GpsOff, null, modifier = Modifier.size(18.dp))
                paused -> Icon(Icons.Filled.Pause, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                else -> {
                    val pulse = rememberInfiniteTransition(label = "alive")
                    val alpha by pulse.animateFloat(
                        initialValue = 1f, targetValue = if (fix != null) 0.55f else 1f,
                        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                        label = "alive",
                    )
                    Icon(
                        painterResource(R.drawable.ic_paw), null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp).alpha(alpha),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            val text = when {
                paused -> stringResource(R.string.paused)
                fix == null -> stringResource(R.string.recording_with, stringResource(R.string.waiting_gps))
                gpsLost && gpsLostMs >= 60_000 ->
                    stringResource(R.string.recording_with, stringResource(R.string.gps_lost_for, Format.elapsed(gpsLostMs)))
                gpsLost -> stringResource(R.string.recording_with, stringResource(R.string.gps_lost))
                // GPS buono è la normalità: basta "In registrazione" (la zampa che pulsa dice il resto)
                (fix.accuracy ?: 0f) <= GPS_GOOD_M -> stringResource(R.string.recording)
                else -> stringResource(R.string.recording_with, stringResource(R.string.gps_weak))
            }
            // si rimpicciolisce invece di andare a capo (l'italiano col testo grande è lungo)
            FitText(
                text, MaterialTheme.typography.labelLarge,
                Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** Quanto schermo prende la mappa: pannello compatto (mappa grande) o espanso (più numeri). */
private const val MAP_SHARE_COMPACT = 0.58f
private const val MAP_SHARE_EXPANDED = 0.40f
/** Trascinamento minimo (dp) per cambiare posizione al pannello. */
private const val DRAG_THRESHOLD_DP = 40

/**
 * Pannello in basso a due posizioni, come le schede di Maps: si tocca la riga in alto (o la si trascina)
 * per vedere più numeri, e si tira giù per tornare alla mappa grande. Pausa e Stop restano sempre lì.
 */
@Composable
private fun LivePanel(
    live: LiveState,
    activity: Activity?,
    gpsLost: Boolean,
    now: Long,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stats = live.stats
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val threshold = with(density) { DRAG_THRESHOLD_DP.dp.toPx() }
    // la discesa in corso conta solo mentre si scende
    val liveRun = remember(live.track, activity) {
        if (activity == Activity.RUN && !live.paused) SkiAnalyzer.liveRun(live.track, stats) else null
    }
    val scroll = rememberScrollState()
    // tirando giù quando i numeri sono già all'inizio, il pannello si chiude (invece di non fare nulla)
    val pullToCollapse = remember(expanded) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (expanded && source == NestedScrollSource.UserInput && available.y > 0) {
                    pulled += available.y
                    if (pulled > threshold) { pulled = 0f; onExpandedChange(false) }
                }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity { pulled = 0f; return Velocity.Zero }
        }
    }
    Surface(color = colors.surface, contentColor = colors.onSurface, shadowElevation = 8.dp, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 16.dp)) {
            // tutta la riga in alto è il comando: grande, si tocca anche coi guanti, e si può trascinare
            var drag by remember { mutableFloatStateOf(0f) }
            val toggleLabel = stringResource(if (expanded) R.string.show_less else R.string.show_more)
            Column(
                Modifier.fillMaxWidth()
                    .pointerInput(expanded) {
                        detectVerticalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (drag < -threshold) onExpandedChange(true)
                                else if (drag > threshold) onExpandedChange(false)
                            },
                        ) { _, dy -> drag += dy }
                    }
                    .clickable(onClickLabel = toggleLabel, role = Role.Button) { onExpandedChange(!expanded) }
                    .padding(start = 20.dp, end = 12.dp, bottom = 4.dp),
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(width = 40.dp, height = 5.dp).background(colors.outline, RoundedCornerShape(50)))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActivityRow(live, activity, gpsLost, now, Modifier.weight(1f))
                    Icon(
                        if (expanded) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess, null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).size(32.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                Column(
                    Modifier.fillMaxSize().nestedScroll(pullToCollapse).verticalScroll(scroll)
                        .padding(horizontal = 20.dp).padding(bottom = 12.dp),
                ) {
                    if (live.paused) {
                        Text(stringResource(R.string.paused_hint), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(16.dp))
                    } else {
                        HeroBlock(stats, liveRun)
                        Spacer(Modifier.height(16.dp))
                    }
                    if (expanded) MoreStats(stats, liveRun) else TodayRow(stats)
                }
                // c'è altro sotto: una sfumatura lo dice, invece di tagliare l'ultima riga di netto
                if (scroll.canScrollForward) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(32.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, colors.surface))),
                    )
                }
            }
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = if (live.paused) onResume else onPause,
                    modifier = Modifier.weight(1f).height(64.dp),
                ) {
                    Icon(if (live.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (live.paused) R.string.resume else R.string.pause), style = MaterialTheme.typography.titleMedium)
                }
                // finire la giornata non è un pericolo: Stop scuro e deciso, il rosso è solo per "Ferma e scarta"
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.inverseSurface, contentColor = colors.inverseOnSurface),
                    modifier = Modifier.weight(1f).height(64.dp),
                ) {
                    Icon(Icons.Filled.Stop, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stop), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Cosa sto facendo, e da quanto si registra (in pausa un solo orologio: quello della pausa). */
@Composable
private fun ActivityRow(live: LiveState, activity: Activity?, gpsLost: Boolean, now: Long, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val (icon, label) = if (live.paused) {
            val pausedMs = now - live.pausedSince
            Icons.Filled.Pause to if (pausedMs < 60_000) stringResource(R.string.just_paused)
            else stringResource(R.string.paused_for, Format.elapsed(pausedMs))
        } else {
            activityLabel(activity, gpsLost = gpsLost)
        }
        Icon(icon, null, tint = colors.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (!live.paused) {
            val active = live.activeMs(now)
            val elapsed = if (active < 60_000) stringResource(R.string.just_started) else Format.elapsed(active)
            val desc = stringResource(R.string.elapsed_desc, elapsed)
            Text(
                elapsed,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.semantics { contentDescription = desc },
            )
        }
    }
}

/** I due numeri grandi, uguali in compatto ed espanso: la discesa in corso, o l'ultima conclusa. */
@Composable
private fun HeroBlock(stats: SessionStats, liveRun: LiveRun?) {
    val colors = MaterialTheme.colorScheme
    val last = lastFinishedRun(stats, liveRun)
    when {
        liveRun != null -> {
            Text(stringResource(R.string.this_run), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
            Row {
                HeroStat(stringResource(R.string.run_vertical_so_far), Format.meters(liveRun.vertical), Modifier.weight(1f))
                HeroStat(stringResource(R.string.last_run_top), Format.speed(liveRun.maxSpeed), Modifier.weight(1f))
            }
        }
        last != null -> {
            Text(stringResource(R.string.last_run), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
            Row {
                HeroStat(stringResource(R.string.last_run_vertical), Format.meters(last.vertical), Modifier.weight(1f))
                HeroStat(stringResource(R.string.last_run_top), Format.speed(last.maxSpeed), Modifier.weight(1f))
            }
        }
        else -> Text(stringResource(R.string.no_runs_yet), style = MaterialTheme.typography.titleLarge)
    }
}

/** L'ultima discesa conclusa: se quella in corso è già stata contata, è la precedente. */
private fun lastFinishedRun(stats: SessionStats, liveRun: LiveRun?) =
    if (liveRun?.countedAsLastRun == true) stats.runs.getOrNull(stats.runs.size - 2) else stats.runs.lastOrNull()

/** La giornata in tre numeri, ciascuno con la sua etichetta: il tabellone dell'occhiata. */
@Composable
private fun TodayRow(stats: SessionStats) {
    StatSection(
        stringResource(R.string.today),
        listOf(
            stringResource(R.string.stat_runs) to stats.runCount.toString(),
            stringResource(R.string.stat_vertical) to Format.meters(stats.verticalDrop),
            stringResource(R.string.stat_skied) to Format.distance(stats.skiDistance),
        ),
    )
}

/** Pannello espanso: i dettagli della discesa e una giornata di sei numeri. Il resto è per la sera. */
@Composable
private fun MoreStats(stats: SessionStats, liveRun: LiveRun?) {
    if (liveRun != null) {
        // continua "Questa discesa" dei numeri grandi qui sopra: stesso titolo, non ripetuto
        StatGrid(
            listOf(
                stringResource(R.string.run_speed_now) to Format.speed(liveRun.speedNow),
                stringResource(R.string.run_time) to Format.duration(liveRun.durationMs),
            ),
            columns = 3,
        )
        Spacer(Modifier.height(20.dp))
    }
    lastFinishedRun(stats, liveRun)?.let { last ->
        val details = listOf(
            stringResource(R.string.stat_avg_speed) to Format.speed(last.avgSpeed),
            stringResource(R.string.stat_run_length) to Format.distance(last.distance),
            stringResource(R.string.run_time) to Format.duration(last.durationMs),
        )
        if (liveRun != null) {
            // in grande c'è la discesa in corso: l'ultima conclusa ha la sua sezione, completa
            StatSection(
                stringResource(R.string.last_run),
                listOf(
                    stringResource(R.string.last_run_vertical) to Format.meters(last.vertical),
                    stringResource(R.string.last_run_top) to Format.speed(last.maxSpeed),
                ) + details,
            )
        } else {
            // continua "Ultima discesa" dei numeri grandi qui sopra: stesso titolo, non ripetuto
            StatGrid(details, columns = 3)
            Spacer(Modifier.height(20.dp))
        }
    }
    StatSection(
        stringResource(R.string.today),
        buildList {
            add(stringResource(R.string.stat_runs) to stats.runCount.toString())
            add(stringResource(R.string.stat_vertical) to Format.meters(stats.verticalDrop))
            add(stringResource(R.string.stat_skied) to Format.distance(stats.skiDistance))
            add(stringResource(R.string.stat_top_speed) to Format.speed(stats.maxSpeed))
            add(stringResource(R.string.stat_ski_time) to Format.elapsed(stats.skiTimeMs))
            add(stringResource(R.string.stat_on_lifts) to Format.elapsed(stats.liftTimeMs))
            if (stats.waitTimeMs >= 60_000) add(stringResource(R.string.stat_in_queue) to Format.elapsed(stats.waitTimeMs))
        },
    )
}

@Composable
private fun StatSection(title: String, items: List<Pair<String, String>>) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp).semantics { heading() },
    )
    StatGrid(items, columns = 3)
    Spacer(Modifier.height(20.dp))
}

/** Senza segnale non si sa cosa stia facendo: lo si dice, invece di indovinare "fermo". */
@Composable
private fun activityLabel(activity: Activity?, gpsLost: Boolean): Pair<ImageVector, String> = when {
    gpsLost -> Icons.Filled.LocationSearching to stringResource(R.string.activity_searching)
    activity == Activity.LIFT -> Icons.AutoMirrored.Filled.TrendingUp to stringResource(R.string.activity_lift)
    activity == Activity.RUN -> Icons.Filled.DownhillSkiing to stringResource(R.string.activity_run)
    // non ⏸: quello è la pausa scelta da chi scia
    activity == Activity.STOPPED -> Icons.Filled.PersonPinCircle to stringResource(R.string.activity_stopped)
    // posizioni ci sono, ma troppo poche per capire cosa stia facendo
    else -> Icons.Filled.MyLocation to stringResource(R.string.activity_starting)
}

/** Uno dei due numeri da leggere in un'occhiata. */
@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        FitText(value, MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold))
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------------------------------------------------------------------------------------
// Fine giornata

@Composable
private fun DaySavedDialog(day: FinishResult, onOpen: (Long) -> Unit, onDone: () -> Unit) {
    val s = day.session
    val colors = MaterialTheme.colorScheme
    // un tocco col guanto fuori dal dialogo non deve far perdere il riepilogo della giornata
    SnowDialog(onDismiss = onDone, dismissOnOutside = false) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(72.dp)
                .background(if (s == null) colors.surfaceVariant else colors.primaryContainer, CircleShape)
                .then(if (s == null) Modifier.border(2.dp, colors.outline, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            when {
                s != null -> Icon(painterResource(R.drawable.ic_paw), null, tint = colors.onPrimaryContainer, modifier = Modifier.size(36.dp))
                day.discarded == DiscardReason.NO_GPS -> Icon(Icons.Filled.GpsOff, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
                else -> Icon(Icons.Filled.HourglassEmpty, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (s == null) {
            Text(
                stringResource(R.string.discarded_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (day.discarded == DiscardReason.NO_GPS) R.string.discarded_nogps_text else R.string.discarded_text),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.ok), style = MaterialTheme.typography.titleMedium)
            }
            return@SnowDialog
        }
        // il risultato è il titolo: è il momento che si ricorda della giornata
        Text(
            stringResource(R.string.saved_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.primary,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Row {
            HeroStat(stringResource(R.string.stat_runs), s.runCount.toString(), Modifier.weight(1f))
            HeroStat(stringResource(R.string.stat_vertical), Format.meters(s.verticalDrop), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.live_secondary, Format.speed(s.maxSpeed), Format.distance(s.skiDistance)),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
        )
        Text(
            s.resort ?: s.name ?: Format.day(s.startTime),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        DialogButtons(
            primary = stringResource(R.string.saved_open) to { onOpen(s.id) },
            secondary = stringResource(R.string.saved_done) to onDone,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Dialoghi con pulsanti grandi, uno sopra l'altro: si premono anche coi guanti

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SnowDialog(
    onDismiss: () -> Unit,
    dismissOnOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnClickOutside = dismissOnOutside)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.padding(24.dp), content = content)
        }
    }
}

@Composable
private fun DialogText(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(12.dp))
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DialogButtons(
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.height(24.dp))
    Button(
        onClick = primary.second,
        colors = if (destructive) ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
        else ButtonDefaults.buttonColors(),
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) { Text(primary.first, style = MaterialTheme.typography.titleMedium) }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = secondary.second, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Text(secondary.first, style = MaterialTheme.typography.titleMedium)
    }
}
