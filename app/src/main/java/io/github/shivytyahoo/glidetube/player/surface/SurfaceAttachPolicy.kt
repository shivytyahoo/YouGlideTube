package io.github.shivytyahoo.glidetube.player.surface

/**
 * Who owns the player's video surface, decided by identity. The previous holder and surface
 * must be compared before either is overwritten: comparing a holder against itself after
 * storing it made the dedup check a tautology, so a later attach could skip setVideoSurface
 * while the codec was still bound to a surface that had been destroyed or cleared by a stale
 * PlayerView disposal — a black or frozen picture with audio playing on.
 */
internal object SurfaceAttachPolicy {
    enum class Decision {
        /** Bind this surface to the player now. */
        ATTACH,

        /** This exact surface is already bound to this exact player; binding again is noise. */
        SKIP_ALREADY_ATTACHED,

        /** A null holder never takes ownership away from a holder already held. */
        IGNORE_NULL_HOLDER,

        /** The holder has no valid surface yet; its callback will attach when it does. */
        WAIT_FOR_VALID_SURFACE,
    }

    fun decide(
        hasNewHolder: Boolean,
        newSurfaceValid: Boolean,
        sameHolder: Boolean,
        sameSurface: Boolean,
        samePlayer: Boolean,
        wasSurfaceReady: Boolean,
        forceAttach: Boolean,
    ): Decision =
        when {
            !hasNewHolder -> Decision.IGNORE_NULL_HOLDER
            !newSurfaceValid -> Decision.WAIT_FOR_VALID_SURFACE
            !forceAttach && sameHolder && sameSurface && samePlayer && wasSurfaceReady -> Decision.SKIP_ALREADY_ATTACHED
            else -> Decision.ATTACH
        }

    /**
     * Whether a detach may clear the player's surface. Only the holder that currently owns
     * the surface may detach it; a stale holder disposing after a newer surface attached
     * must leave the codec bound to the newer surface. A null holder is the explicit
     * clear-everything call and always detaches.
     */
    fun mayDetach(
        hasHolder: Boolean,
        isCurrentHolder: Boolean,
    ): Boolean = !hasHolder || isCurrentHolder
}
