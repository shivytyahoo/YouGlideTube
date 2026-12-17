package io.github.shivytyahoo.glidetube.utils.potoken

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PoTokenDeadlineTest {
    @Test
    fun `a mint that answers in time returns its token`() =
        runTest {
            val token = withPoTokenDeadline(timeoutMs = 1_000, what = "mint") { "token" }

            assertThat(token).isEqualTo("token")
        }

    @Test
    fun `a silent mint fails with a timeout, not a cancellation`() =
        runTest {
            val error =
                assertThrows(PoTokenTimeoutException::class.java) {
                    kotlinx.coroutines.runBlocking {
                        withPoTokenDeadline(timeoutMs = 50, what = "mint") { awaitCancellation() }
                    }
                }

            // Callers treat CancellationException as "the caller went away" and must
            // never mistake a lost WebView callback for it.
            assertThat(error).isInstanceOf(PoTokenException::class.java)
            assertThat(error).isNotInstanceOf(CancellationException::class.java)
        }

    @Test
    fun `a timed-out mint releases the shared lock for the next mint`() =
        runTest {
            val lock = Mutex()

            assertThrows(PoTokenTimeoutException::class.java) {
                kotlinx.coroutines.runBlocking {
                    withPoTokenDeadline(timeoutMs = 50, what = "mint") {
                        lock.withLock { awaitCancellation() }
                    }
                }
            }

            // The next mint acquires the lock instead of queueing behind the dead one.
            val acquired = withTimeoutOrNull(1_000) { lock.withLock { true } }
            assertThat(acquired).isTrue()
        }
}
