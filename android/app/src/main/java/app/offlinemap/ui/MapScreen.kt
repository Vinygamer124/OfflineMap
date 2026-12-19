package app.offlinemap.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.LocationDisabled
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.offlinemap.MapViewModel
import app.offlinemap.OfflineMapApp
import app.offlinemap.Phase
import app.offlinemap.R
import app.organicmaps.sdk.Framework
import app.organicmaps.sdk.Map
import app.organicmaps.sdk.MapController
import app.organicmaps.sdk.MapRenderingListener
import app.organicmaps.sdk.MapView
import app.organicmaps.sdk.location.LocationState
import app.organicmaps.sdk.maplayer.subway.SubwayManager
import app.organicmaps.sdk.util.Config
import kotlinx.coroutines.launch

@Composable
fun MapScreen(vm: MapViewModel, requestLocation: () -> Unit, onNavigate: (Screen) -> Unit) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val route by vm.route.collectAsState()

    // Keep the screen awake while navigating (or when the user asks for it).
    val view = LocalView.current
    DisposableEffect(route.phase, Config.isKeepScreenOnEnabled()) {
        view.keepScreenOn = route.phase == Phase.Navigating || Config.isKeepScreenOnEnabled()
        onDispose { view.keepScreenOn = false }
    }

    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = drawer.isOpen,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                )
                DrawerItem(Icons.Filled.CloudDownload, R.string.om_downloads) {
                    scope.launch { drawer.close() }; onNavigate(Screen.Downloads)
                }
                DrawerItem(Icons.Filled.Bookmarks, R.string.om_bookmarks) {
                    scope.launch { drawer.close() }; onNavigate(Screen.Bookmarks)
                }
                DrawerItem(Icons.Filled.Settings, R.string.om_settings) {
                    scope.launch { drawer.close() }; onNavigate(Screen.Settings)
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize()) {
            MapSurface(vm)
            MapOverlay(vm, requestLocation, openMenu = { scope.launch { drawer.open() } })
        }
    }
}

@Composable
private fun DrawerItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int, onClick: () -> Unit) {
    NavigationDrawerItem(
        icon = { Icon(icon, null) },
        label = { Text(stringResource(label)) },
        selected = false,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

@Composable
private fun MapSurface(vm: MapViewModel) {
    val ctx = LocalContext.current
    val lifecycle = (ctx as ComponentActivity).lifecycle
    val holder = remember { arrayOfNulls<MapController>(1) }
    val app = ctx.applicationContext as OfflineMapApp
    val topPx = with(LocalDensity.current) { (WindowInsets.statusBars.getTop(this) + 76.dp.roundToPx()) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c: Context ->
            val mapView = MapView(c)
            val controller = MapController(
                mapView,
                app.organicMaps.locationHelper,
                object : MapRenderingListener {
                    override fun onRenderingInitializationFinished() { vm.onRenderingReady() }
                },
                null,
                false,
            )
            holder[0] = controller
            lifecycle.addObserver(controller)
            mapView
        },
    )
    LaunchedEffect(topPx) { holder[0]?.updateCompassOffset(0, topPx) }
}

@Composable
private fun MapOverlay(vm: MapViewModel, requestLocation: () -> Unit, openMenu: () -> Unit) {
    val search by vm.search.collectAsState()
    val place by vm.place.collectAsState()
    val route by vm.route.collectAsState()
    val mode by vm.locationMode.collectAsState()
    val ctx = LocalContext.current
    val navigating = route.phase == Phase.Navigating

    Box(Modifier.fillMaxSize()) {
        // ---- search bar (hidden while navigating)
        if (!navigating) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                SearchBar(
                    query = search.query,
                    active = search.active,
                    onMenu = openMenu,
                    onFocus = vm::openSearch,
                    onChange = vm::onQueryChanged,
                    onClose = vm::closeSearch,
                    modifier = Modifier.padding(12.dp),
                )
                if (search.active) SearchResults(vm)
            }
        }

        // ---- right-side map controls
        if (!search.active && !navigating) {
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (Config.showZoomButtons()) {
                    SmallFloatingActionButton(onClick = { Map.zoomIn() }) { Icon(Icons.Filled.Add, null) }
                    SmallFloatingActionButton(onClick = { Map.zoomOut() }) { Icon(Icons.Filled.Remove, null) }
                }
                LayersButton()
            }
        }

        // ---- my-location button
        val bottomPad = if (place != null || route.phase != Phase.None) 260.dp else 24.dp
        if (!search.active && !navigating) {
            FloatingActionButton(
                onClick = { if (!vm.onLocationButton()) requestLocation() },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottomPad)
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                val icon = when (mode) {
                    LocationState.NOT_FOLLOW_NO_POSITION -> Icons.Outlined.LocationDisabled
                    LocationState.NOT_FOLLOW, LocationState.PENDING_POSITION -> Icons.Filled.MyLocation
                    else -> Icons.Filled.NearMe
                }
                Icon(icon, stringResource(R.string.om_my_location))
            }
        }

        // ---- bottom sheets
        Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars)) {
            AnimatedVisibility(
                visible = place != null && route.phase == Phase.None && !search.active,
                enter = slideInVertically { it }, exit = slideOutVertically { it },
            ) { place?.let { PlaceSheet(it, vm) } }
        }
        if (route.phase != Phase.None) RoutePanels(vm, route)
    }
}

