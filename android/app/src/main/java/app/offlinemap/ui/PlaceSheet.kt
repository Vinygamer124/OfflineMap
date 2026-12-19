package app.offlinemap.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.offlinemap.MapViewModel
import app.offlinemap.R
import app.organicmaps.sdk.bookmarks.data.MapObject

@Composable
fun PlaceSheet(place: MapObject, vm: MapViewModel) {
    val saved by vm.savedPlace.collectAsState()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge.copy(bottomStart = androidx.compose.foundation.shape.ZeroCornerSize, bottomEnd = androidx.compose.foundation.shape.ZeroCornerSize),
        tonalElevation = 3.dp,
        shadowElevation = 12.dp,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(place.title.ifBlank { place.subtitle }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (place.title.isNotBlank() && place.subtitle.isNotBlank()) {
                        Text(place.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = vm::closePlace) { Icon(Icons.Filled.Close, stringResource(R.string.om_close)) }
            }
            if (place.address.isNotBlank()) {
                Text(place.address, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "%.5f, %.5f".format(place.lat, place.lon),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline,
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.routeTo(place) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Directions, null)
                    Text(stringResource(R.string.om_route), Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = vm::savePlace, enabled = !saved, modifier = Modifier.weight(1f)) {
                    Icon(if (saved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd, null)
                    Text(stringResource(if (saved) R.string.om_saved else R.string.om_save), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
