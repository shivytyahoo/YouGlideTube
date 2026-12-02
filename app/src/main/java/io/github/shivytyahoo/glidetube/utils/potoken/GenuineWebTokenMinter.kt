package io.github.shivytyahoo.glidetube.utils.potoken

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.shivytyahoo.glidetube.network.AppProxyManager
import io.github.shivytyahoo.glidetube.utils.cipher.CipherDeobfuscator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Mints a genuine WEB content-poToken from a real youtube.com page load.
 *
 * The existing generator fetches the homepage over OkHttp and runs BotGuard in a page built from
 * a local asset. This minter instead loads the real homepage — then the real watch page — in a
 * hidden WebView with network on, takes the challenge (`ytcfg` + `ytAtN`) out of the live DOM,
 * and runs the page's own BotGuard in that page's JS context with the app's own asset script, so
 * the token is minted by a genuine page session rather than a synthesized one. Nothing here
 * invents a token: every byte comes back from the BotGuard minter or the call returns null.
 *
 * Challenge sources, in order: the live homepage DOM, the live watch-page DOM, then
 * `/tv_config?action_get_config=true` (needs no EVENT_ID). Any step failing moves on to the next
 * source; a mint that cannot be completed returns null so the caller falls back to the existing
 * generator path. Never throws, except for coroutine cancellation.
 *
 * One WebView per mint: the page load needs network on, while the shared generator's WebView
 * runs with network blocked, so the two cannot share one. The WebView is built and destroyed on
 * the main thread and is never attached to a window — the same headless shape the cipher and
 * token WebViews already use, so it behaves the same on TV as on a phone: a TV without a system
 * WebView fails the availability check and the mint returns null, exactly as on mobile.
 */
object GenuineWebTokenMinter {
    private const val TAG = "GenuineMinter"
    private const val HOMEPAGE_URL = "https://www.youtube.com"
    private const val WATCH_URL_PREFIX = "https://www.youtube.com/watch?v="
    private const val TV_CONFIG_URL = "https://www.youtube.com/tv_config?action_get_config=true"
    private const val JS_INTERFACE = "GenuineMinter"

    // YouTube's public BotGuard API key and request key, the same values the existing
    // generators already carry; GenerateIT is the same call they make.
    private const val GOOGLE_API_KEY = "AIzaSyDyT5W0Jh49F30Pqqtyfdf7pDLFKLJoAnw" // NOSONAR
    private const val REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"

    private const val TOTAL_TIMEOUT_MS = 75_000L
    private const val PAGE_LOAD_TIMEOUT_MS = 20_000L
    private const val PAGE_READ_TIMEOUT_MS = 10_000L
    private const val BOTGUARD_TIMEOUT_MS = 20_000L
    private const val MINTER_TIMEOUT_MS = 10_000L
    private const val MINT_TIMEOUT_MS = 10_000L

    private val webViewSupported by lazy { runCatching { CookieManager.getInstance() }.isSuccess }

