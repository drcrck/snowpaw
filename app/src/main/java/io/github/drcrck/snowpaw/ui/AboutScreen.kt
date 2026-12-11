package io.github.drcrck.snowpaw.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import io.github.drcrck.snowpaw.BuildConfig
import io.github.drcrck.snowpaw.util.Battery
import io.github.drcrck.snowpaw.R
import io.github.drcrck.snowpaw.ads.Ads
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val SOURCE_URL = "https://github.com/drcrck/snowpaw"
private const val PRIVACY_URL = "https://github.com/drcrck/snowpaw/blob/main/PRIVACY.md"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    // si rilegge lo stato della batteria quando si torna dalle impostazioni
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val batteryOk = remember(lifecycleState) { Battery.isUnrestricted(context) }
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            runCatching { vm.exportBackup(uri) }
                .onSuccess { toast(context.getString(R.string.backup_done, it)) }
                .onFailure { toast(context.getString(R.string.backup_error, it.message ?: it.javaClass.simpleName)) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { vm.importBackup(uri) }
                .onSuccess { (added, skipped) -> toast(context.getString(R.string.import_done, added, skipped)) }
                .onFailure { toast(context.getString(R.string.backup_error, it.message ?: it.javaClass.simpleName)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(0.dp, pad.calculateTopPadding(), 0.dp, pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.about_tagline), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.version, "${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR})"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(
                        stringResource(R.string.promise_open),
                        stringResource(R.string.promise_private),
                        stringResource(if (Ads.enabled) R.string.promise_ads_play else R.string.promise_ads_foss),
                    ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
            item { Section(stringResource(R.string.your_data)) }
            item {
                Row(Icons.Filled.FileDownload, stringResource(R.string.backup_export), stringResource(R.string.backup_export_text)) {
                    exportLauncher.launch("snowpaw-backup-${LocalDate.now()}.snowpaw")
                }
            }
            item {
                Row(Icons.Filled.FileUpload, stringResource(R.string.backup_import), stringResource(R.string.backup_import_text)) {
                    importLauncher.launch(arrayOf("*/*"))
                }
            }
            item {
                val ok = batteryOk
                Row(
                    Icons.Filled.BatteryChargingFull,
                    stringResource(R.string.battery_row),
                    stringResource(if (ok) R.string.battery_row_ok else R.string.battery_row_restricted),
                ) { Battery.openSettings(context) }
            }
            item { Section(stringResource(R.string.links)) }
            item { Row(Icons.Filled.Code, stringResource(R.string.link_source), SOURCE_URL) { open(SOURCE_URL) } }
            item { Row(Icons.Filled.Policy, stringResource(R.string.link_privacy), null) { open(PRIVACY_URL) } }
            if (activity != null && Ads.privacyOptionsRequired(activity)) {
                item { Row(Icons.Filled.PrivacyTip, stringResource(R.string.link_ad_consent), null) { Ads.showPrivacyOptions(activity) } }
            }
            item {
                Text(
                    stringResource(R.string.osm_attribution),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun Row(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, null) },
        trailingContent = if (subtitle == null || subtitle.startsWith("http")) {
            { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) }
        } else null,
        modifier = Modifier.clickable(onClick = onClick),
    )
}
