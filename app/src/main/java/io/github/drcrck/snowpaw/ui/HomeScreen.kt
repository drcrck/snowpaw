package io.github.drcrck.snowpaw.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
    val onStart = {
        if (TrackingService.hasLocationPermission(context)) TrackingService.start(context)
        else launcher.launch(permissions)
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
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = pad.calculateTopPadding() + 8.dp,
                bottom = pad.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { RecordCard(live, onStart = onStart, onStop = { confirmStop = true }) }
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
private fun RecordCard(live: LiveState, onStart: () -> Unit, onStop: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            if (!live.recording) {
                Text(stringResource(R.string.ready_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.ready_text), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.start), fontSize = 18.sp)
                }
                return@Column
            }

            var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) {
                while (true) { now = System.currentTimeMillis(); delay(1_000) }
            }
            val fix = live.lastFix
            val stats = live.stats

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FiberManualRecord, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.recording), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        fix == null -> stringResource(R.string.waiting_gps)
                        fix.accuracy != null -> stringResource(R.string.gps_accuracy, fix.accuracy.toInt())
                        else -> stringResource(R.string.gps_ok)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                Format.duration(now - live.startTime),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(R.string.current_speed, Format.speed(fix?.speed?.toDouble() ?: 0.0)),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(16.dp))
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
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Icon(Icons.Filled.Stop, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.stop), fontSize = 18.sp)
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