    /**
     * Mints the video-bound player token and the visitor-bound streaming token from a genuine
     * page session. Null when the page, the challenge or the mint is unavailable.
     */
    suspend fun mintContentPoToken(
        videoId: String,
        visitorData: String,
    ): PoTokenResult? {
        if (videoId.isBlank() || visitorData.isBlank()) return null
        if (!webViewSupported) {
            Log.w(TAG, "Genuine mint unavailable: no system WebView")
            return null
        }
        return try {
            withTimeoutOrNull(TOTAL_TIMEOUT_MS) { mint(videoId, visitorData) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Genuine mint failed: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    private suspend fun mint(
        videoId: String,
        visitorData: String,
    ): PoTokenResult? {
        val session = GenuineSession()
        try {
            session.create()
            val challenge = session.challengeFromRealPage(videoId) ?: return null
            session.injectBotGuardScript()
            session.injectPageConfig(challenge.ytcfg)
            val botguardResponse = session.runBotGuard(challenge.challengeData) ?: return null
            val (integrityToken, _) = session.generateIntegrityToken(botguardResponse) ?: return null
            session.createMinter(integrityToken)
            val playerToken = session.obtainPoToken(videoId) ?: return null
            val streamingToken = session.obtainPoToken(VisitorId.gvsBinding(visitorData)) ?: return null
            Log.d(TAG, "Genuine mint succeeded: player=${playerToken.length} chars, streaming=${streamingToken.length} chars")
            return PoTokenResult(playerToken, streamingToken)
        } finally {
            session.destroy()
        }
    }

    /** A challenge ready to run, with the page config BotGuard reads EVENT_ID from. */
    private class PageChallenge(
        val challengeData: String,
        val ytcfg: String?,
    )

    /**
     * One mint's WebView and its JS bridge. All WebView calls run on the main thread; the
     * blocking waits suspend on continuations, never on a thread.
     */
    private class GenuineSession {
        private lateinit var webView: WebView
        private val pageLoadContinuation = AtomicReference<Continuation<Unit>?>(null)
        private val botGuardContinuation = AtomicReference<Continuation<String>?>(null)
        private val minterContinuation = AtomicReference<Continuation<Unit>?>(null)

        // Plain map guarded by its own monitor: the bridge thread and the mint coroutine
        // both touch it, and the bridge methods are not suspend functions.
        private val tokenContinuations = mutableMapOf<String, Continuation<String>>()
        private var assetScript: String? = null

        @SuppressLint("SetJavaScriptEnabled")
        suspend fun create() {
            withContext(Dispatchers.Main) {
                val context = CipherDeobfuscator.appContext
                webView = WebView(context)
                val settings = webView.settings
                settings.javaScriptEnabled = true
                settings.userAgentString = USER_AGENT
                // The page is the point: its own scripts, cookies and BotGuard must load.
                settings.blockNetworkLoads = false
                runCatching { settings.safeBrowsingEnabled = false }
                webView.addJavascriptInterface(this, JS_INTERFACE)
                webView.webChromeClient = object : WebChromeClient() {}
                webView.webViewClient =
                    object : WebViewClient() {
                        override fun onPageFinished(
                            view: WebView,
                            url: String,
                        ) {
                            pageLoadContinuation.getAndSet(null)?.resume(Unit)
                        }

                        override fun onReceivedError(
                            view: WebView,
                            errorCode: Int,
                            description: String,
                            failingUrl: String,
                        ) {
                            Log.w(TAG, "Page load error $errorCode on $failingUrl: $description")
                            pageLoadContinuation.getAndSet(null)?.resume(Unit)
                        }
                    }
            }
        }

        suspend fun destroy() {
            if (!::webView.isInitialized) return
            withContext(NonCancellable + Dispatchers.Main) {
                runCatching {
                    webView.stopLoading()
                    webView.loadUrl("about:blank")
                    webView.onPause()
                    webView.removeJavascriptInterface(JS_INTERFACE)
                    webView.destroy()
                }.onFailure { Log.w(TAG, "Genuine WebView destroy failed: ${it.message}") }
            }
        }

        /**
         * The challenge from a real page load: homepage first, then the watch page, then
         * tv_config. Each source is descrambled (interpreter download) off the main thread.
         */
        suspend fun challengeFromRealPage(videoId: String): PageChallenge? {
            for (url in listOf(HOMEPAGE_URL, WATCH_URL_PREFIX + videoId)) {
                val pageChallenge = challengeFromPage(url)
                if (pageChallenge != null) return pageChallenge
            }
            return challengeFromTvConfig()
        }

        private suspend fun challengeFromPage(url: String): PageChallenge? {
            if (!loadPage(url)) return null
            val html = readPageHtml() ?: return null
            val homepage = extractHomepageChallenge(html)
            val rawChallenge =
                homepage.rawChallenge ?: run {
                    Log.w(TAG, "No page challenge at $url (${homepage.failure})")
                    return null
                }
            val challengeData =
                try {
                    withContext(Dispatchers.IO) { parseDescrambledChallengeData(rawChallenge) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not descramble page challenge: ${e.javaClass.simpleName}")
                    return null
                }
            Log.d(TAG, "Challenge from live page $url (eventId=${homepage.hasEventId})")
            return PageChallenge(challengeData, homepage.ytcfg)
        }

        private suspend fun challengeFromTvConfig(): PageChallenge? {
            val rawChallenge =
                try {
                    withContext(Dispatchers.IO) {
                        val body = fetchTvConfig()
                        body?.let(::extractTvConfigChallenge)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "tv_config challenge fetch failed: ${e.javaClass.simpleName}")
                    null
                } ?: return null
            val challengeData =
                try {
                    withContext(Dispatchers.IO) { parseDescrambledChallengeData(rawChallenge) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Could not descramble tv_config challenge: ${e.javaClass.simpleName}")
                    return null
                }
            Log.d(TAG, "Challenge from tv_config (no EVENT_ID)")
            return PageChallenge(challengeData, null)
        }

        private fun fetchTvConfig(): String? {
            val request =
                Request
                    .Builder()
                    .url(TV_CONFIG_URL)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .get()
                    .build()
            tvConfigHttpClient.newCall(request).execute().use { response ->
                if (response.code != 200) {
                    Log.w(TAG, "tv_config answered ${response.code}")
                    return null
                }
                return response.body?.string()?.takeIf { it.isNotBlank() }
            }
        }

        private suspend fun loadPage(url: String): Boolean {
            val loaded =
                withTimeoutOrNull(PAGE_LOAD_TIMEOUT_MS) {
                    withContext(Dispatchers.Main) {
                        suspendCancellableCoroutine { cont ->
                            pageLoadContinuation.set(cont)
                            cont.invokeOnCancellation { pageLoadContinuation.compareAndSet(cont, null) }
                            webView.loadUrl(url)
                        }
                    }
                }
            if (loaded == null) Log.w(TAG, "Page load timed out: $url")
            return loaded != null
        }

        /** The loaded page's HTML, for the existing homepage-challenge extractor. */
        private suspend fun readPageHtml(): String? {
            val value =
                withTimeoutOrNull(PAGE_READ_TIMEOUT_MS) {
                    evaluate("document.documentElement.outerHTML")
                } ?: run {
                    Log.w(TAG, "Reading page HTML timed out")
                    return null
                }
            return try {
                Json.parseToJsonElement(value).jsonPrimitive.content
            } catch (e: Exception) {
                Log.w(TAG, "Could not decode page HTML: ${e.javaClass.simpleName}")
                null
            }
        }

        /**
         * Injects the app's own BotGuard script (the asset the existing generator runs) into
         * the real page, so `runBotGuard`/`obtainPoToken` exist in the page's JS context.
         */
        suspend fun injectBotGuardScript() {
            val script =
                assetScript ?: withContext(Dispatchers.IO) {
                    CipherDeobfuscator.appContext.assets
                        .open("po_token2.html")
                        .bufferedReader()
                        .use { it.readText() }
                        .substringAfter("<script>")
                        .substringBefore("</script>")
                }.also { assetScript = it }
            evaluate(script)
        }

        /**
         * Gives BotGuard the page config to read EVENT_ID from — only where the page does not
         * already carry one, so the page's own `yt` object is never clobbered.
         */
        suspend fun injectPageConfig(ytcfg: String?) {
            if (ytcfg.isNullOrEmpty()) return
            evaluate(
                "if (typeof yt === 'undefined') { yt = { config_: $ytcfg }; } " +
                    "else if (!yt.config_) { yt.config_ = $ytcfg; }",
            )
        }

        /** Runs the page's BotGuard challenge; the botguardResponse for GenerateIT. */
        suspend fun runBotGuard(challengeData: String): String? {
            val result =
                withTimeoutOrNull(BOTGUARD_TIMEOUT_MS) {
                    suspendCancellableCoroutine { cont ->
                        botGuardContinuation.set(cont)
                        cont.invokeOnCancellation { botGuardContinuation.compareAndSet(cont, null) }
                        evaluateOnMain(
                            """try {
                                runBotGuard($challengeData).then(function (result) {
                                    window.__genuineWebPoSignalOutput = result.webPoSignalOutput;
                                    $JS_INTERFACE.onRunBotguardResult(result.botguardResponse);
                                }, function (error) {
                                    $JS_INTERFACE.onJsError(error + "\n" + (error.stack || ''));
                                });
                            } catch (error) {
                                $JS_INTERFACE.onJsError(error + "\n" + error.stack);
                            }""",
                        )
                    }
                }
            if (result == null) Log.w(TAG, "runBotGuard timed out")
            return result
        }

        suspend fun generateIntegrityToken(botguardResponse: String): Pair<String, Long>? =
            try {
                withContext(Dispatchers.IO) {
                    val body = fetchGenerateIt(botguardResponse)
                    parseIntegrityTokenData(body)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "GenerateIT failed: ${e.javaClass.simpleName}: ${e.message}")
                null
            }

        private fun fetchGenerateIt(botguardResponse: String): String {
            val request =
                Request
                    .Builder()
                    .url("https://www.youtube.com/api/jnn/v1/GenerateIT")
                    .post("[ \"$REQUEST_KEY\", \"$botguardResponse\" ]".toRequestBody())
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json+protobuf")
                    .header("x-goog-api-key", GOOGLE_API_KEY)
                    .header("x-user-agent", "grpc-web-javascript/0.1")
                    .build()
            tvConfigHttpClient.newCall(request).execute().use { response ->
                if (response.code != 200) throw PoTokenException("GenerateIT answered ${response.code}")
                return response.body?.string() ?: throw PoTokenException("GenerateIT returned no body")
            }
        }

        /** Creates the minter from the page's webPoSignalOutput, as the existing generator does. */
        suspend fun createMinter(integrityToken: String) {
            withTimeoutOrNull(MINTER_TIMEOUT_MS) {
                suspendCancellableCoroutine<Unit> { cont ->
                    minterContinuation.set(cont)
                    cont.invokeOnCancellation { minterContinuation.compareAndSet(cont, null) }
                    evaluateOnMain(
                        """try {
                            var getMinter = window.__genuineWebPoSignalOutput[0];
                            mintCallback = getMinter($integrityToken);
                            if (typeof mintCallback === 'undefined')
                                $JS_INTERFACE.onJsError("mintCallback is not defined");
                            else
                                $JS_INTERFACE.onMinterCreated();
                            window.__genuineWebPoSignalOutput = null;
                            getMinter = null;
                        } catch (error) {
                            $JS_INTERFACE.onJsError(error + "\n" + (error.stack || ''));
                        }""",
                    )
                }
            } ?: Log.w(TAG, "createPoTokenMinter timed out")
        }

        /** Mints one token for [identifier] from the page's minter, as base64. */
        suspend fun obtainPoToken(identifier: String): String? {
            val u8 = stringToU8(identifier)
            val poTokenU8 =
                withTimeoutOrNull(MINT_TIMEOUT_MS) {
                    suspendCancellableCoroutine<String> { cont ->
                        synchronized(tokenContinuations) { tokenContinuations[identifier] = cont }
                        cont.invokeOnCancellation {
                            synchronized(tokenContinuations) { tokenContinuations.remove(identifier) }
                        }
                        evaluateOnMain(
                            """try {
                                var poTokenU8 = obtainPoToken($u8);
                                var poTokenU8String = "";
                                for (var i = 0; i < poTokenU8.length; i++) {
                                    if (i != 0) poTokenU8String += ",";
                                    poTokenU8String += poTokenU8[i];
                                }
                                $JS_INTERFACE.onObtainPoTokenResult("$identifier", poTokenU8String);
                                poTokenU8 = null;
                                poTokenU8String = null;
                            } catch (error) {
                                $JS_INTERFACE.onObtainPoTokenError("$identifier", error + "\n" + (error.stack || ''));
                            }""",
                        )
                    }
                } ?: run {
                    Log.w(TAG, "obtainPoToken timed out for identifier of ${identifier.length} chars")
                    return null
                }
            return try {
                u8ToBase64(poTokenU8)
            } catch (e: Exception) {
                Log.w(TAG, "Could not decode minted token: ${e.javaClass.simpleName}")
                null
            }
        }

        private suspend fun evaluate(script: String): String? =
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    webView.evaluateJavascript(script) { value -> cont.resume(value) }
                }
            }

        private fun evaluateOnMain(script: String) {
            // The mint coroutine runs off the main thread; the WebView is main-thread only,
            // so anything that does not need a result is posted there instead of switching context.
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                webView.evaluateJavascript(script, null)
            } else {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    webView.evaluateJavascript(script, null)
                }
            }
        }

        @JavascriptInterface
        fun onRunBotguardResult(botguardResponse: String) {
            botGuardContinuation.getAndSet(null)?.resume(botguardResponse)
        }

        @JavascriptInterface
        fun onMinterCreated() {
            minterContinuation.getAndSet(null)?.resume(Unit)
        }

        @JavascriptInterface
        fun onObtainPoTokenResult(
            identifier: String,
            poTokenU8: String,
        ) {
            popTokenContinuation(identifier)?.resume(poTokenU8)
        }

        @JavascriptInterface
        fun onObtainPoTokenError(
            identifier: String,
            error: String,
        ) {
            Log.w(TAG, "obtainPoToken error: $error")
            popTokenContinuation(identifier)?.resumeWithException(PoTokenException("obtainPoToken failed"))
        }

        @JavascriptInterface
        fun onJsError(error: String) {
            Log.w(TAG, "Genuine page JS error: ${error.take(200)}")
            val failure = PoTokenException("page JS error")
            botGuardContinuation.getAndSet(null)?.resumeWithException(failure)
            minterContinuation.getAndSet(null)?.resumeWithException(failure)
        }

        private fun popTokenContinuation(identifier: String): Continuation<String>? =
            synchronized(tokenContinuations) { tokenContinuations.remove(identifier) }
    }

    private val tvConfigHttpClient: OkHttpClient
        get() = AppProxyManager.applyTo(OkHttpClient.Builder()).build()
}
