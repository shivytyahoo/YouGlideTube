package io.github.shivytyahoo.glidetube.player.surface

import android.content.Context
import android.os.Build
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.PlaceholderSurface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Owns the one video surface bound to the player. Ownership is by identity: the holder and
 * surface currently bound are remembered, an attach only skips setVideoSurface when that exact
 * surface is already bound to that exact player, and only the owning holder may detach. A
 * stale surface disposing after a newer one attached therefore cannot clear the codec's
 * surface from under the picture that replaced it.
 */
@UnstableApi
class SurfaceManager {
    companion object {
        private const val TAG = "SurfaceManager"
    }

    private var surfaceHolder: SurfaceHolder? = null
    private var attachedSurface: Surface? = null
    private var attachedPlayer: ExoPlayer? = null
    private var placeholderSurface: PlaceholderSurface? = null

    var isSurfaceReady: Boolean = false
        private set

    private val surfaceReadyFlow = MutableStateFlow(false)

    /** The holder that currently owns the player's surface, if any. */
    fun getSurfaceHolder(): SurfaceHolder? = surfaceHolder

    /** True when [holder] is the holder that currently owns the player's surface. */
    fun ownsHolder(holder: SurfaceHolder?): Boolean = holder != null && holder === surfaceHolder

    /**
     * Attach a video surface to the player.
     *
     * @param forceAttach When true, always calls setVideoSurface even if the surface appears
     *   unchanged. Must be true for [SurfaceHolder.Callback.surfaceCreated] calls, because
     *   Android may reuse the same SurfaceHolder/Surface Java object while replacing the
     *   underlying native buffer queue — the dedup check cannot detect this and would
     *   incorrectly skip the call, leaving the codec bound to an obsolete surface.
     *   Set to false (default) only for the fallback in AndroidView.update, where the purpose
     *   is purely to handle a missed initial callback.
     */
    fun attachVideoSurface(
        holder: SurfaceHolder?,
        player: ExoPlayer?,
        forceAttach: Boolean = false,
    ): Boolean {
        val surface = holder?.let { runCatching { it.surface }.getOrNull() }
        val decision =
            SurfaceAttachPolicy.decide(
                hasNewHolder = holder != null,
                newSurfaceValid = surface?.isValid == true,
                sameHolder = holder != null && holder === surfaceHolder,
                sameSurface = surface != null && surface === attachedSurface,
                samePlayer = player != null && player === attachedPlayer,
                wasSurfaceReady = isSurfaceReady,
                forceAttach = forceAttach,
            )
        return when (decision) {
            SurfaceAttachPolicy.Decision.IGNORE_NULL_HOLDER -> {
                Log.w(TAG, "attachVideoSurface called with null holder; keeping the current holder")
                false
            }

            SurfaceAttachPolicy.Decision.WAIT_FOR_VALID_SURFACE -> {
                // Remember the holder so its callback and a later reattach can find it, but
                // only when nothing valid is bound: an invalid newcomer must not take
                // ownership away from the surface still showing the picture.
                if (attachedSurface?.isValid != true) surfaceHolder = holder
                Log.w(TAG, "Surface holder not yet valid; awaiting callback")
                false
            }

            SurfaceAttachPolicy.Decision.SKIP_ALREADY_ATTACHED -> {
                Log.d(TAG, "Surface already attached and ready — skipping redundant setVideoSurface (update fallback)")
                releasePlaceholder()
                true
            }

            SurfaceAttachPolicy.Decision.ATTACH -> {
                if (player == null || surface == null) {
                    // Stored so the surface binds as soon as a player exists; nothing is
                    // marked attached until setVideoSurface has actually run.
                    surfaceHolder = holder
                    Log.d(TAG, "Player not initialized yet; surface will be attached later")
                    return false
                }
                runCatching {
                    Log.d(TAG, "Attempting to attach surface ${surface.hashCode()} to player (forceAttach=$forceAttach)")
                    player.setVideoSurface(surface)
                    surfaceHolder = holder
                    attachedSurface = surface
                    attachedPlayer = player
                    // The codec may still be drawing into the placeholder until
                    // setVideoSurface returns; releasing it earlier abandons its buffer
                    // queue and kills the codec.
                    releasePlaceholder()
                    Log.d(TAG, "Surface attached to player")
                    setSurfaceReady(true)
                    true
                }.getOrElse { error ->
                    Log.e(TAG, "Failed to bind surface to player", error)
                    false
                }
            }
        }
    }

