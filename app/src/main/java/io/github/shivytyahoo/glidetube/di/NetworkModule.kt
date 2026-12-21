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
    private const val IMAGE_COLD_DNS_TIMEOUT_MS = 55_000L

    // Dispatcher configuration
    private const val MAX_REQUESTS_TOTAL = 32 // Max concurrent requests
    private const val MAX_REQUESTS_PER_HOST = 5 // Max per host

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
     * shared client, but no `.cache()` call and the default dispatcher and connection pool.
     * A cold thumbnail host waits out a resolver stall instead of failing every card:
     * cards have no retry, so the short API cap only blanked them (2026-12-21).
     */
    @Provides
    @Singleton
    @ImageClient
    fun provideImageClient(): OkHttpClient {
        // An explicit pool, like the shared client, so a flip can evict it too — the default
        // pool OkHttp builds internally is unreachable from here.
        val connectionPool =
            ConnectionPool(
                MAX_IDLE_CONNECTIONS,
                KEEP_ALIVE_DURATION_MINUTES,
                TimeUnit.MINUTES,
            )
        registerConnectionPool(connectionPool)
        // Three fetches per host, like Lite's thumbnail pool: five parallel
        // 65-193 KB hq720s on a slow link each finish far later than three,
        // and visible cards queue behind the rest (2026-12-21 diagnostics:
        // single thumbnails taking 1.3-6.3 s).
        val dispatcher =
            Dispatcher().apply {
                maxRequests = 6
                maxRequestsPerHost = 3
            }
        return AppProxyManager.buildLive(
            OkHttpClient
                .Builder()
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .dns(AddressFamilyDns(coldLookupTimeoutMs = IMAGE_COLD_DNS_TIMEOUT_MS))
                .connectionPool(connectionPool)
                .dispatcher(dispatcher)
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
