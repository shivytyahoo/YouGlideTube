package io.github.shivytyahoo.glidetube.player

internal object MusicQueuePlanner {
    const val INDEX_UNSET = -1

    fun currentQueueIndex(
        queueIds: List<String>,
        playerIndex: Int,
        currentTrackId: String?,
    ): Int {
        if (playerIndex in queueIds.indices && queueIds[playerIndex] == currentTrackId) {
            return playerIndex
        }

        if (currentTrackId == null) return INDEX_UNSET

        return queueIds.indexOf(currentTrackId)
    }

    fun playNextInsertionIndex(
        queueIds: List<String>,
        playerIndex: Int,
        currentTrackId: String?,
    ): Int {
        val currentIndex = currentQueueIndex(queueIds, playerIndex, currentTrackId)
        return if (currentIndex == INDEX_UNSET) {
            queueIds.size
        } else {
            (currentIndex + 1).coerceIn(0, queueIds.size)
        }
    }

    /**
     * Where a manual Next lands: the following track, wrapping to the head only under
     * repeat-all. [INDEX_UNSET] at the queue end otherwise — the caller then asks the
     * radio to extend instead of doing nothing.
     */
    fun nextIndex(
        queueSize: Int,
        currentIndex: Int,
        repeatAll: Boolean,
    ): Int =
        when {
            queueSize <= 0 || currentIndex !in 0 until queueSize -> INDEX_UNSET
            currentIndex < queueSize - 1 -> currentIndex + 1
            repeatAll -> 0
            else -> INDEX_UNSET
        }

    /** Where a manual Previous lands: the prior track, wrapping to the tail under repeat-all. */
    fun previousIndex(
        queueSize: Int,
        currentIndex: Int,
        repeatAll: Boolean,
    ): Int =
        when {
            queueSize <= 0 || currentIndex !in 0 until queueSize -> INDEX_UNSET
            currentIndex > 0 -> currentIndex - 1
            repeatAll -> queueSize - 1
            else -> INDEX_UNSET
        }

    fun shouldForcePendingPlayNext(
        isAutomaticTransition: Boolean,
        pendingMediaId: String?,
        pendingPlayerIndex: Int,
        actualMediaId: String?,
        actualPlayerIndex: Int,
    ): Boolean {
        val pendingIndexMissed = pendingPlayerIndex != INDEX_UNSET && pendingPlayerIndex != actualPlayerIndex
        return isAutomaticTransition &&
            pendingMediaId != null &&
            actualMediaId != null &&
            (actualMediaId != pendingMediaId || pendingIndexMissed)
    }
}
