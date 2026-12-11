package io.github.drcrck.snowpaw.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.ads.Ads
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.tracking.LiveState
import io.github.drcrck.snowpaw.tracking.TrackingService
import io.github.drcrck.snowpaw.util.Battery
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.delay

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
    var permissionDenied by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }

    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
        else permissionDenied = true
    }
    var batteryWarning by remember { mutableStateOf(false) }
    val startOrAsk = {
        if (TrackingService.hasLocationPermission(context)) TrackingService.start(context)
        else launcher.launch(permissions)
    }
    val onStart = {
        if (Battery.shouldWarn(context)) batteryWarning = true else startOrAsk()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onOpenRecords) { Icon(Icons.Filled.EmojiEvents, stringResource(R.string.records)) }
                    IconButton(onClick = onOpenAbout) { Icon(Icons.Outlined.Info, stringResource(R.string.about)) }
                },
            )
        },
        // Pubblicità (solo versione Play): mai mentre si registra
        bottomBar = { if (!live.recording) Ads.Banner(Modifier.fillMaxWidth().navigationBarsPadding()) },
    ) { pad ->
        if (live.recording) {
            RecordingView(
                live,
                onStop = { confirmStop = true },
                modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            )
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
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (sessions.isEmpty()) {
                item { Text(stringResource(R.string.no_days), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(sessions, key = { it.id }) { SessionRow(it) { onOpenSession(it.id) } }
        }
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            confirmButton = { TextButton(onClick = { permissionDenied = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.permission_title)) },
            text = { Text(stringResource(R.string.permission_text)) },
        )
    }
    if (batteryWarning) {
        AlertDialog(
            onDismissRequest = { batteryWarning = false },
            confirmButton = {
                TextButton(onClick = {
                    batteryWarning = false
                    Battery.markWarned(context)
                    Battery.openSettings(context)
                }) { Text(stringResource(R.string.battery_open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    batteryWarning = false
                    Battery.markWarned(context)
                    startOrAsk()
                }) { Text(stringResource(R.string.battery_record_anyway)) }
            },
            title = { Text(stringResource(R.string.battery_title)) },
            text = {
                val hint = when (Battery.brand) {
                    Battery.Brand.XIAOMI -> R.string.battery_hint_xiaomi
                    Battery.Brand.HUAWEI -> R.string.battery_hint_huawei
                    Battery.Brand.SAMSUNG -> R.string.battery_hint_samsung
                    Battery.Brand.OTHER -> R.string.battery_hint_other
                }
                Text(stringResource(R.string.battery_text) + "\n\n" + stringResource(hint))
            },
        )
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; TrackingService.stop(context) }) { Text(stringResource(R.string.stop)) }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text(stringResource(R.string.keep_going)) } },
            title = { Text(stringResource(R.string.stop_title)) },
            text = { Text(stringResource(R.string.stop_text)) },
        )
    }
}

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
                Text(stringResource(R.string.start), fontSize = 18.sp)
            }
        }
    }
}

/** Durante la registrazione: mappa grande con traccia e posizione, sotto i numeri della giornata. */
@Composable
private fun RecordingView(live: LiveState, onStop: () -> Unit, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { now = System.currentTimeMillis(); delay(1_000) }
    }
    var follow by rememberSaveable { mutableStateOf(true) }
    val fix = live.lastFix
    val stats = live.stats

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
                    segments = stats.segments,
                    position = fix ?: live.track.lastOrNull(),
                    follow = follow,
                    onUserMoved = { follow = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                shadowElevation = 2.dp,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FiberManualRecord, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.recording) + " · " + when {
                            fix == null -> stringResource(R.string.waiting_gps)
                            fix.accuracy != null -> stringResource(R.string.gps_accuracy, fix.accuracy.toInt())
                            else -> stringResource(R.string.gps_ok)
                        },
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (!follow && fix != null) {
                SmallFloatingActionButton(
                    onClick = { follow = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                ) { Icon(Icons.Filled.MyLocation, stringResource(R.string.recenter)) }
            }
        }
        Surface(color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        Format.duration(now - live.startTime),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        Format.speed(fix?.speed?.toDouble() ?: 0.0),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                StatGrid(
                    listOf(
                        stringResource(R.string.stat_runs) to stats.runCount.toString(),
                        stringResource(R.string.stat_vertical) to Format.meters(stats.verticalDrop),
                        stringResource(R.string.stat_ski_distance) to Format.distance(stats.skiDistance),
                        stringResource(R.string.stat_top_speed) to Format.speed(stats.maxSpeed),
                        stringResource(R.string.stat_altitude) to Format.meters(fix?.altitude),
                        stringResource(R.string.stat_lifts) to stats.lifts.size.toString(),
                    ),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    Icon(Icons.Filled.Stop, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stop), fontSize = 18.sp)
                }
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
                    stringResource(R.string.stat_ski_distance) to Format.distance(s.skiDistance),
                    stringResource(R.string.stat_top_speed) to Format.speed(s.maxSpeed),
                ),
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
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DownhillSkiing, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name ?: Format.day(s.startTime), style = MaterialTheme.typography.titleSmall)
                val times = stringResource(R.string.time_range, Format.time(s.startTime), s.endTime?.let(Format::time) ?: "")
                Text(
                    listOfNotNull(if (s.name != null) Format.shortDay(s.startTime) else null, s.resort, times).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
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
}
