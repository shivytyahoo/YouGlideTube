package io.github.shivytyahoo.glidetube.player.datasource

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import io.github.shivytyahoo.glidetube.di.AddressFamilyDns
import io.github.shivytyahoo.glidetube.di.NetworkModule
import io.github.shivytyahoo.glidetube.network.AppProxyManager
import io.github.shivytyahoo.glidetube.player.config.PlayerConfig
import io.github.shivytyahoo.glidetube.player.error.PlayerDiagnostics
import io.github.shivytyahoo.glidetube.player.error.StreamDenialClassifier
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.util.concurrent.TimeUnit

/**
 * YouTube-specific HttpDataSource optimized for streaming performance.
 *
 * Segment fetches carry the byte range in the URL itself (the method proven in
 * the Lite app): the stream host throttles header-range requests far below
 * playback bitrate, so the buffer could never bank, while a query-string range
 * is served at full speed over the pooled keep-alive connection. A 403/410 refusal
 * surfaces immediately: the URL itself is refused, so retrying it only delays the
 * same-byte swap and the recovery reload behind it. A 429/5xx gets exactly one
 * same-range retry (alternating the range form), because those are usually transient.
 */
@UnstableApi
class YouTubeHttpDataSource private constructor(
    private val userAgent: String,
    private val defaultRequestProperties: Map<String, String>,
) : BaseDataSource(true),
    HttpDataSource {
    private var dataSource: DataSource? = null
    private var currentUri: Uri? = null
    private var opened = false

    class Factory : HttpDataSource.Factory {
        private val requestProperties = HashMap<String, String>()
        private var userAgent =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        override fun createDataSource(): HttpDataSource = YouTubeHttpDataSource(userAgent, requestProperties.toMap())

        override fun setDefaultRequestProperties(defaultRequestProperties: MutableMap<String, String>): HttpDataSource.Factory {
            requestProperties.clear()
            requestProperties.putAll(defaultRequestProperties)
            return this
        }
    }

    companion object {
        private const val TAG = "YouTubeHttpDataSource"
        private const val MAX_SEGMENT_ATTEMPTS = 2
        private val clientLock = Any()

        @Volatile
        private var cachedClient: OkHttpClient? = null

        @Volatile
        private var cachedProxySignature: String = ""

        private fun sharedClient(): OkHttpClient {
            val proxySignature = AppProxyManager.currentSignature()
            cachedClient?.takeIf { cachedProxySignature == proxySignature }?.let { return it }

            return synchronized(clientLock) {
                cachedClient?.takeIf { cachedProxySignature == proxySignature } ?: run {
                    // The pool is held so the address-family flip can evict it; the DNS
                    // orders IPv4 first while the preference is on (see AddressFamily).
                    val pool =
                        ConnectionPool(
                            PlayerConfig.CONNECTION_POOL_SIZE,
                            PlayerConfig.CONNECTION_POOL_KEEP_ALIVE_MINUTES,
                            TimeUnit.MINUTES,
                        )
                    val client =
                        AppProxyManager
                            .applyTo(OkHttpClient.Builder())
                            .dns(AddressFamilyDns())
                            .connectTimeout(PlayerConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .readTimeout(PlayerConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            .writeTimeout(PlayerConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                            // OkHttp's default is 5 requests per host; the main player, the
                            // Shorts pool and the warm-ahead writer all hit googlevideo.com at once.
                            .dispatcher(
                                Dispatcher().apply {
                                    maxRequests = PlayerConfig.MAX_REQUESTS
                                    maxRequestsPerHost = PlayerConfig.MAX_REQUESTS_PER_HOST
                                },
                            ).connectionPool(pool)
                            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .retryOnConnectionFailure(true)
                            .build()
                    NetworkModule.registerConnectionPool(pool)
                    cachedProxySignature = proxySignature
                    cachedClient = client
                    client
                }
            }
        }
    }

    @UnstableApi
    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        var lastError: HttpDataSource.InvalidResponseCodeException? = null
        for (attempt in 0 until MAX_SEGMENT_ATTEMPTS) {
            try {
                return openOnce(dataSpec, attempt)
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 403) logForbidden(dataSpec)
                // 403/410: the URL is refused or gone. Throw at once so the swapper can
                // reopen the same byte on a replacement, or recovery can reload fresh
                // URLs at the same position, without burning retries on a dead URL.
                val transient = e.responseCode == 429 || e.responseCode >= 500
                if (!transient || attempt == MAX_SEGMENT_ATTEMPTS - 1) throw e
                lastError = e
                runCatching { dataSource?.close() }
                dataSource = null
                opened = false
                Log.w(TAG, "Segment refused HTTP ${e.responseCode} attempt=${attempt + 1} pos=${dataSpec.position} retrying same range")
                try {
                    Thread.sleep(300L * (attempt + 1))
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("segment open failed")
    }

    private fun openOnce(
        dataSpec: DataSpec,
        attempt: Int,
    ): Long {
        val requestUserAgent =
            if (isYouTubeUri(dataSpec.uri)) {
                resolveYouTubeUserAgent(dataSpec.uri)
            } else {
                userAgent
            }
        val factory =
            OkHttpDataSource
                .Factory(sharedClient())
                .setUserAgent(requestUserAgent)

        val requestHeaders = LinkedHashMap<String, String>()
        requestHeaders.putAll(defaultRequestProperties)
        if (isYouTubeUri(dataSpec.uri)) {
            requestHeaders.putAll(youtubeHeaders(dataSpec))
        }
        if (requestHeaders.isNotEmpty()) {
            factory.setDefaultRequestProperties(requestHeaders)
        }

        dataSource = factory.createDataSource()
        // The inner source is new on every open and never sees the player's listeners, so the
        // bandwidth meter only learns about these bytes from here.
        transferInitializing(dataSpec)
        val effectiveSpec = rangedSpec(dataSpec, attempt)
        return dataSource!!.open(effectiveSpec).also {
            opened = true
            transferStarted(dataSpec)
        }
    }

    /**
     * First attempt on a stream host: the range rides in the query and the spec
     * restarts at zero, so no Range header is sent. Retries fall back to the
     * header form, exactly as the Lite fetcher alternates.
     */
    private fun rangedSpec(
        dataSpec: DataSpec,
        attempt: Int,
    ): DataSpec {
        val url = dataSpec.uri.toString()
        val streamHost = dataSpec.uri.host?.contains("googlevideo.com") == true
        if (!streamHost || attempt > 0) return dataSpec
        if (dataSpec.position <= 0L && dataSpec.length == C.LENGTH_UNSET.toLong()) return dataSpec
        val ranged = rangedUrl(url, dataSpec.position, dataSpec.length)
        return dataSpec
            .buildUpon()
            .setUri(Uri.parse(ranged))
            .setPosition(0L)
            .build()
    }

    private fun rangedUrl(
        url: String,
        position: Long,
        length: Long,
    ): String {
        var base = url
        var rangeAt = base.indexOf("&range=")
        if (rangeAt < 0) rangeAt = base.indexOf("?range=")
        if (rangeAt >= 0) {
            val end = base.indexOf('&', rangeAt + 1)
            base = if (end < 0) base.substring(0, rangeAt) else base.substring(0, rangeAt) + base.substring(end)
        }
        val out = StringBuilder(base)
        out.append(if (base.contains('?')) '&' else '?')
        out.append("range=").append(position).append('-')
        if (length != C.LENGTH_UNSET.toLong() && length > 0) {
            out.append(position + length - 1)
        }
        return out.toString()
    }

    private fun logForbidden(dataSpec: DataSpec) {
        val url = dataSpec.uri.toString()
        val expiry = StreamDenialClassifier.describeExpiry(url)
        val kind = StreamDenialClassifier.classify(url)
        val client = StreamDenialClassifier.clientOf(url)
        val itag = StreamDenialClassifier.itagOf(url)
        val pot = StreamDenialClassifier.hasPoToken(url)
        Log.w(
            TAG,
            "HTTP 403 c=$client itag=$itag mime=${StreamDenialClassifier.queryParam(url, "mime")} " +
                "pot=$pot range=${dataSpec.position}+${dataSpec.length} $expiry denial=$kind",
        )
        PlayerDiagnostics.logWarning(
            TAG,
            "403 c=$client itag=$itag pot=$pot range=${dataSpec.position}+${dataSpec.length} $expiry denial=$kind",
        )
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        val read = dataSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        if (read > 0) bytesTransferred(read)
        return read
    }

    override fun close() {
        try {
            dataSource?.close()
        } finally {
            dataSource = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    override fun getUri(): Uri? = currentUri

    override fun getResponseCode(): Int = (dataSource as? HttpDataSource)?.responseCode ?: -1

    override fun getResponseHeaders(): Map<String, List<String>> = (dataSource as? HttpDataSource)?.responseHeaders ?: emptyMap()

    override fun clearAllRequestProperties() {}

    override fun clearRequestProperty(name: String) {}

    override fun setRequestProperty(
        name: String,
        value: String,
    ) {}

    private fun isYouTubeUri(uri: Uri): Boolean {
        val host = uri.host ?: return false
        return host.contains("youtube.com") ||
            host.contains("googlevideo.com") ||
            host.contains("ytimg.com")
    }

    private fun resolveYouTubeUserAgent(uri: Uri): String = GoogleVideoRequestPolicy.userAgent(uri.getQueryParameter("c"), userAgent)

    private fun youtubeHeaders(dataSpec: DataSpec): Map<String, String> =
        GoogleVideoRequestPolicy.headers(
            clientName = dataSpec.uri.getQueryParameter("c"),
            allowGzip = dataSpec.isFlagSet(DataSpec.FLAG_ALLOW_GZIP),
        )
}