@Composable
private fun SearchBar(
    query: String, active: Boolean,
    onMenu: () -> Unit, onFocus: () -> Unit, onChange: (String) -> Unit, onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = if (active) onClose else onMenu) {
                Icon(if (active) Icons.Filled.Clear else Icons.Filled.Menu, stringResource(R.string.om_menu))
            }
            TextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.om_search_hint)) },
                modifier = Modifier.weight(1f).clickable(onClick = onFocus),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            Icon(Icons.Filled.Search, null, Modifier.padding(end = 16.dp))
        }
    }
}

@Composable
private fun SearchResults(vm: MapViewModel) {
    val s by vm.search.collectAsState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column {
            if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (s.query.isBlank()) {
                QuickCategories(vm)
            } else if (!s.loading && s.results.isEmpty()) {
                Text(
                    stringResource(R.string.om_no_results),
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(s.results, key = { i, r -> "$i:${r.name}:${r.lat}:${r.lon}" }) { i, r ->
                    ListItem(
                        headlineContent = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            val d = r.description
                            val line = listOfNotNull(
                                d?.localizedFeatureType?.takeIf { it.isNotBlank() },
                                d?.region?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (line.isNotEmpty()) Text(line, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            val dist = r.description?.distance
                            if (dist != null && dist.isValid) Text(dist.toString(LocalContext.current))
                        },
                        modifier = Modifier.clickable { vm.onResultClicked(i, r) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun QuickCategories(vm: MapViewModel) {
    val items = listOf(
        "Cafe" to "cafe", "Restaurant" to "restaurant", "Fuel" to "fuel", "ATM" to "atm",
        "Pharmacy" to "pharmacy", "Hospital" to "hospital", "Hotel" to "hotel", "Parking" to "parking",
    )
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (label, q) ->
            androidx.compose.material3.AssistChip(onClick = { vm.searchNow(q) }, label = { Text(label) })
        }
    }
}

@Composable
private fun LayersButton() {
    var expanded by remember { mutableStateOf(false) }
    var subway by remember { mutableStateOf(SubwayManager.isEnabled()) }
    var iso by remember { mutableStateOf(Framework.nativeIsIsolinesLayerEnabled()) }
    var outdoors by remember { mutableStateOf(Framework.nativeIsOutdoorsLayerEnabled()) }
    Box {
        SmallFloatingActionButton(onClick = { expanded = true }) { Icon(Icons.Filled.Layers, stringResource(R.string.om_layers)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.om_layer_subway) + if (subway) "  ✓" else "") },
                onClick = {
                    subway = subway.not()
                    SubwayManager.setEnabled(subway)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.om_layer_isolines) + if (iso) "  ✓" else "") },
                onClick = {
                    iso = iso.not()
                    Framework.nativeSetIsolinesLayerEnabled(iso)
                },
            )
            DropdownMenuItem(
                text = { Text("Outdoors" + if (outdoors) "  ✓" else "") },
                onClick = {
                    outdoors = outdoors.not()
                    Framework.nativeSetOutdoorsLayerEnabled(outdoors)
                },
            )
        }
    }
}
