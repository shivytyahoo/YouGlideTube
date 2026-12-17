package io.github.shivytyahoo.glidetube.data.model

internal fun <T> Iterable<T>.distinctByNonBlankKey(keySelector: (T) -> String): List<T> {
    val seenKeys = HashSet<String>()
    return filter { item ->
        val key = keySelector(item)
        key.isNotBlank() && seenKeys.add(key)
    }
}

internal fun <T> Iterable<T>.mergeDistinctByNonBlankKey(
    incoming: Iterable<T>,
    keySelector: (T) -> String,
): List<T> = (this + incoming).distinctByNonBlankKey(keySelector)

internal fun <T> List<T>.distinctByNonBlankKeyOrSelf(keySelector: (T) -> String): List<T> {
    val distinctItems = distinctByNonBlankKey(keySelector)
    return if (distinctItems.size == size) this else distinctItems
}

/**
 * De-duplication across the pages of one paging source. Bounded: the oldest keys leave
 * past [maxKeys], so a source paged for hours does not retain every id it ever saw. The
 * cap sits well past any retained paging window, so a key still on screen is never the
 * one evicted and a duplicate cannot re-enter beside its original.
 */
internal class DistinctKeyTracker(
    private val maxKeys: Int = DEFAULT_MAX_KEYS,
) {
    private val seenKeys = LinkedHashSet<String>()

    fun <T> filter(
        items: Iterable<T>,
        keySelector: (T) -> String,
    ): List<T> =
        synchronized(seenKeys) {
            val kept =
                items.filter { item ->
                    val key = keySelector(item)
                    key.isNotBlank() && seenKeys.add(key)
                }
            while (seenKeys.size > maxKeys) {
                seenKeys.remove(seenKeys.first())
            }
            kept
        }

    private companion object {
        const val DEFAULT_MAX_KEYS = 1_000
    }
}
