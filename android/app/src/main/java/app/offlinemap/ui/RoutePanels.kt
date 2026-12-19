package app.offlinemap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.offlinemap.MapViewModel
import app.offlinemap.Phase
import app.offlinemap.R
import app.offlinemap.RouteUi
import app.organicmaps.sdk.Router
import app.organicmaps.sdk.routing.RoutingInfo

@Composable
fun RoutePanels(vm: MapViewModel, route: RouteUi) {
    if (route.phase == Phase.Navigating) NavigationPanels(vm, route) else PlanningPanel(vm, route)
}

private fun formatDuration(totalSeconds: Int): String {
    val m = (totalSeconds + 30) / 60
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

private val routers = listOf(
    Triple(Router.Vehicle, Icons.Filled.DirectionsCar, R.string.om_vehicle),
    Triple(Router.Pedestrian, Icons.Filled.DirectionsWalk, R.string.om_pedestrian),
    Triple(Router.Bicycle, Icons.Filled.DirectionsBike, R.string.om_bicycle),
    Triple(Router.Transit, Icons.Filled.DirectionsTransit, R.string.om_transit),
)

@Composable
private fun PlanningPanel(vm: MapViewModel, route: RouteUi) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge.copy(
                bottomStart = androidx.compose.foundation.shape.ZeroCornerSize,
                bottomEnd = androidx.compose.foundation.shape.ZeroCornerSize,
            ),
            tonalElevation = 3.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            route.start?.title?.ifBlank { null } ?: stringResource(R.string.om_my_location),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            route.end?.title?.ifBlank { null } ?: route.end?.subtitle.orEmpty(),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    IconButton(onClick = vm::swapRoutePoints) { Icon(Icons.Filled.SwapVert, null) }
                    IconButton(onClick = vm::cancelRoute) { Icon(Icons.Filled.Close, stringResource(R.string.om_close)) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    routers.forEach { (r, icon, label) ->
                        FilterChip(
                            selected = route.router == r,
                            onClick = { vm.setRouter(r) },
                            label = { Text(stringResource(label)) },
                            leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                        )
                    }
                }

                when (route.phase) {
                    Phase.Building -> LinearProgressIndicator(
                        progress = { route.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Phase.Built -> {
                        val info = route.info
                        if (info != null) {
                            Text(
                                "${formatDuration(info.totalTimeInSeconds)} · ${info.distToTarget.toString(ctx)}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (route.router != Router.Transit) {
                            Button(onClick = vm::startNavigation, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.om_start))
                            }
                        }
                    }
                    Phase.Error -> {
                        Text(stringResource(R.string.om_route_failed), color = MaterialTheme.colorScheme.error)
                        if (route.missingMaps.isNotEmpty()) {
                            Text(
                                stringResource(R.string.om_missing_maps, route.missingMaps.joinToString()),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Phase.Planning -> if (route.needStart) {
                        OutlinedButton(onClick = vm::pickStartOnMap, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.om_location_needed))
                        }
                    } else {
                        Text(stringResource(R.string.om_building_route), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun NavigationPanels(vm: MapViewModel, route: RouteUi) {
    val ctx = LocalContext.current
    val info: RoutingInfo? = route.info
    Box(Modifier.fillMaxSize()) {
        // Turn banner
        if (info != null) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars)
                    .padding(12.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shadowElevation = 8.dp,
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val res = info.carDirection?.turnRes ?: 0
                    if (res != 0) Image(painterResource(res), null, Modifier.size(48.dp))
                    Column {
                        Text(info.distToTurn.toString(ctx), style = MaterialTheme.typography.headlineMedium)
                        val street = info.nextStreet.orEmpty()
                        if (street.isNotBlank()) Text(street, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // Trip summary + stop
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge.copy(
                bottomStart = androidx.compose.foundation.shape.ZeroCornerSize,
                bottomEnd = androidx.compose.foundation.shape.ZeroCornerSize,
            ),
            tonalElevation = 3.dp, shadowElevation = 12.dp,
        ) {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    if (info != null) {
                        Text(formatDuration(info.totalTimeInSeconds), style = MaterialTheme.typography.titleLarge)
                        Text(info.distToTarget.toString(ctx), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(
                    onClick = vm::cancelRoute,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) { Text(stringResource(R.string.om_stop)) }
            }
        }
    }
}
