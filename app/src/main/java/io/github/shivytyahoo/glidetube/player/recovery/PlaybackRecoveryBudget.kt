package io.github.shivytyahoo.glidetube.player.recovery

/**
 * One rung of the self-heal ladder for a video that stops without an error worth acting on:
 * a prolonged stall, a frozen READY state, an IDLE player with nothing loaded, a load that
 * produced no media. Each wedge climbs one rung instead of repeating the step that already
 * failed, so a wedged singleton player is rebuilt in place long before the viewer would have
 * to restart the app to play anything again.
 */
internal enum class RecoveryStep {
    /** Reload the streams already resolved for this video, at the same position and height. */
    SAME_URL_RELOAD,

    /** Throw the resolved streams away and extract fresh ones for this video. */
    REEXTRACT,

    /** Release the player instance and build a new one around the same video and surface. */
    REBUILD_PLAYER,

    /** Every rung was tried without sustained playback in between; wait for the viewer. */
    EXHAUSTED,
}

/**
 * Bounds how much self-healing one video gets before the viewer is asked to retry. The budget
 * belongs to one video: a new video, an explicit play or retry, and sustained smooth playback
 * all start it over, so one bad video can never spend the recovery of the videos after it.
 * Main-thread confined, like the manager that owns it.
 */
internal class PlaybackRecoveryBudget(
    private val sameUrlReloadLimit: Int = SAME_URL_RELOAD_LIMIT,
) {
    private var stepsTaken = 0

    /** How many recovery steps this video has spent since the last reset. */
    val spentSteps: Int
        get() = stepsTaken

    /** True once every rung is spent and the next step would be [RecoveryStep.EXHAUSTED]. */
    val isExhausted: Boolean
        get() = stepsTaken > sameUrlReloadLimit + 3

    fun nextStep(): RecoveryStep {
        val step =
            when {
                stepsTaken < sameUrlReloadLimit -> RecoveryStep.SAME_URL_RELOAD
                stepsTaken == sameUrlReloadLimit -> RecoveryStep.REEXTRACT
                stepsTaken == sameUrlReloadLimit + 1 -> RecoveryStep.REBUILD_PLAYER
                stepsTaken == sameUrlReloadLimit + 2 -> RecoveryStep.REEXTRACT
                stepsTaken == sameUrlReloadLimit + 3 -> RecoveryStep.REBUILD_PLAYER
                else -> RecoveryStep.EXHAUSTED
            }
        if (step != RecoveryStep.EXHAUSTED) stepsTaken++
        return step
    }

    fun reset() {
        stepsTaken = 0
    }

    companion object {
        // The same bound the TV prolonged-stall reload always had; the ladder only adds the
        // stronger rungs after it instead of going silent.
        const val SAME_URL_RELOAD_LIMIT = 3
    }
}

/**
 * Tells a pending reload apart from the selection that replaced it. A reload captures the
 * generation it was scheduled under and acts only while that generation is still current, so
 * a reload queued for one video can never stop or clear the video chosen after it.
 * Main-thread confined, like the manager that owns it.
 */
internal class ReloadGeneration {
    private var generation = 0

    /** Starts a new generation and returns it for the work scheduled under it. */
    fun next(): Int = ++generation

    /** Invalidates every generation handed out so far without scheduling new work. */
    fun invalidate() {
        generation++
    }

    fun isCurrent(candidate: Int): Boolean = candidate == generation
}
