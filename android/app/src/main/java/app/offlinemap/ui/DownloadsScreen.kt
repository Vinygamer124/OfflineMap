package app.offlinemap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.offlinemap.MapViewModel
import app.offlinemap.OfflineMapApp
import app.offlinemap.R
import app.organicmaps.sdk.downloader.CountryItem
import app.organicmaps.sdk.downloader.MapManager
import app.organicmaps.sdk.util.StringUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(vm: MapViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val om = (ctx.applicationContext as OfflineMapApp).organicMaps
    var tab by remember { mutableIntStateOf(0) }                    // 0 = all, 1 = downloaded
    val path = remember { mutableStateListOf<String>() }            // drill-down stack of region ids
    val items = remember { mutableStateListOf<CountryItem>() }
    val progress = remember { mutableStateMapOf<String, Float>() }
    var tick by remember { mutableIntStateOf(0) }

    fun reload() {
        val loc = om.locationHelper.savedLocation
        val list = ArrayList<CountryItem>()
        val root: String? = if (tab == 1) null else (path.lastOrNull() ?: MapManager.nativeGetRoot())
        MapManager.nativeListItems(root, loc?.latitude ?: 0.0, loc?.longitude ?: 0.0, loc != null, tab == 1, list)
        items.clear()
        items.addAll(list.filter { it.id.isNotEmpty() })
    }

    // Live status updates from the native downloader.
    DisposableEffect(Unit) {
        val slot = MapManager.nativeSubscribe(object : MapManager.StorageCallback {
            override fun onStatusChanged(data: List<MapManager.StorageCallbackData>) {
                android.os.Handler(android.os.Looper.getMainLooper()).post { tick++ }
            }

            override fun onProgress(countryId: String, localSize: Long, remoteSize: Long) {
                if (remoteSize > 0) progress[countryId] = localSize.toFloat() / remoteSize
            }
        })
        onDispose { MapManager.nativeUnsubscribe(slot) }
    }
    androidx.compose.runtime.LaunchedEffect(tab, path.size, tick) { reload() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.om_downloads)) },
                navigationIcon = {
                    IconButton(onClick = { if (tab == 0 && path.isNotEmpty()) path.removeAt(path.lastIndex) else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.om_back))
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.om_all_maps)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.om_downloaded)) })
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(items, key = { it.id }) { c ->
                    val busy = c.status == CountryItem.STATUS_PROGRESS || c.status == CountryItem.STATUS_ENQUEUED
                    ListItem(
                        headlineContent = { Text(c.name) },
                        supportingContent = {
                            Column {
                                Text(StringUtils.getFileSizeString(ctx, c.totalSize.takeIf { it > 0 } ?: c.size))
                                if (busy) LinearProgressIndicator(progress = { progress[c.id] ?: c.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                            }
                        },
                        trailingContent = {
                            when (c.status) {
                                CountryItem.STATUS_PROGRESS, CountryItem.STATUS_ENQUEUED ->
                                    IconButton(onClick = { MapManager.nativeCancel(c.id) }) { Icon(Icons.Filled.Close, null) }
                                CountryItem.STATUS_UPDATABLE ->
                                    IconButton(onClick = { MapManager.startUpdate(c.id) }) { Icon(Icons.Filled.Update, null) }
                                CountryItem.STATUS_DONE ->
                                    IconButton(onClick = { MapManager.nativeDelete(c.id); tick++ }) { Icon(Icons.Filled.Delete, null) }
                                else ->
                                    IconButton(onClick = { MapManager.startDownload(c.id) }) {
                                        Icon(if (c.childCount > 0 && c.status == CountryItem.STATUS_PARTLY) Icons.Filled.CheckCircle else Icons.Filled.CloudDownload, null)
                                    }
                            }
                        },
                        modifier = Modifier.clickable(enabled = tab == 0 && c.childCount > 0) { path.add(c.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
