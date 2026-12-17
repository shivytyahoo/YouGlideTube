package io.github.shivytyahoo.glidetube.ui.screens.playlists

import io.github.shivytyahoo.glidetube.data.model.PlaylistInfo
import io.github.shivytyahoo.glidetube.data.playlist.PlaylistListOrder
import io.github.shivytyahoo.glidetube.data.playlist.sortedFor

/**
 * The playlists page in the viewer's chosen order. The account list is one list —
 * it carries no owned-versus-saved split — so there is no ownership filter to apply.
 */
internal fun orderedPlaylists(
    playlists: List<PlaylistInfo>,
    order: PlaylistListOrder,
): List<PlaylistInfo> = playlists.sortedFor(order)
