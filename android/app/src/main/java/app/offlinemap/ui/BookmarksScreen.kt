package app.offlinemap.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.offlinemap.R
import app.organicmaps.sdk.bookmarks.data.BookmarkManager

private data class Row(val id: Long, val name: String, val category: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(onBack: () -> Unit, onShown: () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    val rows = remember(version) {
        val bm = BookmarkManager.INSTANCE
        buildList {
            for (cat in bm.categories) {
                for (i in 0 until cat.bookmarksCount) {
                    val id = bm.getBookmarkIdByPosition(cat.id, i)
                    val info = bm.getBookmarkInfo(id) ?: continue
                    add(Row(id, info.name.orEmpty(), cat.name))
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.om_bookmarks)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.om_back)) }
                },
            )
        },
    ) { pad ->
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.om_empty_bookmarks),
                modifier = Modifier.padding(pad).padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(pad)) {
                items(rows.size) { i ->
                    val r = rows[i]
                    ListItem(
                        leadingContent = { Icon(Icons.Filled.Place, null) },
                        headlineContent = { Text(r.name.ifBlank { "—" }) },
                        supportingContent = { Text(r.category) },
                        trailingContent = {
                            IconButton(onClick = { BookmarkManager.INSTANCE.deleteBookmark(r.id); version++ }) {
                                Icon(Icons.Filled.Delete, null)
                            }
                        },
                        modifier = Modifier.clickable {
                            BookmarkManager.INSTANCE.showBookmarkOnMap(r.id)
                            onShown()
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
