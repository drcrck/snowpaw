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
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import io.github.drcrck.snowpaw.tracking.FinishedDay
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
    var permissionDenied by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var batteryWarning by remember { mutableStateOf(false) }
    // si è andati nelle impostazioni della batteria: al ritorno la registrazione parte da sola
    var pendingStart by rememberSaveable { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
        else permissionDenied = true
    }
    val startOrAsk = {
        if (TrackingService.hasLocationPermission(context)) TrackingService.start(context)
        else launcher.launch(permissions)
    }
    val onStart = {
        if (Battery.shouldWarn(context)) batteryWarning = true else startOrAsk()
    }
    LifecycleResumeEffect(pendingStart) {
        if (pendingStart) {
            pendingStart = false
            startOrAsk()
        }
        onPauseOrDispose { }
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
                    startOrAsk()
                },
            )
        }
    }
    if (confirmStop) {
        SnowDialog(onDismiss = { confirmStop = false }) {
            DialogText(stringResource(R.string.stop_title), stringResource(R.string.stop_text))
            DialogButtons(
                primary = stringResource(R.string.stop_confirm) to {
                    confirmStop = false
                    TrackingService.stop(context)
                },
                secondary = stringResource(R.string.keep_going) to { confirmStop = false },
                destructive = true,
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
// Durante la registrazione: mappa grande, sotto la risposta all'occhiata in seggiovia

@Composable
private fun RecordingView(live: LiveState, onStop: () -> Unit, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1_000) }
    }
    var follow by rememberSaveable { mutableStateOf(true) }
    val fix = live.lastFix
    val gpsLostMs = if (live.lastFixAt > 0) now - live.lastFixAt else 0L
    val gpsLost = fix != null && gpsLostMs > GPS_LOST_MS
    val activity = remember(live.track) { SkiAnalyzer.currentActivity(live.track) }

    Column(modifier) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (fix == null && live.track.isEmpty()) {
                // senza posizione la mappa mostrerebbe il mare al largo dell'Africa (0, 0)
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.waiting_gps), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LiveMap(
                    points = live.track,
                    segments = live.stats.segments,
                    position = fix ?: live.track.lastOrNull(),
                    follow = follow,
                    onUserMoved = { follow = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // la mappa arriva sotto la barra di stato: senza questa fascia ora e batteria sparirebbero sulla mappa chiara
            Box(
                Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
            )
            StatusPill(
                fix = fix,
                gpsLost = gpsLost,
                gpsLostMs = gpsLostMs,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp),
            )
            if (!follow && (fix != null || live.track.isNotEmpty())) {
                FloatingActionButton(
                    onClick = { follow = true },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                ) { Icon(Icons.Filled.MyLocation, stringResource(R.string.recenter)) }
            }
        }
        LivePanel(live, activity = activity, gpsLost = gpsLost, elapsedMs = now - live.startTime, onStop = onStop)
    }
}

/** In alto sulla mappa: sta registrando, e com'è il GPS. La zampa pulsa solo mentre arrivano posizioni. */
@Composable
private fun StatusPill(fix: TrackPoint?, gpsLost: Boolean, gpsLostMs: Long, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = if (gpsLost) colors.errorContainer else colors.surface,
        contentColor = if (gpsLost) colors.onErrorContainer else colors.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (gpsLost) {
                Icon(Icons.Filled.GpsOff, null, modifier = Modifier.size(18.dp))
            } else {
                val pulse = rememberInfiniteTransition(label = "alive")
                val alpha by pulse.animateFloat(
                    initialValue = 1f, targetValue = if (fix != null) 0.35f else 1f,
                    animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                    label = "alive",
                )
                Icon(
                    painterResource(R.drawable.ic_paw), null,
                    tint = colors.error,
                    modifier = Modifier.size(18.dp).alpha(alpha),
                )
            }
            Spacer(Modifier.width(8.dp))
            val gps = when {
                fix == null -> stringResource(R.string.waiting_gps)
                gpsLost && gpsLostMs >= 60_000 -> stringResource(R.string.gps_lost_for, Format.elapsed(gpsLostMs))
                gpsLost -> stringResource(R.string.gps_lost)
                (fix.accuracy ?: 0f) <= GPS_GOOD_M -> stringResource(R.string.gps_good)
                else -> stringResource(R.string.gps_weak)
            }
            Text(
                stringResource(R.string.recording) + " · " + gps,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun LivePanel(live: LiveState, activity: Activity?, gpsLost: Boolean, elapsedMs: Long, onStop: () -> Unit) {
    val stats = live.stats
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surface, contentColor = colors.onSurface, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (icon, label) = activityLabel(activity, noTrack = live.track.isEmpty(), gpsLost = gpsLost)
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val elapsed = Format.elapsed(elapsedMs)
                val desc = stringResource(R.string.elapsed_desc, elapsed)
                Text(
                    elapsed,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = desc },
                )
            }
            Spacer(Modifier.height(12.dp))
            Row {
                HeroStat(stringResource(R.string.stat_runs), stats.runCount.toString(), Modifier.weight(1f))
                HeroStat(stringResource(R.string.stat_vertical), Format.meters(stats.verticalDrop), Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.live_secondary, Format.speed(stats.maxSpeed), Format.distance(stats.skiDistance)),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
                modifier = Modifier.fillMaxWidth().height(64.dp),
            ) {
                Icon(Icons.Filled.Stop, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.stop), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Senza segnale non si sa cosa stia facendo: lo si dice, invece di indovinare "fermo". */
@Composable
private fun activityLabel(activity: Activity?, noTrack: Boolean, gpsLost: Boolean): Pair<ImageVector, String> = when {
    gpsLost -> Icons.Filled.LocationSearching to stringResource(R.string.activity_searching)
    activity == Activity.LIFT -> Icons.AutoMirrored.Filled.TrendingUp to stringResource(R.string.activity_lift)
    activity == Activity.RUN -> Icons.Filled.DownhillSkiing to stringResource(R.string.activity_run)
    activity == Activity.STOPPED -> Icons.Filled.Pause to stringResource(R.string.activity_stopped)
    noTrack -> Icons.Filled.MyLocation to stringResource(R.string.activity_starting)
    else -> Icons.Filled.LocationSearching to stringResource(R.string.activity_searching)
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
private fun DaySavedDialog(day: FinishedDay, onOpen: (Long) -> Unit, onDone: () -> Unit) {
    val s = day.session
    SnowDialog(onDismiss = onDone) {
        Box(
            Modifier.align(Alignment.CenterHorizontally).size(72.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_paw), null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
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
                stringResource(R.string.discarded_text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.ok), style = MaterialTheme.typography.titleMedium)
            }
            return@SnowDialog
        }
        Text(
            stringResource(R.string.saved_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            listOfNotNull(s.name ?: Format.day(s.startTime), s.resort).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Row {
            HeroStat(stringResource(R.string.stat_runs), s.runCount.toString(), Modifier.weight(1f))
            HeroStat(stringResource(R.string.stat_vertical), Format.meters(s.verticalDrop), Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.live_secondary, Format.speed(s.maxSpeed), Format.distance(s.skiDistance)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun SnowDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BasicAlertDialog(onDismissRequest = onDismiss) {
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
