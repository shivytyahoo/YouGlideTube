package io.github.shivytyahoo.glidetube.player.sabr

import io.github.shivytyahoo.glidetube.player.sabr.integration.SabrSegmentBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class SabrSegmentBufferTest {
    @Test
    fun nonEmptyReadWaitsForMediaInsteadOfReturningZero() {
        val buffer = SabrSegmentBuffer()
        val target = ByteArray(3)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val read = executor.submit<Int> { buffer.read(target, 0, target.size) }

            Thread.sleep(100)
            buffer.appendSegment(byteArrayOf(4, 5, 6))

            assertEquals(3, read.get(2, TimeUnit.SECONDS))
            assertArrayEquals(byteArrayOf(4, 5, 6), target)
        } finally {
            buffer.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun endOfStreamUnblocksWaitingRead() {
        val buffer = SabrSegmentBuffer()
        val executor = Executors.newSingleThreadExecutor()
        try {
            val read = executor.submit<Int> { buffer.read(ByteArray(1), 0, 1) }

            buffer.signalEndOfStream()

            assertEquals(-1, read.get(2, TimeUnit.SECONDS))
        } finally {
            buffer.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun bytesBufferedCountsAppendedMinusRead() {
        val buffer = SabrSegmentBuffer()
        buffer.appendSegment(byteArrayOf(1, 2, 3, 4))

        assertEquals(4, buffer.bytesBuffered())
        assertEquals(2, buffer.read(ByteArray(2), 0, 2))
        assertEquals(2, buffer.bytesBuffered())
        assertEquals(2, buffer.read(ByteArray(2), 0, 2))
        assertEquals(0, buffer.bytesBuffered())
    }

    @Test
    fun partialReadReturnsShortInsteadOfSpinningForTheRest() {
        val buffer = SabrSegmentBuffer()
        buffer.appendSegment(byteArrayOf(1, 2, 3))
        val target = ByteArray(16)

        // The queue is empty after the first chunk: the read must hand over the bytes
        // it has, not busy-spin waiting for the remaining thirteen.
        val startedMs = System.currentTimeMillis()
        assertEquals(3, buffer.read(target, 0, target.size))
        assertArrayEquals(byteArrayOf(1, 2, 3), target.copyOf(3))
        assertEquals(true, System.currentTimeMillis() - startedMs < 1_000)
    }

    @Test
    fun zeroByteReadFailsAtItsDeadlineInsteadOfWaitingForever() {
        val buffer = SabrSegmentBuffer(zeroByteTimeoutMs = 200)
        val startedMs = System.currentTimeMillis()
        try {
            buffer.read(ByteArray(8), 0, 8)
            throw AssertionError("expected the stalled read to fail")
        } catch (expected: IOException) {
            assertEquals(true, System.currentTimeMillis() - startedMs < 2_000)
        }
    }

    @Test
    fun repeatedEndOfStreamSignalsReadAsOne() {
        val buffer = SabrSegmentBuffer()
        buffer.signalEndOfStream()
        buffer.signalEndOfStream()

        assertEquals(-1, buffer.read(ByteArray(1), 0, 1))
        buffer.reset()
        buffer.appendSegment(byteArrayOf(9))
        assertEquals(1, buffer.read(ByteArray(1), 0, 1))
    }

    @Test
    fun resetClearsTheByteCounters() {
        val buffer = SabrSegmentBuffer()
        buffer.appendSegment(byteArrayOf(1, 2, 3))
        buffer.read(ByteArray(1), 0, 1)

        buffer.reset()

        assertEquals(0, buffer.bytesBuffered())
    }

    @Test
    fun appendParksAtTheByteBoundUntilTheReaderDrains() {
        val buffer = SabrSegmentBuffer(maxBufferedBytes = 4)
        buffer.appendSegment(byteArrayOf(1, 2, 3, 4))
        val executor = Executors.newSingleThreadExecutor()
        try {
            val append = executor.submit { buffer.appendSegment(byteArrayOf(5)) }
            Thread.sleep(150)
            assertEquals(false, append.isDone)

            assertEquals(4, buffer.read(ByteArray(4), 0, 4))
            append.get(2, TimeUnit.SECONDS)
            assertEquals(1, buffer.bytesBuffered())
        } finally {
            buffer.close()
            executor.shutdownNow()
        }
    }

    @Test
    fun closeReleasesAProducerParkedOnTheByteBound() {
        val buffer = SabrSegmentBuffer(maxBufferedBytes = 2)
        buffer.appendSegment(byteArrayOf(1, 2))
        val executor = Executors.newSingleThreadExecutor()
        try {
            val append = executor.submit { buffer.appendSegment(byteArrayOf(3)) }
            Thread.sleep(150)
            buffer.close()
            append.get(2, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
    }
}
