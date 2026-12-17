package io.github.shivytyahoo.glidetube.player.recovery

/**
 * What a reload of the current video can actually load, decided before anything is stopped or
 * cleared. A reload that stops first and only then discovers it has no stream to load leaves
 * the player IDLE with zero media items and nothing watching it — the video never plays again
 * until the app restarts. Deciding first means the player is only ever torn down for a target
 * that exists, and a video with no loadable target escalates to re-extraction instead.
 */
internal object ReloadTargetPolicy {
    enum class Target {
        /** The downloaded or device file this video is playing from. */
        LOCAL_FILE,

        /** The manually pinned stream, at its pinned height. A pin never steps down. */
        MANUAL_STREAM,

        /** The stream already resolved for this video. */
        CURRENT_STREAM,

        /** Another resolved stream, after the current one was marked failed. */
        WORKING_STREAM,

        /** No single stream, but a SABR session, a manifest, or a live source to rebuild from. */
        MANIFEST_OR_SESSION,

        /** Nothing loadable is held for this video; fresh streams must be extracted. */
        REEXTRACT,
    }

    fun decide(
        isManualMode: Boolean,
        hasLocalFile: Boolean,
        hasCurrentStream: Boolean,
        currentStreamFailed: Boolean,
        hasWorkingStream: Boolean,
        hasManifestOrSession: Boolean,
    ): Target =
        when {
            hasLocalFile -> Target.LOCAL_FILE

            // A manual pin reloads its own rung and keeps trying, even when that rung was
            // marked failed: only Auto may move to another height, so a pin with no stream
            // held re-extracts rather than quietly playing a different height.
            isManualMode && hasCurrentStream -> Target.MANUAL_STREAM

            // A pinned SABR or live rung lives in its session or manifest, not in a stream.
            isManualMode && hasManifestOrSession -> Target.MANIFEST_OR_SESSION

            isManualMode -> Target.REEXTRACT

            hasCurrentStream && !currentStreamFailed -> Target.CURRENT_STREAM

            hasWorkingStream -> Target.WORKING_STREAM

            hasManifestOrSession -> Target.MANIFEST_OR_SESSION

            hasCurrentStream -> Target.CURRENT_STREAM

            else -> Target.REEXTRACT
        }
}
