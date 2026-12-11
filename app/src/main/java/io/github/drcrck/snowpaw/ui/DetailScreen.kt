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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.ads.Ads
import io.github.drcrck.snowpaw.analysis.Segment
import io.github.drcrck.snowpaw.analysis.SegmentType
import io.github.drcrck.snowpaw.analysis.SkiAnalyzer
import io.github.drcrck.snowpaw.analysis.SkiWay
import io.github.drcrck.snowpaw.analysis.TrackPoint
import io.github.drcrck.snowpaw.util.Format
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(vm: MainViewModel, sessionId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember(sessionId) { mutableStateOf<SessionDetail?>(null) }
    var pistes by remember(sessionId) { mutableStateOf<PisteInfo?>(null) }
    var pistesLoading by remember(sessionId) { mutableStateOf(true) }
    var selected by rememberSaveable(sessionId) { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    var pistesAttempt by remember(sessionId) { mutableStateOf(0) }
    LaunchedEffect(sessionId) {
        detail = vm.loadDetail(sessionId)
    }
    LaunchedEffect(detail?.session?.id, pistesAttempt) {
        val d = detail ?: return@LaunchedEffect
        pistesLoading = true
        pistes = vm.loadPistes(d)
        pistesLoading = false
    }

    val d = detail
    val colors = remember(d, pistes) { d?.let { TrackColors.forSegments(it.stats.segments, pistes?.labels) } ?: emptyList() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d?.session?.let { Format.shortDay(it.startTime) } ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = {
                        val dd = detail ?: return@IconButton
                        scope.launch {
                            val file = vm.shareImage(dd, pistes, colors.map { it.toArgb() })
                            share(context, file, "image/png", context.getString(R.string.share_image))
                        }
                    }) { Icon(Icons.Filled.Share, stringResource(R.string.share_image)) }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.export_gpx)) },
                            leadingIcon = { Icon(Icons.Filled.FileDownload, null) },
                            onClick = {
                                menu = false
                                scope.launch {
                                    vm.exportGpx(sessionId)?.let {
                                        share(context, it, "application/gpx+xml", context.getString(R.string.export_gpx))
                                    }
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename)) },
                            leadingIcon = { Icon(Icons.Filled.Edit, null) },
                            onClick = { menu = false; renaming = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            leadingIcon = { Icon(Icons.Filled.Delete, null) },
                            onClick = { menu = false; confirmDelete = true },
                        )
                    }
                },
            )
        },
        bottomBar = { Ads.Banner(Modifier.fillMaxWidth().navigationBarsPadding()) },
    ) { pad ->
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
        val session = d.session
        val resort = pistes?.resort ?: session.resort

        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding())) {
            TrackMap(
                points = d.points,
                segments = stats.segments,
                colors = colors,
                selected = selected,
                modifier = Modifier.fillMaxWidth().height(280.dp),
            )
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(session.name ?: Format.day(session.startTime), style = MaterialTheme.typography.titleLarge)
                    val times = stringResource(R.string.time_range, Format.time(session.startTime), session.endTime?.let(Format::time) ?: "")
                    Text(
                        listOfNotNull(
                            if (session.name != null) Format.day(session.startTime) else null,
                            resort,
                        ).joinToString(" · ").ifBlank { null } ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(R.string.day_times, times, Format.duration(stats.skiTimeMs), Format.duration(stats.durationMs)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    StatGrid(
                        listOf(
                            stringResource(R.string.stat_runs) to stats.runCount.toString(),
                            stringResource(R.string.stat_vertical) to Format.meters(stats.verticalDrop),
                            stringResource(R.string.stat_top_speed) to Format.speed(stats.maxSpeed),
                            stringResource(R.string.stat_ski_distance) to Format.distance(stats.skiDistance),
                            stringResource(R.string.stat_total_distance) to Format.distance(stats.totalDistance),
                            stringResource(R.string.stat_max_altitude) to Format.meters(stats.maxAltitude),
                            stringResource(R.string.stat_ski_time) to Format.duration(stats.skiTimeMs),
                            stringResource(R.string.stat_on_lifts) to Format.duration(stats.liftTimeMs),
                            stringResource(R.string.stat_in_queue) to Format.duration(stats.waitTimeMs),
                        ),
                    )
                    Spacer(Modifier.height(16.dp))
                    ProfileCard(d.points, selected?.let { stats.segments.getOrNull(it) }, selected?.let { colors.getOrNull(it) })
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.runs_and_lifts), style = MaterialTheme.typography.titleMedium)
                    if (pistesLoading) {
                        Text(
                            stringResource(R.string.pistes_loading),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (pistes == null && stats.segments.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.pistes_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { pistesAttempt++ }) { Text(stringResource(R.string.retry)) }
                        }
                    }
                    if (stats.segments.isEmpty()) {
                        Text(
                            stringResource(R.string.no_runs),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                itemsIndexed(stats.segments) { i, s ->
                    SegmentRow(
                        segment = s,
                        runNumber = runNumbers[i],
                        label = pistes?.labels?.getOrNull(i),
                        color = colors.getOrElse(i) { TrackColors.run },
                        selected = selected == i,
                        onClick = { selected = if (selected == i) null else i },
                    )
                }
                item { AttributionText() }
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
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text)) },
        )
    }
    if (renaming && d != null) {
        var name by remember { mutableStateOf(d.session.name ?: "") }
        AlertDialog(
            onDismissRequest = { renaming = false },
            confirmButton = {
                TextButton(onClick = {
                    renaming = false
                    vm.rename(d.session, name)
                    detail = d.copy(session = d.session.copy(name = name.trim().ifBlank { null }))
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.cancel)) } },
            title = { Text(stringResource(R.string.rename_title)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.rename_hint)) },
                )
            },
        )
    }
}

