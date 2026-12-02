package io.github.shivytyahoo.glidetube.player.stream

import io.github.shivytyahoo.glidetube.utils.cipher.CipherDeobfuscator
import io.github.shivytyahoo.glidetube.utils.cipher.PlayerJsFetcher
import io.github.shivytyahoo.glidetube.utils.potoken.VisitorIdentityStore
import io.github.shivytyahoo.glidetube.utils.potoken.WebPoTokenSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Re-attesting alone cannot lift a verdict the stream servers already reached about this visitor,
 * so the identity itself is discarded, along with the client demotions graded against it: the
 * supported form of the "clear app data" workaround for walled playback.
 *
 * The stored identity is forgotten too: dropping only the in-memory one would let the next
 * launch restore the same flagged visitor from disk, so a reset that is followed by a restart
 * would silently un-heal itself.
 */
class ResetYouTubeSession
    @Inject
    constructor(
        private val identityStore: VisitorIdentityStore,
    ) {
        suspend operator fun invoke() {
            WebPoTokenSession.resetIdentity()
            identityStore.save(null)
            ClientGateTracker.clear()
            CipherDeobfuscator.invalidateSignatureTimestamp()
            withContext(Dispatchers.IO) { PlayerJsFetcher.invalidateCache() }
        }
    }
