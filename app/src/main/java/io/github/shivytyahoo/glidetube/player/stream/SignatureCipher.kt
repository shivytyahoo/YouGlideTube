package io.github.shivytyahoo.glidetube.player.stream

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * A format's `signatureCipher`: the stream URL without its signature, the scrambled signature, and
 * the query parameter the solved signature goes in. Free of `android.net.Uri` so it runs in a plain
 * unit test.
 */
internal data class SignatureCipher(
    val url: String,
    val signature: String,
    val parameter: String,
) {
    fun signedUrl(solvedSignature: String): String {
        val separator = if ('?' in url) '&' else '?'
        return "$url$separator$parameter=${URLEncoder.encode(solvedSignature, Charsets.UTF_8.name())}"
    }

    companion object {
        private const val DEFAULT_PARAMETER = "signature"
        private val PERCENT_ENCODED_REGEX = Regex("""%[0-9A-Fa-f]{2}""")

        fun parse(cipher: String?): SignatureCipher? {
            if (cipher.isNullOrBlank()) return null
            val fields =
                cipher
                    .split('&')
                    .mapNotNull { pair ->
                        val separator = pair.indexOf('=')
                        if (separator <= 0) return@mapNotNull null
                        pair.substring(0, separator) to decode(pair.substring(separator + 1))
                    }.toMap()
            val url = fields["url"]?.takeIf { it.isNotBlank() } ?: return null
            // The signature rides under `s` or `sig` depending on the response shape; both
            // are the same scrambled value.
            val signature =
                fields["s"]?.takeIf { it.isNotBlank() }
                    ?: fields["sig"]?.takeIf { it.isNotBlank() }
                    ?: return null
            return SignatureCipher(url, signature, fields["sp"]?.takeIf { it.isNotBlank() } ?: DEFAULT_PARAMETER)
        }

        /**
         * The cipher's field keys with their raw value lengths ("s=12,sp=3,url=48"), for
         * diagnostics: a present-but-unparseable cipher names what it carried, so a report can
         * tell it apart from a cipher that was never there. Null when there is nothing to describe.
         */
        fun describe(cipher: String?): String? {
            if (cipher.isNullOrBlank()) return null
            return cipher
                .split('&')
                .mapNotNull { pair ->
                    val separator = pair.indexOf('=')
                    if (separator <= 0) null else "${pair.substring(0, separator)}=${pair.substring(separator + 1).length}"
                }.joinToString(",")
                .takeIf { it.isNotBlank() }
        }

        /**
         * Decodes a field value, tolerating double URL-encoding: a value that still carries
         * `%XX` triplets after one pass was encoded twice, so it gets a second pass. A
         * single-encoded value never has a triplet left after the first pass, so the second
         * pass cannot mangle one.
         */
        private fun decode(raw: String): String {
            val once = decodeOnce(raw)
            return if (PERCENT_ENCODED_REGEX.containsMatchIn(once)) decodeOnce(once) else once
        }

        private fun decodeOnce(raw: String): String =
            try {
                URLDecoder.decode(raw, Charsets.UTF_8.name())
            } catch (e: IllegalArgumentException) {
                raw
            }
    }
}
