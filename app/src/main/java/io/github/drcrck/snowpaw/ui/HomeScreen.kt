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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.tracking.LiveState
import io.github.drcrck.snowpaw.tracking.TrackingService
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, onOpenSession: (Long) -> Unit) {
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

    Scaffold(topBar = { TopAppBar(title = { Text("Snowpaw", fontWeight = FontWeight.Bold) }) }) { pad ->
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
                    "Giornate",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (sessions.isEmpty()) {
                item {
                    Text(
                        "Nessuna giornata registrata. Premi “Inizia” quando sei in pista: " +
                            "Snowpaw riconosce da solo discese e risalite.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(sessions, key = { it.id }) { SessionRow(it) { onOpenSession(it.id) } }
        }
    }

    if (permissionDenied) {
        AlertDialog(
            onDismissRequest = { permissionDenied = false },
            confirmButton = { TextButton(onClick = { permissionDenied = false }) { Text("OK") } },
            title = { Text("Serve la posizione") },
            text = { Text("Per registrare le discese Snowpaw ha bisogno della posizione precisa. Puoi concederla dalle impostazioni dell'app.") },
        )
    }
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; TrackingService.stop(context) }) { Text("Termina") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Continua") } },
            title = { Text("Terminare la giornata?") },
            text = { Text("La registrazione verrà chiusa e salvata.") },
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
                Text("Pronto a sciare?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Avvia la registrazione e metti il telefono in tasca: funziona anche a schermo spento.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Inizia", fontSize = 18.sp)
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
                Text("In registrazione", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        fix == null -> "In attesa del GPS…"
                        fix.accuracy != null -> "GPS ±${fix.accuracy.toInt()} m"
                        else -> "GPS ok"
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
                "Velocità ${Format.speed(fix?.speed?.toDouble() ?: 0.0)}",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(16.dp))
            StatGrid(
                listOf(
                    "Discese" to stats.runCount.toString(),
                    "Dislivello" to Format.meters(stats.verticalDrop),
                    "Distanza sci" to Format.distance(stats.skiDistance),
                    "Vel. max" to Format.speed(stats.maxSpeed),
                    "Quota" to Format.meters(fix?.altitude),
                    "Risalite" to stats.lifts.size.toString(),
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
                Text("Termina", fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun SeasonCard(s: SeasonSummary) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Stagione ${s.label}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            StatGrid(
                listOf(
                    "Giornate" to s.days.toString(),
                    "Discese" to s.runs.toString(),
                    "Dislivello" to Format.meters(s.verticalDrop),
                    "Distanza sci" to Format.distance(s.skiDistance),
                    "Vel. max" to Format.speed(s.maxSpeed),
                ),
            )
        }
    }
}

@Composable
private fun SessionRow(s: SessionEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DownhillSkiing, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(s.name ?: Format.day(s.startTime), style = MaterialTheme.typography.titleSmall)
                Text(
                    "${Format.time(s.startTime)}–${s.endTime?.let(Format::time) ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    "${Format.runs(s.runCount)} · ${Format.meters(s.verticalDrop)} · " +
                        "${Format.distance(s.skiDistance)} · max ${Format.speed(s.maxSpeed)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
