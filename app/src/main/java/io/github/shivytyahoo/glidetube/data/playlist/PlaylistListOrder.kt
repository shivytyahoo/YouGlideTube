package io.github.shivytyahoo.glidetube.data.playlist

import io.github.shivytyahoo.glidetube.data.model.PlaylistInfo
import java.text.Collator

/** How a list of playlists is ordered; [CUSTOM] follows the order the viewer dragged them into. */
enum class PlaylistListOrder(
    val storageValue: String,
) {
    NEWEST("newest"),
    OLDEST("oldest"),
    NAME("name"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PlaylistListOrder = entries.firstOrNull { it.storageValue == value } ?: NEWEST
    }
}

fun List<PlaylistInfo>.sortedFor(order: PlaylistListOrder): List<PlaylistInfo> =
    when (order) {
        PlaylistListOrder.NEWEST -> {
            sortedByDescending { it.createdAt }
        }

        PlaylistListOrder.OLDEST -> {
            // Account playlists carry no creation time; the account list itself is
            // newest-first, so oldest is that list reversed.
            if (none { it.createdAt > 0L }) asReversed() else sortedBy { it.createdAt }
        }

        PlaylistListOrder.NAME -> {
            val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
            sortedWith(compareBy(collator) { it.name })
        }

        PlaylistListOrder.CUSTOM -> {
            sortedWith(compareBy<PlaylistInfo> { it.position }.thenByDescending { it.createdAt })
        }
    }

/** Stamps each playlist with its place in the viewer's Custom arrangement; unlisted ones keep position 0. */
fun List<PlaylistInfo>.withCustomPositions(customOrder: List<String>): List<PlaylistInfo> {
    if (customOrder.isEmpty()) return this
    val positions = customOrder.withIndex().associate { (index, id) -> id to index + 1 }
    return map { playlist -> playlist.copy(position = positions[playlist.id] ?: 0) }
}
