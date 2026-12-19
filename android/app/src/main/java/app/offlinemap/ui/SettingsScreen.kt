package app.offlinemap.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.offlinemap.MapViewModel
import app.offlinemap.R
import app.organicmaps.sdk.settings.UnitLocale
import app.organicmaps.sdk.sound.TtsPlayer
import app.organicmaps.sdk.util.Config

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MapViewModel, onBack: () -> Unit) {
    val theme by vm.themeMode.collectAsState()
    val useDynamic by vm.dynamicColor.collectAsState()
    var units by remember { mutableStateOf(UnitLocale.getUnits()) }
    var tts by remember { mutableStateOf(TtsPlayer.isEnabled()) }
    var keepOn by remember { mutableStateOf(Config.isKeepScreenOnEnabled()) }
    var zoom by remember { mutableStateOf(Config.showZoomButtons()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.om_settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.om_back)) }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(stringResource(R.string.om_theme), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                val opts = listOf(
                    ThemeMode.System to R.string.om_theme_system,
                    ThemeMode.Light to R.string.om_theme_light,
                    ThemeMode.Dark to R.string.om_theme_dark,
                )
                opts.forEachIndexed { i, (m, label) ->
                    SegmentedButton(
                        selected = theme == m,
                        onClick = { vm.setThemeMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                    ) { Text(stringResource(label)) }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ToggleRow("Dynamic color (Material You)", useDynamic) { vm.setDynamicColor(it) }
            }

            Text(
                stringResource(R.string.om_units),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 20.dp),
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                val opts = listOf(UnitLocale.UNITS_METRIC to R.string.om_units_metric, UnitLocale.UNITS_FOOT to R.string.om_units_imperial)
                opts.forEachIndexed { i, (u, label) ->
                    SegmentedButton(
                        selected = units == u,
                        onClick = { units = u; UnitLocale.setUnits(u) },
                        shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                    ) { Text(stringResource(label)) }
                }
            }

            ToggleRow(stringResource(R.string.om_voice), tts) { tts = it; TtsPlayer.setEnabled(it) }
            ToggleRow(stringResource(R.string.om_keep_screen_on), keepOn) { keepOn = it; Config.setKeepScreenOnEnabled(it) }
            ToggleRow(stringResource(R.string.om_zoom_buttons), zoom) { zoom = it; Config.setShowZoomButtons(it) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}
