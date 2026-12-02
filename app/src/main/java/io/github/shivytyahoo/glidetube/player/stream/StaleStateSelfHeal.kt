package io.github.shivytyahoo.glidetube.player.stream

import android.util.Log
import io.github.shivytyahoo.glidetube.BuildConfig
import io.github.shivytyahoo.glidetube.data.local.LocalDataManager
import io.github.shivytyahoo.glidetube.utils.cipher.CipherDeobfuscator
import io.github.shivytyahoo.glidetube.utils.cipher.PlayerJsFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val TAG = "StaleStateSelfHeal"

/**
 * Whether an update heal is due: the installed version is newer than the last one the app ran
 * under, and this version has not been healed yet. A first install has nothing stale to heal,
 * and a downgrade is not an update.
 */
internal fun shouldHealOnUpdate(
    seenVersionCode: Int?,
    healedVersionCode: Int?,
    currentVersionCode: Int,
): Boolean =
    seenVersionCode != null &&
        seenVersionCode < currentVersionCode &&
        healedVersionCode != currentVersionCode

/**
 * Clears the playback state graded against the visitor that was just rotated away, so the fresh
 * visitor is tried on the fast clients at once instead of waiting out their demotions. Called
 * from the wall re-roll paths in [io.github.shivytyahoo.glidetube.utils.potoken.WebPoTokenSession]
 * right after a successful rotation — the rotation itself is already bounded by the re-roll
 * budget and the once-per-generation guard, so this clear inherits that rate limit and never
 * runs on its own. Only visitor-graded state is cleared: the network-graded ANDROID_VR gate
 * survives, and nothing here touches sign-in, settings, downloads, history or subscriptions.
 */
internal suspend fun clearCachesAfterVisitorReroll() {
    ClientGateTracker.clearVisitorWalled()
    CipherDeobfuscator.invalidateSignatureTimestamp()
    withContext(Dispatchers.IO) { PlayerJsFetcher.invalidateCache() }
    Log.d(TAG, "Cleared visitor-graded playback state after a wall re-roll")
}

/**
 * Heals the stale playback state an update carries over, without asking the user to reinstall:
 * a visitor flagged before the update stays flagged after it, and the caches graded against it
 * keep every video on the slow fallback path. A fresh install is fast again only because it
 * starts with a new visitor and empty caches, so the heal does the same on the first launch
 * after an update — refresh the session and drop the stale state — and records the version it
 * healed for, so it runs once per update and never on an ordinary launch.
 */
class StaleStateSelfHeal
    @Inject
    constructor(
        private val dataManager: LocalDataManager,
        private val resetSession: ResetYouTubeSession,
    ) {
        /**
         * Heals once per app update. Returns true when the heal ran. Throws only when the
         * version read or the reset itself fails, in which case nothing is recorded and the
         * next launch retries.
         */
        suspend fun healOnUpdateIfNeeded(): Boolean {
            val current = BuildConfig.VERSION_CODE
            val seen = dataManager.lastSeenVersionCode.first()
            val healedFor = dataManager.lastSelfHealVersionCode.first()
            if (!shouldHealOnUpdate(seen, healedFor, current)) return false
            resetSession()
            dataManager.setLastSelfHealVersionCode(current)
            Log.i(TAG, "Self-heal after update to $current: refreshed the YouTube session and cleared stale playback state")
            return true
        }
    }
