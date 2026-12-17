package io.github.shivytyahoo.glidetube.utils

/**
 * Foreground memory-pressure shedding for retained UI state.
 *
 * The application trim/low-memory callbacks used to clear only the image cache and the
 * process-lifetime Home feed copy, while activity-scoped ViewModels kept chip results,
 * seen-id sets and queues for the whole session — exactly the state a 2 GB TV needs back
 * while it is still in the foreground. Owners register a shed action under a stable id
 * (re-registering replaces it, so a recreated ViewModel never stacks actions) and
 * unregister when cleared. A shed action must only drop re-fetchable retained state:
 * never the visible list, the playing video or a paused position. `critical` asks for
 * the deeper cut; a plain trim keeps the visible surface's own window.
 */
object MemoryPressureShed {
    private val actions = LinkedHashMap<String, (Boolean) -> Unit>()

    @Synchronized
    fun register(
        id: String,
        action: (critical: Boolean) -> Unit,
    ) {
        actions[id] = action
    }

    @Synchronized
    fun unregister(id: String) {
        actions.remove(id)
    }

    fun shedAll(critical: Boolean) {
        val snapshot = synchronized(this) { actions.values.toList() }
        snapshot.forEach { action -> runCatching { action(critical) } }
    }
}
