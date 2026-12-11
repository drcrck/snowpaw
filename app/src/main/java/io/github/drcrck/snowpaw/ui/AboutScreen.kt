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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import android.os.Build
import android.text.format.Formatter
import io.github.drcrck.snowpaw.util.DiagLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    var betaOn by remember { mutableStateOf(DiagLog.isEnabled()) }
    val logSize = remember(lifecycleState, betaOn) { DiagLog.sizeBytes() }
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
            item { Section(stringResource(R.string.beta_section)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.beta_mode)) },
                    supportingContent = { Text(stringResource(R.string.beta_mode_text)) },
                    leadingContent = { Icon(Icons.Filled.BugReport, null) },
                    trailingContent = { Switch(checked = betaOn, onCheckedChange = null) },
                    modifier = Modifier.toggleable(value = betaOn, role = Role.Switch) {
                        betaOn = it
                        DiagLog.setEnabled(context, it)
                    },
                )
            }
            if (betaOn || logSize > 0) {
                item {
                    Row(
                        Icons.Filled.Email,
                        stringResource(R.string.beta_send),
                        stringResource(R.string.beta_send_text, Formatter.formatShortFileSize(context, logSize)),
                    ) {
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { DiagLog.export(context) }
                            if (file != null) mailLog(context, file)
                        }
                    }
                }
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

/** Apre l'app di posta col log allegato; se non c'è un'app di posta, la normale condivisione. */
private fun mailLog(context: android.content.Context, file: java.io.File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val subject = "Snowpaw ${BuildConfig.VERSION_NAME} log · ${Build.MANUFACTURER} ${Build.MODEL}"
    val mail = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.beta_mail_body))
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { if (BuildConfig.DIAG_EMAIL.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.DIAG_EMAIL)) }
    // solo app di posta: il selettore "mailto:" esclude chat e social
    val onlyMail = Intent(mail).apply { selector = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")) }
    runCatching { context.startActivity(onlyMail) }
        .onFailure { context.startActivity(Intent.createChooser(mail, subject)) }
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
