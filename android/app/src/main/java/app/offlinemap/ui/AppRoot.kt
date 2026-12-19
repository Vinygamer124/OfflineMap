package app.offlinemap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.offlinemap.Boot
import app.offlinemap.MapViewModel
import app.offlinemap.R

enum class Screen { Map, Downloads, Bookmarks, Settings }

@Composable
fun AppRoot(vm: MapViewModel, requestLocation: () -> Unit) {
    val boot by vm.boot.collectAsState()
    val mode by vm.themeMode.collectAsState()
    val dark = isNight(mode)
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    LaunchedEffect(systemDark) { vm.onSystemDarkChanged(systemDark) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val b = boot) {
            Boot.Ready -> MainShell(vm, requestLocation)
            else -> BootScreen(b, vm)
        }
    }
}

@Composable
private fun MainShell(vm: MapViewModel, requestLocation: () -> Unit) {
    var screen by rememberSaveable { mutableStateOf(Screen.Map) }
    BackHandler(enabled = screen != Screen.Map) { screen = Screen.Map }

    Box(Modifier.fillMaxSize()) {
        // The map stays composed under every other screen so the GL surface is never rebuilt.
        MapScreen(vm = vm, requestLocation = requestLocation, onNavigate = { screen = it })

        val slide = slideInHorizontally { it / 4 } + fadeIn()
        val slideOut = slideOutHorizontally { it / 4 } + fadeOut()
        AnimatedVisibility(screen == Screen.Downloads, enter = slide, exit = slideOut) {
            DownloadsScreen(vm = vm, onBack = { screen = Screen.Map })
        }
        AnimatedVisibility(screen == Screen.Bookmarks, enter = slide, exit = slideOut) {
            BookmarksScreen(onBack = { screen = Screen.Map }, onShown = { screen = Screen.Map })
        }
        AnimatedVisibility(screen == Screen.Settings, enter = slide, exit = slideOut) {
            SettingsScreen(vm = vm, onBack = { screen = Screen.Map })
        }
    }
}

@Composable
private fun BootScreen(boot: Boot, vm: MapViewModel) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.om_first_run_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.om_first_run_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
        when (boot) {
            is Boot.Downloading -> LinearProgressIndicator(
                progress = { if (boot.total > 0) boot.done.toFloat() / boot.total else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            is Boot.Failed -> Button(onClick = vm::retryBoot) { Text(stringResource(R.string.om_retry)) }
            else -> CircularProgressIndicator()
        }
    }
}
