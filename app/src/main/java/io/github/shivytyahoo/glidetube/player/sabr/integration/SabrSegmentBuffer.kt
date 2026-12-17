package io.github.shivytyahoo.glidetube.player.sabr.integration

import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class SabrSegmentBuffer(
    private val zeroByteTimeoutMs: Long = ZERO_BYTE_TIMEOUT_MS,
    private val maxBufferedBytes: Long = MAX_BUFFERED_BYTES,
) {
    private val queue = LinkedBlockingQueue<ByteArray>()
    private var currentChunk: ByteArray? = null
    private var currentOffset = 0
    private val closed = AtomicBoolean(false)
    private val endOfStream = AtomicBoolean(false)

    // Bytes the session appended vs bytes the player read: the difference is what the fetch
    // has run ahead of consumption, and what the byte allow-gate measures.
    private val bytesAppended = AtomicLong(0)
    private val bytesRead = AtomicLong(0)

    // Bumped by close/reset so a producer parked on the byte bound drops its stale
    // segment instead of appending it into the next session.
    private val generation = AtomicLong(0)

    fun appendSegment(data: ByteArray) {
        if (closed.get() || data.isEmpty()) return
        // Hard byte bound with backpressure. The orchestrator's allow-gate only
        // checks between requests, so one huge response could queue unbounded
        // bytes ahead of a paused/slow player on a 2 GB TV. Parking the fetch
        // thread here is safe: the reader drains independently, and close/reset
        // (seek, teardown) releases the wait. A single segment larger than the
        // bound still passes once the buffer is below it, so it cannot deadlock.
        val appendGeneration = generation.get()
        while (!closed.get() && generation.get() == appendGeneration &&
            bytesBuffered() >= maxBufferedBytes
        ) {
            try {
                Thread.sleep(BACKPRESSURE_POLL_MS)
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
        if (closed.get() || generation.get() != appendGeneration) return
        bytesAppended.addAndGet(data.size.toLong())
        queue.put(data)
    }

    /** Bytes appended but not yet read: how far the fetch has run ahead of the player. */
    fun bytesBuffered(): Long = bytesAppended.get() - bytesRead.get()

    fun signalEndOfStream() {
        // Idempotent: several orchestrator exit paths can signal, and each extra empty
        // chunk would otherwise be read as EOS by a later session sharing this buffer.
        if (endOfStream.compareAndSet(false, true)) {
            queue.put(ByteArray(0))
        }
    }

    fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (closed.get()) return -1
        if (length == 0) return 0

        var totalRead = 0
        while (totalRead < length) {
            if (currentChunk == null || currentOffset >= currentChunk!!.size) {
                val next =
                    if (totalRead > 0) {
                        // Short read: bytes are already in hand, so hand them over instead of
                        // waiting for the rest. Polling in a loop here busy-spun the loader
                        // and relay threads at 100% whenever the queue was momentarily empty,
                        // starving the main thread and decoder on a 2 GB TV.
                        queue.poll() ?: return totalRead
                    } else {
                        awaitFirstChunk()
                    }

                if (next == null) {
                    return -1
                }

                if (next.isEmpty()) {
                    return if (totalRead > 0) totalRead else -1
                }

                currentChunk = next
                currentOffset = 0
            }

            val chunk = currentChunk!!
            val available = chunk.size - currentOffset
            val toRead = minOf(available, length - totalRead)
            System.arraycopy(chunk, currentOffset, buffer, offset + totalRead, toRead)
            currentOffset += toRead
            totalRead += toRead
            bytesRead.addAndGet(toRead.toLong())
        }
        return totalRead
    }

    /**
     * Waits for the first chunk of a read, bounded: a session that produces nothing for
     * [zeroByteTimeoutMs] is stalled, and failing the read lets the player's recovery take
     * over instead of pinning this loader thread until the app is restarted. Null means
     * end of stream (or closed).
     */
    private fun awaitFirstChunk(): ByteArray? {
        val deadlineMs = System.currentTimeMillis() + zeroByteTimeoutMs
        while (!closed.get()) {
            if (endOfStream.get() && queue.isEmpty()) return null
            val remainingMs = deadlineMs - System.currentTimeMillis()
            if (remainingMs <= 0) {
                throw IOException("SABR media stalled: no bytes for ${zeroByteTimeoutMs}ms")
            }
            val polled =
                try {
                    queue.poll(minOf(POLL_SLICE_MS, remainingMs), TimeUnit.MILLISECONDS)
                } catch (error: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted while waiting for SABR media", error)
                }
            if (polled != null) return polled
        }
        return null
    }

    fun close() {
        generation.incrementAndGet()
        closed.set(true)
        queue.clear()
        currentChunk = null
        currentOffset = 0
    }

    fun reset() {
        generation.incrementAndGet()
        queue.clear()
        currentChunk = null
        currentOffset = 0
        closed.set(false)
        endOfStream.set(false)
        bytesAppended.set(0)
        bytesRead.set(0)
    }

    private companion object {
        // Inside the orchestrator's 90 s stall window, so a dead session fails the read
        // (and reaches recovery) before the follow-up loop gives up on it.
        const val ZERO_BYTE_TIMEOUT_MS = 60_000L
        const val POLL_SLICE_MS = 250L

        // Above the orchestrator gate's 24 MB total lead, so normal fetching never
        // parks here; only a runaway response meets the bound.
        const val MAX_BUFFERED_BYTES = 32L * 1024L * 1024L
        const val BACKPRESSURE_POLL_MS = 50L
    }
}
