package io.github.drcrck.snowpaw.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.drcrck.snowpaw.analysis.Segment
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: MainViewModel, sessionId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember(sessionId) { mutableStateOf<SessionDetail?>(null) }
    var selected by rememberSaveable(sessionId) { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(sessionId) { detail = vm.loadDetail(sessionId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.session?.let { Format.shortDay(it.startTime) } ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch { vm.exportGpx(sessionId)?.let { shareGpx(context, it) } }
                    }) { Icon(Icons.Filled.Share, "Esporta GPX") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Elimina") }
                },
            )
        },
    ) { pad ->
        val d = detail
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val stats = d.stats
        // numero progressivo delle discese, per l'elenco
        val runNumbers = remember(stats) {
            var n = 0
            stats.segments.map { if (it.type == SegmentType.RUN) ++n else 0 }
        }

        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            TrackMap(
                points = d.points,
                segments = stats.segments,
                selected = selected,
                modifier = Modifier.fillMaxWidth().height(300.dp),
            )
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, pad.calculateBottomPadding() + 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(Format.day(d.session.startTime), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${Format.time(d.session.startTime)}–${d.session.endTime?.let(Format::time) ?: ""} · " +
                            "in pista ${Format.duration(stats.skiTimeMs)} su ${Format.duration(stats.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    StatGrid(
                        listOf(
                            "Discese" to stats.runCount.toString(),
                            "Dislivello" to Format.meters(stats.verticalDrop),
                            "Vel. max" to Format.speed(stats.maxSpeed),
                            "Distanza sci" to Format.distance(stats.skiDistance),
                            "Distanza totale" to Format.distance(stats.totalDistance),
                            "Quota max" to Format.meters(stats.maxAltitude),
                        ),
                    )
                    Spacer(Modifier.height(20.dp))
                    Text("Discese e risalite", style = MaterialTheme.typography.titleMedium)
                    if (stats.segments.isEmpty()) {
                        Text(
                            "Nessuna discesa riconosciuta in questa registrazione.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                itemsIndexed(stats.segments) { i, s ->
                    SegmentRow(
                        segment = s,
                        runNumber = runNumbers[i],
                        selected = selected == i,
                        onClick = { selected = if (selected == i) null else i },
                    )
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(sessionId)
                    onBack()
                }) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } },
            title = { Text("Eliminare la giornata?") },
            text = { Text("Il tracciato e le statistiche verranno cancellati definitivamente.") },
        )
    }
}

@Composable
private fun SegmentRow(segment: Segment, runNumber: Int, selected: Boolean, onClick: () -> Unit) {
    val isRun = segment.type == SegmentType.RUN
    val accent = when {
        selected -> TrackColors.selected
        isRun -> TrackColors.run
        else -> TrackColors.lift
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isRun) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp,
                    null,
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (isRun) "Discesa $runNumber" else "Risalita",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isRun) FontWeight.SemiBold else FontWeight.Normal,
                )
                Text(
                    "${Format.time(segment.startTime)} · ${Format.duration(segment.durationMs)} · " +
                        Format.distance(segment.distance),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    (if (isRun) "−" else "+") + Format.meters(segment.vertical),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (isRun) {
                    Text(
                        "max ${Format.speed(segment.maxSpeed)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun shareGpx(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/gpx+xml")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Esporta GPX"))
}
