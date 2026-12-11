package io.github.drcrck.snowpaw

import android.os.Bundle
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
import io.github.drcrck.snowpaw.ui.DetailScreen
import io.github.drcrck.snowpaw.ui.HomeScreen
import io.github.drcrck.snowpaw.ui.MainViewModel
import io.github.drcrck.snowpaw.ui.SnowpawTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SnowpawTheme { SnowpawNavigation() } }
        // Consenso pubblicità (UMP) e AdMob: solo nella versione Play, no-op nella foss
        Ads.init(this)
    }
}

@Composable
private fun SnowpawNavigation(vm: MainViewModel = viewModel()) {
    var openSession by rememberSaveable { mutableStateOf<Long?>(null) }
    val id = openSession
    if (id == null) {
        HomeScreen(vm, onOpenSession = { openSession = it })
    } else {
        BackHandler { openSession = null }
        DetailScreen(vm, id, onBack = { openSession = null })
    }
}
