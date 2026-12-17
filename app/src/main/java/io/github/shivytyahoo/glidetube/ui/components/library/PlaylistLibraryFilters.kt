package io.github.shivytyahoo.glidetube.ui.components.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.shivytyahoo.glidetube.R
import io.github.shivytyahoo.glidetube.data.playlist.PlaylistListOrder
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideFilterChip
import io.github.shivytyahoo.glidetube.ui.components.shared.GlideSortChip
import io.github.shivytyahoo.glidetube.ui.components.shared.MediaKind

private val FilterRowPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

@Composable
internal fun PlaylistLibraryFilterRow(
    selectedKind: MediaKind,
    onKindSelected: (MediaKind) -> Unit,
    selectedOrder: PlaylistListOrder,
    onOrderSelected: (PlaylistListOrder) -> Unit,
    showKinds: Boolean = true,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = FilterRowPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = if (showKinds) MediaKind.entries else emptyList(),
            key = { it.name },
        ) { kind ->
            GlideFilterChip(
                label = stringResource(kind.labelRes),
                selected = selectedKind == kind,
                onClick = { onKindSelected(kind) },
            )
        }

        item(key = "order") {
            GlideSortChip(
                options = PlaylistListOrder.entries,
                selected = selectedOrder,
                default = PlaylistListOrder.NEWEST,
                label = { it.label() },
                onSelected = onOrderSelected,
            )
        }
    }
}

@Composable
private fun PlaylistListOrder.label(): String =
    stringResource(
        when (this) {
            PlaylistListOrder.NEWEST -> R.string.playlists_sort_newest
            PlaylistListOrder.OLDEST -> R.string.playlists_sort_oldest
            PlaylistListOrder.NAME -> R.string.playlists_sort_name
            PlaylistListOrder.CUSTOM -> R.string.playlists_sort_custom
        },
    )
