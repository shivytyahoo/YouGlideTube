package io.github.shivytyahoo.glidetube.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.shivytyahoo.glidetube.network.AppProxyManager
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * Enhanced Network Module for Blazing Fast Performance
 *
 * Optimizations:
 * - Connection pooling: Reuse connections for faster subsequent requests
 * - HTTP/2 support: Multiplexing for parallel requests on single connection
 * - Aggressive dispatcher: High concurrency for parallel fetching
 * - Optimized timeouts: Fast fail for unresponsive servers
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    // Cache configuration
    private const val CACHE_SIZE_MB = 100L * 1024L * 1024L // 100MB cache

    // Connection pool configuration
    private const val MAX_IDLE_CONNECTIONS = 6
    private const val KEEP_ALIVE_DURATION_MINUTES = 2L

    // Timeout configuration (in seconds)
    private const val CONNECT_TIMEOUT = 15L
    private const val READ_TIMEOUT = 30L
    private const val WRITE_TIMEOUT = 30L
    private const val CALL_TIMEOUT = 60L

    // Dispatcher configuration
    private const val MAX_REQUESTS_TOTAL = 32 // Max concurrent requests
    private const val MAX_REQUESTS_PER_HOST = 5 // Max per host

    // Thumbnail lane: nearly every thumbnail is one host, so OkHttp's default
    // five-per-host cap queued visible cards behind prefetch and storyboard
    // sheets while segment bursts held the link. The image client is already
    // separate from playback; these bounds give that lane a fair share.
    internal const val IMAGE_MAX_REQUESTS = 64
    internal const val IMAGE_MAX_REQUESTS_PER_HOST = 16
    internal const val IMAGE_MAX_IDLE_CONNECTIONS = 16

    internal fun imageDispatcher(): Dispatcher =
        Dispatcher().apply {
            maxRequests = IMAGE_MAX_REQUESTS
            maxRequestsPerHost = IMAGE_MAX_REQUESTS_PER_HOST
        }

    /**
     * Every connection pool a client in this module — or a client built elsewhere, such as the
     * InnerTube engine — hands over. [AddressFamily.flip] evicts them all so the next request
     * re-resolves under the flipped family instead of reusing a pooled socket's old address.
     */
    private val connectionPools = Collections.synchronizedSet(mutableSetOf<ConnectionPool>())

    fun registerConnectionPool(pool: ConnectionPool) {
        connectionPools += pool
    }

    fun evictConnectionPools() {
        connectionPools.forEach { it.evictAll() }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context,
    ): OkHttpClient {
        val cacheDirectory = File(context.cacheDir, "http_cache")
        val cache = Cache(cacheDirectory, CACHE_SIZE_MB)

        // Connection pool for connection reuse (massive speed improvement)
        val connectionPool =
            ConnectionPool(
                MAX_IDLE_CONNECTIONS,
                KEEP_ALIVE_DURATION_MINUTES,
                TimeUnit.MINUTES,
            )
        registerConnectionPool(connectionPool)

        // Dispatcher for high concurrency parallel requests
        val dispatcher =
            Dispatcher().apply {
                maxRequests = MAX_REQUESTS_TOTAL
                maxRequestsPerHost = MAX_REQUESTS_PER_HOST
            }

        return AppProxyManager.buildLive(
            OkHttpClient
                .Builder()
                // Enable HTTP/2 for multiplexing (parallel streams on single connection)
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                // IPv4-first resolution; the flip drops it process-wide after a wall.
                .dns(AddressFamilyDns())
                // Connection pool for reuse
                .connectionPool(connectionPool)
                // High concurrency dispatcher
                .dispatcher(dispatcher)
                // Response caching
                .cache(cache)
                // Optimized timeouts
                .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT, TimeUnit.SECONDS)
                // Retry on connection failure
                .retryOnConnectionFailure(true)
                // Follow redirects
                .followRedirects(true)
                .followSslRedirects(true),
        )
    }

    /**
     * Provides a cache-less client for image loading. Thumbnails must never be served from the
     * shared response cache: a failed thumbnail response cached there keeps every card blank
     * until the cache is cleared, while a fresh fetch succeeds. Same network settings as the
     * shared client, but no `.cache()` call, and its own dispatcher and connection pool sized
     * for one-host thumbnail traffic (see [IMAGE_MAX_REQUESTS_PER_HOST]).
     */
    @Provides
    @Singleton
    @ImageClient
    fun provideImageClient(): OkHttpClient {
        // An explicit pool, like the shared client, so a flip can evict it too — the default
        // pool OkHttp builds internally is unreachable from here.
        val connectionPool =
            ConnectionPool(
                IMAGE_MAX_IDLE_CONNECTIONS,
                KEEP_ALIVE_DURATION_MINUTES,
                TimeUnit.MINUTES,
            )
        registerConnectionPool(connectionPool)
        return AppProxyManager.buildLive(
            OkHttpClient
                .Builder()
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .dns(AddressFamilyDns())
                .connectionPool(connectionPool)
                .dispatcher(imageDispatcher())
                .connectTimeout(CONNECT_TIMEOUT, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true),
        )
    }

    /**
     * Provides a lightweight client for quick metadata requests
     * Uses shorter timeouts for fast-fail behavior
     */
    @Provides
    @Singleton
    @MetadataClient
    fun provideMetadataClient(
        @ApplicationContext context: Context,
    ): OkHttpClient {
        val connectionPool = ConnectionPool(2, 1, TimeUnit.MINUTES)
        registerConnectionPool(connectionPool)
        return AppProxyManager.buildLive(
            OkHttpClient
                .Builder()
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .dns(AddressFamilyDns())
                .connectionPool(connectionPool)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true),
        )
    }
}

/**
 * Qualifier annotation for metadata-specific HTTP client
 */
@javax.inject.Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MetadataClient

/**
 * Qualifier annotation for the image-loading HTTP client
 */
@javax.inject.Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ImageClient
