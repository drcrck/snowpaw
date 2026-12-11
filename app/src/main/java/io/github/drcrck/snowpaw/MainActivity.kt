package io.github.drcrck.snowpaw

import android.os.Bundle
import io.github.drcrck.snowpaw.tracking.TrackingState
import io.github.drcrck.snowpaw.tracking.TrackingService
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.drcrck.snowpaw.ads.Ads
import io.github.drcrck.snowpaw.ui.AboutScreen
import io.github.drcrck.snowpaw.ui.DetailScreen
import io.github.drcrck.snowpaw.ui.RecordsScreen
import io.github.drcrck.snowpaw.ui.HomeScreen
import io.github.drcrck.snowpaw.ui.MainViewModel
import io.github.drcrck.snowpaw.ui.SnowpawTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleFinish(intent)
        setContent { SnowpawTheme { SnowpawNavigation() } }
        // Consenso pubblicità (UMP) e AdMob: solo nella versione Play, no-op nella foss
        Ads.init(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleFinish(intent)
    }

    /** "Termina la giornata" dalla notifica: si chiede conferma nell'app, mai con un tocco solo. */
    private fun handleFinish(intent: Intent?) {
        if (intent?.getBooleanExtra(TrackingService.EXTRA_FINISH, false) == true) {
            intent.removeExtra(TrackingService.EXTRA_FINISH)
            TrackingState.requestFinish()
        }
    }
}

/** Schermate dell'app: navigazione minima, senza librerie. */
private sealed interface Screen : java.io.Serializable {
    data object Home : Screen { private fun readResolve(): Any = Home }
    data object Records : Screen { private fun readResolve(): Any = Records }
    data object About : Screen { private fun readResolve(): Any = About }
    data class Day(val id: Long, val from: Screen) : Screen
}

@Composable
private fun SnowpawNavigation(vm: MainViewModel = viewModel()) {
    var screen by rememberSaveable { mutableStateOf<Screen>(Screen.Home) }
    when (val s = screen) {
        Screen.Home -> HomeScreen(
            vm,
            onOpenSession = { screen = Screen.Day(it, Screen.Home) },
            onOpenRecords = { screen = Screen.Records },
            onOpenAbout = { screen = Screen.About },
        )
        Screen.Records -> {
            BackHandler { screen = Screen.Home }
            RecordsScreen(vm, onBack = { screen = Screen.Home }, onOpenSession = { screen = Screen.Day(it, Screen.Records) })
        }
        Screen.About -> {
            BackHandler { screen = Screen.Home }
            AboutScreen(vm, onBack = { screen = Screen.Home })
        }
        is Screen.Day -> {
            BackHandler { screen = s.from }
            DetailScreen(vm, s.id, onBack = { screen = s.from })
        }
    }
}
