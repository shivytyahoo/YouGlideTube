package io.github.shivytyahoo.glidetube.player.sabr.integration

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import io.github.shivytyahoo.glidetube.player.sabr.network.SabrLocalhostRelay
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InputStream
import java.net.Proxy
import java.util.concurrent.TimeUnit

@UnstableApi
class SabrExoPlayerDataSource(
    private val buffer: SabrSegmentBuffer,
    private val relay: SabrLocalhostRelay? = null,
    private val relayTrack: String? = null,
) : BaseDataSource(true) {
    companion object {
        private const val TAG = "SabrExoDataSource"
    }

    private var opened = false
    private var uri: Uri? = null
    private var relayStream: InputStream? = null

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        opened = true
        transferInitializing(dataSpec)
        // A genuine SABR session is read through the localhost relay; the relay is the
        // session's own transport, so a failed relay open falls back to the buffer it serves
        // rather than failing playback. Once relay bytes are flowing there is no fallback:
        // the relay has already consumed the buffer past what a direct read would see.
        relayStream = openRelayStream()
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(
        target: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (!opened) return C.RESULT_END_OF_INPUT
        val stream = relayStream
        if (stream != null) {
            val bytesRead =
                try {
                    stream.read(target, offset, length)
                } catch (e: IOException) {
                    Log.w(TAG, "Relay read failed: ${e.message}")
                    -1
                }
            if (bytesRead == -1) return C.RESULT_END_OF_INPUT
            if (bytesRead > 0) bytesTransferred(bytesRead)
            return bytesRead
        }
        val bytesRead = buffer.read(target, offset, length)
        if (bytesRead == -1) return C.RESULT_END_OF_INPUT
        if (bytesRead > 0) bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (opened) {
            opened = false
            runCatching { relayStream?.close() }
            relayStream = null
            transferEnded()
        }
    }

    /**
     * Opens the relay stream for this track, or null when no relay is attached, it is
     * stopped, or the open fails — all three mean "read the buffer directly".
     */
    private fun openRelayStream(): InputStream? {
        val activeRelay = relay ?: return null
        val track = relayTrack ?: return null
        val url = activeRelay.urlFor(track) ?: return null
        return try {
            val response =
                relayHttpClient
                    .newCall(
                        Request
                            .Builder()
                            .url(url)
                            .get()
                            .build(),
                    ).execute()
            if (!response.isSuccessful) {
                Log.w(TAG, "Relay open failed: HTTP ${response.code} for $track")
                response.close()
                return null
            }
            response.body?.byteStream() ?: run {
                response.close()
                null
            }
        } catch (e: IOException) {
            Log.w(TAG, "Relay open failed for $track: ${e.message}")
            null
        }
    }

    class Factory(
        private val audioBuffer: SabrSegmentBuffer,
        private val videoBuffer: SabrSegmentBuffer,
    ) : DataSource.Factory {
        @Volatile
        private var isAudio = false

        private var relay: SabrLocalhostRelay? = null

        fun setAudio(audio: Boolean): Factory {
            isAudio = audio
            return this
        }

        /** Serves this factory's reads through [relay] while it runs; null reads the buffer. */
        fun setRelay(relay: SabrLocalhostRelay?): Factory {
            this.relay = relay
            return this
        }

        override fun createDataSource(): DataSource {
            val track = if (isAudio) SabrLocalhostRelay.AUDIO_TRACK else SabrLocalhostRelay.VIDEO_TRACK
            return SabrExoPlayerDataSource(if (isAudio) audioBuffer else videoBuffer, relay, track)
        }
    }
}

/**
 * Loopback only: the relay lives on 127.0.0.1, so no proxy may ever touch it, and the timeouts
 * are tight — a relay that cannot answer in 5s is a dead relay, and the caller falls back.
 */
private val relayHttpClient: OkHttpClient by lazy {
    OkHttpClient
        .Builder()
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(RELAY_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(RELAY_READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()
}

private const val RELAY_CONNECT_TIMEOUT_MS = 5_000L
private const val RELAY_READ_TIMEOUT_MS = 30_000L
