package io.github.shivytyahoo.glidetube.player.stream

import io.github.shivytyahoo.glidetube.player.error.StreamDenialClassifier
import io.github.shivytyahoo.glidetube.player.error.StreamDenialKind
import io.github.shivytyahoo.glidetube.utils.potoken.WebPoTokenSession
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Remembers which InnerTube clients GVS is currently refusing, so the ladder stops restarting at
 * one: a 403 arrives on a URL that has already been discarded, so without this nothing survives the
 * re-extraction and every video plays for a minute and stalls.
 *
 * Keyed by `clientName`, which is what the failing URL's `c=` parameter reports. Entries lapse on a
 * timer rather than a connectivity callback, which would cost battery in every session to serve a
 * minority failure.
 */
open class ClientGateRegistry(
    private val ttlMs: Long,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onGated: (clientName: String) -> Unit = {},
) {
    private val gatedUntilMs = ConcurrentHashMap<String, Long>()
    private val refusalStrikes = ConcurrentHashMap<String, Int>()

    fun reportGated(clientName: String?) {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return
        gatedUntilMs[key] = clockMs() + ttlMs
        onGated(key)
    }

    /**
     * GVS took the client's PO Token and refused it. Demoted on the second strike, because one
     * refusal can be a cold attestation the next mint fixes and the first strike would drop the
     * only client whose token the app can mint at all.
     *
     * @return true when this strike demoted the client.
     */
    fun reportRefused(clientName: String?): Boolean {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return false
        val strikes = refusalStrikes.merge(key, 1, Int::plus) ?: 1
        if (strikes < REFUSALS_BEFORE_DEMOTION) return false
        refusalStrikes.remove(key)
        gatedUntilMs[key] = clockMs() + ttlMs
        return true
    }

    /** Records what a refused googlevideo [url] says about the client that minted it. */
    fun reportDenied(url: String?): StreamDenialKind {
        val kind = StreamDenialClassifier.classify(url, nowSeconds = clockMs() / 1000)
        val client = StreamDenialClassifier.clientOf(url)
        when (kind) {
            StreamDenialKind.ATTESTATION_GATED -> reportGated(client)
            StreamDenialKind.TOKEN_REJECTED -> reportRefused(client)
            StreamDenialKind.URL_EXPIRED, StreamDenialKind.UNKNOWN -> Unit
        }
        return kind
    }

    fun isGated(clientName: String?): Boolean {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return false
        val until = gatedUntilMs[key] ?: return false
        if (clockMs() >= until) {
            gatedUntilMs.remove(key, until)
            return false
        }
        return true
    }

    /**
     * When [clientName] was demoted, or null while it is not gated. A stream minted before this
     * moment belongs to the refusal that caused the demotion; one minted after it was chosen by
     * the ladder knowing about the gate (the demoted retry), so caches treat the two differently.
     */
    fun gatedAtMs(clientName: String?): Long? {
        val key = clientName?.takeIf { it.isNotBlank() }?.uppercase() ?: return null
        val until = gatedUntilMs[key] ?: return null
        if (clockMs() >= until) {
            gatedUntilMs.remove(key, until)
            return null
        }
        return until - ttlMs
    }

    /** The clients currently demoted, for diagnostics. Lapsed entries are dropped on the way out. */
    fun gatedClients(): Set<String> {
        val now = clockMs()
        gatedUntilMs.entries.removeAll { it.value <= now }
        return gatedUntilMs.keys.toSet()
    }

    fun clear() {
        gatedUntilMs.clear()
        refusalStrikes.clear()
    }

    /**
     * Drops the demotion and refusal strikes of [clientNames] only. A visitor rotation heals
     * through this: the gates were graded against the old visitor, so the fresh one starts
     * ungated — but a gate that is a property of the client on this network (ANDROID_VR) must
     * survive the rotation and lapse only on its TTL.
     */
    fun clearClients(clientNames: Set<String>) {
        clientNames.forEach { name ->
            val key = name.takeIf { it.isNotBlank() }?.uppercase() ?: return@forEach
            gatedUntilMs.remove(key)
            refusalStrikes.remove(key)
        }
    }

    private companion object {
        const val REFUSALS_BEFORE_DEMOTION = 2
    }
}

/**
 * The process-wide registry. Deliberately not persisted: a gate is a property of the client on
 * the current network, and a stale one written to disk would demote a working client for a user
 * who has since moved networks. A gate survives a visitor identity rotation and lapses only on
 * its 30-minute TTL.
 */
object ClientGateTracker : ClientGateRegistry(
    ttlMs = TimeUnit.MINUTES.toMillis(30),
    onGated = { client -> if (client in VISITOR_WALLED_CLIENTS) WebPoTokenSession.rerollAfterWall(client) },
) {
    /**
     * Drops the demotions of the visitor-walled clients after a visitor rotation, so the fresh
     * visitor is tried on the fast clients at once instead of waiting out the 30-minute TTL.
     * ANDROID_VR is deliberately not cleared: its gate is a property of the client on this
     * network, not of the visitor.
     */
    fun clearVisitorWalled() {
        clearClients(VISITOR_WALLED_CLIENTS)
    }
}

/**
 * The app clients GVS walls per visitor rather than per client (#921): a fresh visitor is served
 * on them again, so a gate on one of these replaces the identity as well as demoting the client.
 * IOS_PRODUCER is walled the same way as VISIONOS — an unattested iOS app client. ANDROID_VR is
 * deliberately absent: its attestation gate is a property of the client on this network (a new
 * visitor does not give it a PoToken), so gating it must not trigger a re-roll. Its gate survives
 * identity rotation and lapses only on its 30-minute TTL.
 */
private val VISITOR_WALLED_CLIENTS = setOf("VISIONOS", "IOS_PRODUCER")
