package io.github.shivytyahoo.glidetube.data.playlist

/**
 * The single move a drag made: the video that moved, and the video it now sits
 * before (null when it moved to the end). Null when the order did not change or
 * the two lists do not hold the same videos.
 */
fun playlistMove(
    before: List<String>,
    after: List<String>,
): Pair<String, String?>? {
    if (before == after || before.size != after.size || before.toSet() != after.toSet()) return null
    if (before.distinct().size != before.size) return null
    // A drag moves one item; the moved item is the one whose removal makes the
    // two orders agree. Prefer the candidate that also lands where the drag put it.
    for (moved in after) {
        if (before.filterNot { it == moved } == after.filterNot { it == moved }) {
            val index = after.indexOf(moved)
            return moved to after.getOrNull(index + 1)
        }
    }
    return null
}
