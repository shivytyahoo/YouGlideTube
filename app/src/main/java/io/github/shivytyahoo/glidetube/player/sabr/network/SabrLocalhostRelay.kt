package io.github.shivytyahoo.glidetube.player.sabr.network

import android.util.Log
import io.github.shivytyahoo.glidetube.player.sabr.integration.SabrSegmentBuffer
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.Collections

/**
 * Serves a SABR session's demuxed media bytes to ExoPlayer over HTTP on loopback.
 *
 * A genuine page-minted SABR session is read through this relay instead of straight from the
 * in-memory segment buffers: ExoPlayer opens `http://127.0.0.1:<port>/audio|video` and the relay
 * streams the bytes the [io.github.shivytyahoo.glidetube.player.sabr.integration.SabrOrchestrator]
 * already demuxed, chunked, until the buffer signals end-of-stream. The relay is transport only —
 * it never touches the token, the session or the player.
 *
 * Bound to 127.0.0.1 on an ephemeral port, so nothing outside the device can reach it and no
 * port is ever fixed. One daemon accept thread plus one worker per track (two at most); [stop]
 * closes the server socket, every client socket and interrupts the workers, so no thread or port
 * survives the session. No wakelocks, no frame work, nothing keyed to the display — it is a
 * network relay, and it behaves identically on TV and on a phone: loopback needs no permission
 * and no form-factor branch anywhere in this path.
 */
class SabrLocalhostRelay {
    companion object {
        private const val TAG = "SabrRelay"
        private const val CHUNK_BYTES = 16 * 1024
        private const val HEADER_READ_TIMEOUT_MS = 5_000

        const val AUDIO_TRACK = "audio"
        const val VIDEO_TRACK = "video"

        /** The URL ExoPlayer opens for one track on a relay bound to [port]. Pure. */
        fun relayUrl(
            port: Int,
            track: String,
        ): String = "http://127.0.0.1:$port/$track"

        /** The track a request path names (`/audio`, `/video`, query stripped), or null. Pure. */
        fun trackForPath(path: String): String? {
            val clean = path.substringBefore('?').trim()
            return when (clean) {
                "/$AUDIO_TRACK" -> AUDIO_TRACK
                "/$VIDEO_TRACK" -> VIDEO_TRACK
                else -> null
            }
        }
    }

    @Volatile
    var isRunning = false
        private set

    /** The bound port, or -1 when the relay is not running. */
    val port: Int
        get() = serverSocket?.localPort ?: -1

    private var serverSocket: ServerSocket? = null
    private var audioBuffer: SabrSegmentBuffer? = null
    private var videoBuffer: SabrSegmentBuffer? = null
    private var acceptThread: Thread? = null

    private val workers = Collections.synchronizedSet(mutableSetOf<Thread>())
    private val clientSockets = Collections.synchronizedSet(mutableSetOf<Socket>())

    /**
     * Binds loopback on an ephemeral port and starts serving [audioBuffer]/[videoBuffer].
     * Idempotent; false when the bind fails, in which case the caller reads the buffers
     * directly and playback is unaffected.
     */
    @Synchronized
    fun start(
        audioBuffer: SabrSegmentBuffer,
        videoBuffer: SabrSegmentBuffer,
    ): Boolean {
        if (isRunning) return true
        val socket =
            try {
                ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            } catch (e: IOException) {
                Log.w(TAG, "Could not bind localhost relay: ${e.message}")
                return false
            }
        this.audioBuffer = audioBuffer
        this.videoBuffer = videoBuffer
        serverSocket = socket
        isRunning = true
        acceptThread =
            Thread(::acceptLoop, "sabr-relay-accept").apply {
                isDaemon = true
                start()
            }
        Log.d(TAG, "Localhost relay listening on 127.0.0.1:${socket.localPort}")
        return true
    }

    /** The URL for [track] while running, or null when the relay is stopped. */
    fun urlFor(track: String): String? {
        val boundPort = port
        if (!isRunning || boundPort <= 0) return null
        return relayUrl(boundPort, track)
    }

    /** Stops serving and releases every thread, socket and port. Idempotent. */
    @Synchronized
    fun stop() {
        if (!isRunning && serverSocket == null) return
        isRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        // Closing the client sockets unblocks any worker parked in a write; the interrupt
        // unblocks one parked in a buffer read (which answers with IOException).
        synchronized(clientSockets) {
            clientSockets.toList().forEach { runCatching { it.close() } }
            clientSockets.clear()
        }
        synchronized(workers) {
            workers.toList().forEach { it.interrupt() }
        }
        acceptThread?.join(500)
        acceptThread = null
        audioBuffer = null
        videoBuffer = null
        Log.d(TAG, "Localhost relay stopped")
    }

    private fun acceptLoop() {
        val server = serverSocket ?: return
        while (isRunning) {
            val client =
                try {
                    server.accept()
                } catch (e: SocketException) {
                    break
                } catch (e: IOException) {
                    if (isRunning) Log.w(TAG, "Relay accept failed: ${e.message}")
                    break
                }
            val worker = Thread({ serve(client) }, "sabr-relay-worker")
            worker.isDaemon = true
            workers.add(worker)
            worker.start()
        }
    }

    private fun serve(client: Socket) {
        clientSockets.add(client)
        try {
            client.soTimeout = HEADER_READ_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.US_ASCII))
            val requestLine = reader.readLine() ?: return
            val path = requestLine.split(' ').getOrNull(1).orEmpty()
            var line: String?
            do {
                line = reader.readLine()
            } while (line != null && line.isNotEmpty())
            client.soTimeout = 0
            val track = trackForPath(path)
            if (track == null) {
                Log.w(TAG, "Relay: unknown path $path")
                writeResponseHead(client.getOutputStream(), 404, "Not Found")
                return
            }
            val buffer = if (track == AUDIO_TRACK) audioBuffer else videoBuffer
            if (buffer == null) {
                writeResponseHead(client.getOutputStream(), 503, "Service Unavailable")
                return
            }
            streamBuffer(client, buffer)
        } catch (e: IOException) {
            Log.v(TAG, "Relay connection ended: ${e.message}")
        } finally {
            clientSockets.remove(client)
            workers.remove(Thread.currentThread())
            runCatching { client.close() }
        }
    }

    private fun streamBuffer(
        client: Socket,
        buffer: SabrSegmentBuffer,
    ) {
        val out = client.getOutputStream()
        writeResponseHead(out, 200, "OK")
        val chunk = ByteArray(CHUNK_BYTES)
        while (isRunning) {
            val read =
                try {
                    buffer.read(chunk, 0, chunk.size)
                } catch (e: IOException) {
                    Log.v(TAG, "Relay buffer read ended: ${e.message}")
                    break
                }
            if (read == -1) break
            if (read == 0) continue
            try {
                out.write("${read.toString(16)}\r\n".toByteArray(Charsets.US_ASCII))
                out.write(chunk, 0, read)
                out.write("\r\n".toByteArray(Charsets.US_ASCII))
                out.flush()
            } catch (e: IOException) {
                break
            }
        }
        runCatching {
            out.write("0\r\n\r\n".toByteArray(Charsets.US_ASCII))
            out.flush()
        }
    }

    private fun writeResponseHead(
        out: OutputStream,
        code: Int,
        reason: String,
    ) {
        val head =
            "HTTP/1.1 $code $reason\r\n" +
                "Content-Type: application/octet-stream\r\n" +
                "Transfer-Encoding: chunked\r\n" +
                "Connection: close\r\n" +
                "\r\n"
        out.write(head.toByteArray(Charsets.US_ASCII))
        out.flush()
    }
}