/** Profilo della giornata (quota nel tempo) o, con un tratto selezionato, quota e velocità lungo il tratto. */
@Composable
private fun ProfileCard(points: List<TrackPoint>, segment: Segment?, color: Color?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (segment == null) {
                val pts = remember(points) { points.filter { it.altitude != null }.thin() }
                LineChart(
                    title = stringResource(R.string.profile_day),
                    xs = pts.map { it.time.toDouble() },
                    ys = pts.map { it.altitude!! },
                    color = MaterialTheme.colorScheme.primary,
                    format = { Format.meters(it) },
                )
            } else {
                val (xs, alt, speed) = remember(points, segment) { segmentProfile(points, segment) }
                val c = color ?: MaterialTheme.colorScheme.primary
                LineChart(stringResource(R.string.profile_altitude), xs, alt, c, { Format.meters(it) })
                LineChart(stringResource(R.string.profile_speed), xs, speed, TrackColors.selected, { Format.speed(it) })
            }
        }
    }
}

/** Distanza progressiva, quota e velocità lungo un tratto, ridotti a qualche centinaio di punti. */
private fun segmentProfile(points: List<TrackPoint>, s: Segment): Triple<List<Double>, List<Double>, List<Double>> {
    val xs = ArrayList<Double>()
    val alt = ArrayList<Double>()
    val speed = ArrayList<Double>()
    var dist = 0.0
    var lastAlt = points[s.startIndex].altitude ?: 0.0
    for (i in s.startIndex..s.endIndex) {
        if (i > s.startIndex) dist += SkiAnalyzer.distance(points[i - 1], points[i])
        lastAlt = points[i].altitude ?: lastAlt
        xs += dist
        alt += lastAlt
        speed += (points[i].speed?.toDouble() ?: 0.0).coerceAtMost(SkiAnalyzer.MAX_PLAUSIBLE_SPEED_MS)
    }
    val idx = xs.indices.toList().thin()
    return Triple(idx.map { xs[it] }, idx.map { alt[it] }, idx.map { speed[it] })
}

@Composable
private fun SegmentRow(
    segment: Segment,
    runNumber: Int,
    label: SkiWay?,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val isRun = segment.type == SegmentType.RUN
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(if (selected) TrackColors.selected else color, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isRun) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp,
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val title = if (isRun) stringResource(R.string.run_n, runNumber) else stringResource(R.string.lift)
                val name = label?.name ?: label?.ref
                    ?: label?.liftType?.let { liftTypeName(it) }
                Text(
                    if (name != null) "$title · $name" else title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isRun) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
                val details = buildList {
                    add(Format.time(segment.startTime))
                    add(Format.duration(segment.durationMs))
                    add(Format.distance(segment.distance))
                    if (!isRun && segment.waitMs >= 30_000) add(stringResource(R.string.queue, Format.duration(segment.waitMs)))
                }
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text((if (isRun) "−" else "+") + Format.meters(segment.vertical), style = MaterialTheme.typography.titleSmall)
                if (isRun) {
                    Text(
                        stringResource(R.string.top_speed_short, Format.speed(segment.maxSpeed)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun liftTypeName(type: String): String? = when (type) {
    "chair_lift" -> stringResource(R.string.lift_chair_lift)
    "gondola" -> stringResource(R.string.lift_gondola)
    "cable_car" -> stringResource(R.string.lift_cable_car)
    "drag_lift" -> stringResource(R.string.lift_drag_lift)
    "t-bar" -> stringResource(R.string.lift_t_bar)
    "j-bar" -> stringResource(R.string.lift_j_bar)
    "platter" -> stringResource(R.string.lift_platter)
    "rope_tow" -> stringResource(R.string.lift_rope_tow)
    "magic_carpet" -> stringResource(R.string.lift_magic_carpet)
    "mixed_lift" -> stringResource(R.string.lift_mixed_lift)
    else -> null
}

@Composable
private fun AttributionText() {
    Text(
        stringResource(R.string.osm_attribution),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}

fun share(context: Context, file: File, mime: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title))
}
