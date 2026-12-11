package io.github.drcrck.slope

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
import io.github.drcrck.slope.ui.DetailScreen
import io.github.drcrck.slope.ui.HomeScreen
import io.github.drcrck.slope.ui.MainViewModel
import io.github.drcrck.slope.ui.SlopeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SlopeTheme { SlopeNavigation() } }
    }
}

@Composable
private fun SlopeNavigation(vm: MainViewModel = viewModel()) {
    var openSession by rememberSaveable { mutableStateOf<Long?>(null) }
    val id = openSession
    if (id == null) {
        HomeScreen(vm, onOpenSession = { openSession = it })
    } else {
        BackHandler { openSession = null }
        DetailScreen(vm, id, onBack = { openSession = null })
    }
}
