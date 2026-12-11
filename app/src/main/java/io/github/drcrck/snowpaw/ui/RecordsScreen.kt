package io.github.drcrck.snowpaw.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.data.SessionEntity
import io.github.drcrck.snowpaw.util.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordsScreen(vm: MainViewModel, onBack: () -> Unit, onOpenSession: (Long) -> Unit) {
    val records by vm.records.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.records)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { pad ->
        val r = records
        LazyColumn(
            contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 8.dp, 16.dp, pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (r == null) {
                item { Text(stringResource(R.string.records_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                return@LazyColumn
            }
            item { SeasonCard(r.lifetime, title = stringResource(R.string.records_lifetime)) }
            item { Header(stringResource(R.string.records_personal)) }
            val personal = listOf(
                Triple(R.string.record_top_speed, r.topSpeed) { s: SessionEntity -> Format.speed(s.maxSpeed) },
                Triple(R.string.record_most_vertical, r.mostVertical) { s: SessionEntity -> Format.meters(s.verticalDrop) },
                Triple(R.string.record_most_runs, r.mostRuns) { s: SessionEntity -> s.runCount.toString() },
                Triple(R.string.record_longest_day, r.longestDay) { s: SessionEntity -> Format.distance(s.skiDistance) },
            )
            items(personal) { (label, session, value) ->
                if (session != null) RecordRow(stringResource(label), value(session), session) { onOpenSession(session.id) }
            }
            if (r.seasons.size > 1) {
                item { Header(stringResource(R.string.records_seasons)) }
                items(r.seasons) { SeasonCard(it) }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun RecordRow(label: String, value: String, session: SessionEntity, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, null, tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                Text(
                    listOfNotNull(session.name ?: Format.shortDay(session.startTime), session.resort).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
