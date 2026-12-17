package io.github.shivytyahoo.glidetube.utils.potoken

import android.util.Log
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.InnertubeClientRequestInfo
import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult as ExtractorPoTokenResult

object NewPipePoTokenProvider : PoTokenProvider {
    private const val TAG = "NewPipePoTokenProvider"

    // A cold attestation plus mint, with headroom; past this the extractor proceeds
    // without a token instead of parking its thread on a silent WebView.
    private const val MINT_TIMEOUT_MS = 45_000L

    private val poTokenGenerator = PoTokenGenerator
    private val visitorDataLock = Any()

    @Volatile
    private var webPoTokenVisitorData: String? = null

    override fun getWebClientPoToken(videoId: String): ExtractorPoTokenResult? {
        val visitorData = ensureVisitorData() ?: return null
        val poTokenResult =
            try {
                runBlocking {
                    withTimeoutOrNull(MINT_TIMEOUT_MS) {
                        poTokenGenerator.getWebClientPoTokenSuspend(videoId, visitorData)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to generate extractor poToken for $videoId: ${e.message}", e)
                null
            } ?: return null

        return ExtractorPoTokenResult(
            visitorData,
            poTokenResult.playerRequestPoToken,
            poTokenResult.streamingDataPoToken,
        )
    }

    override fun getWebEmbedClientPoToken(videoId: String): ExtractorPoTokenResult? = null

    override fun getAndroidClientPoToken(videoId: String): ExtractorPoTokenResult? = null

    override fun getIosClientPoToken(videoId: String): ExtractorPoTokenResult? = null

    private fun ensureVisitorData(): String? {
        webPoTokenVisitorData?.takeIf { it.isNotBlank() }?.let { return it }
        // The fetch is a network round trip: it runs outside the lock so one slow
        // fetch cannot queue every other extractor thread behind it. Racing fetches
        // are harmless — the first stored value wins and both callers use a valid one.
        val fetched =
            runCatching {
                val requestInfo = InnertubeClientRequestInfo.ofWebClient()
                requestInfo.clientInfo.clientVersion = YoutubeParsingHelper.getClientVersion()
                YoutubeParsingHelper.getVisitorDataFromInnertube(
                    requestInfo,
                    NewPipe.getPreferredLocalization(),
                    NewPipe.getPreferredContentCountry(),
                    YoutubeParsingHelper.getYouTubeHeaders(),
                    YoutubeParsingHelper.YOUTUBEI_V1_URL,
                    null,
                    false,
                )
            }.onFailure { e ->
                Log.w(TAG, "Failed to fetch extractor visitor data: ${e.message}", e)
            }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: return null
        synchronized(visitorDataLock) {
            if (webPoTokenVisitorData.isNullOrBlank()) {
                webPoTokenVisitorData = fetched
            }
        }
        return fetched
    }
}