    /**
     * Detach the video surface from the player. Returns true only when this call actually
     * detached: a stale holder disposing after a newer surface attached is ignored, and the
     * caller must not clear first-frame or watchdog state for a surface it no longer owns.
     */
    fun detachVideoSurface(
        holder: SurfaceHolder?,
        player: ExoPlayer?,
        context: Context?,
    ): Boolean {
        if (!SurfaceAttachPolicy.mayDetach(hasHolder = holder != null, isCurrentHolder = ownsHolder(holder))) {
            Log.d(TAG, "detachVideoSurface ignored: holder mismatch (stale surface)")
            return false
        }

        Log.d(TAG, "detachVideoSurface called")
        surfaceHolder = null
        attachedSurface = null
        attachedPlayer = null

        try {
            if (player != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (context != null) {
                    // Try to reuse the placeholder surface if valid
                    var stalePlaceholder: PlaceholderSurface? = null
                    if (placeholderSurface == null || placeholderSurface?.isValid == false) {
                        try {
                            stalePlaceholder = placeholderSurface
                            placeholderSurface = PlaceholderSurface.newInstance(context, false)
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to create placeholder surface", e)
                        }
                    }

                    placeholderSurface?.let {
                        player.setVideoSurface(it)
                        Log.d(TAG, "Attached placeholder surface (surface detached temporarily)")
                    } ?: run {
                        player.clearVideoSurface()
                    }
                    stalePlaceholder?.let { runCatching { it.release() } }
                } else {
                    player.clearVideoSurface()
                }
            } else {
                player?.clearVideoSurface()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to attach placeholder surface", e)
        }

        setSurfaceReady(false)
        return true
    }

    /**
     * Reattach surface to player if holder is still valid.
     * Used after player initialization or recreation. Always binds, even when the same
     * surface was bound to the previous player instance: a rebuilt player starts with no
     * surface at all, and skipping the bind leaves it decoding into nothing.
     */
    fun reattachSurfaceIfValid(player: ExoPlayer?): Boolean {
        val holder = surfaceHolder ?: return false
        return attachVideoSurface(holder, player, forceAttach = true)
    }

    /**
     * The player instance is being replaced. The holder is kept so the same surface can bind
     * to the new player, but nothing is attached until that bind runs.
     */
    fun onPlayerReplaced(oldPlayer: ExoPlayer?) {
        if (attachedPlayer === oldPlayer) {
            attachedSurface = null
            attachedPlayer = null
        }
        releasePlaceholder()
        setSurfaceReady(false)
    }

    private fun releasePlaceholder() {
        placeholderSurface?.let { placeholder ->
            runCatching { placeholder.release() }
            placeholderSurface = null
        }
    }

    /**
     * Set surface readiness state.
     */
    fun setSurfaceReady(ready: Boolean) {
        isSurfaceReady = ready
        surfaceReadyFlow.value = ready
        Log.d(TAG, "Surface ready: $ready")
    }

    /**
     * Suspend function that waits for a real surface to be attached.
     * Returns true if surface became ready within timeout.
     */
    suspend fun awaitSurfaceReady(timeoutMillis: Long = 1000): Boolean {
        if (surfaceHolder == null) {
            Log.d(TAG, "No SurfaceHolder (TextureView mode) — surface assumed ready")
            isSurfaceReady = true
            surfaceReadyFlow.value = true
            return true
        }

        // Check if surfaceHolder is valid
        if (surfaceHolder != null) {
            val validSurface = runCatching { surfaceHolder?.surface?.isValid == true }.getOrDefault(false)
            if (validSurface) {
                Log.d(TAG, "Surface already ready, proceeding immediately")
                surfaceReadyFlow.value = true
                return true
            } else {
                Log.d(TAG, "Surface holder exists but surface invalid - waiting for callback")
            }
        }

        Log.d(TAG, "Waiting for surface to be ready (timeout: ${timeoutMillis}ms)...")

        val result =
            withTimeoutOrNull(timeoutMillis) {
                surfaceReadyFlow.first { it }
                true
            }

        return if (result == true) {
            Log.d(TAG, "Surface became ready!")
            true
        } else {
            Log.w(TAG, "Timeout waiting for surface after ${timeoutMillis}ms")
            val nowValid = runCatching { surfaceHolder?.surface?.isValid == true }.getOrDefault(false)
            if (nowValid) {
                Log.d(TAG, "Surface valid now despite timeout - proceeding")
                surfaceReadyFlow.value = true
                return true
            }
            false
        }
    }

    /**
     * Check if the current surface is valid and ready for rendering.
     */
    fun isSurfaceValid(): Boolean = runCatching { surfaceHolder?.surface?.isValid == true }.getOrDefault(false)

    /**
     * Release all surface resources.
     */
    fun release(player: ExoPlayer?) {
        try {
            player?.clearVideoSurface()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear surface during release", e)
        }

        releasePlaceholder()

        isSurfaceReady = false
        surfaceReadyFlow.value = false
        surfaceHolder = null
        attachedSurface = null
        attachedPlayer = null
    }
}
