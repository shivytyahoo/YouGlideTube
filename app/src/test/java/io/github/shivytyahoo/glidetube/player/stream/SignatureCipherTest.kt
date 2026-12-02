package io.github.shivytyahoo.glidetube.player.stream

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SignatureCipherTest {
    private val cipher =
        "s=00%3Dg%3D%3DgcjUAvr&sp=sig&url=https%3A%2F%2Frr6.googlevideo.com%2Fvideoplayback%3Fitag%3D140%26c%3DTVHTML5%26n%3Di-ml"

    @Test
    fun `the url, scrambled signature and parameter are read decoded`() {
        val parsed = SignatureCipher.parse(cipher)!!

        assertThat(parsed.url).isEqualTo("https://rr6.googlevideo.com/videoplayback?itag=140&c=TVHTML5&n=i-ml")
        assertThat(parsed.signature).isEqualTo("00=g==gcjUAvr")
        assertThat(parsed.parameter).isEqualTo("sig")
    }

    @Test
    fun `the solved signature is appended encoded under its parameter`() {
        val signed = SignatureCipher.parse(cipher)!!.signedUrl("AE0s+JYw/RQ==")

        assertThat(signed).endsWith("&n=i-ml&sig=AE0s%2BJYw%2FRQ%3D%3D")
    }

    @Test
    fun `a cipher with no sp parameter signs as signature`() {
        val parsed = SignatureCipher.parse("s=abc&url=https%3A%2F%2Fhost%2Fp")!!

        assertThat(parsed.signedUrl("x")).isEqualTo("https://host/p?signature=x")
    }

    @Test
    fun `a cipher missing its url or signature is unusable`() {
        assertThat(SignatureCipher.parse("s=abc&sp=sig")).isNull()
        assertThat(SignatureCipher.parse("sp=sig&url=https%3A%2F%2Fhost")).isNull()
        assertThat(SignatureCipher.parse(null)).isNull()
        assertThat(SignatureCipher.parse("")).isNull()
    }

    @Test
    fun `sig is accepted as the signature key`() {
        val parsed = SignatureCipher.parse("sig=abc&sp=sig&url=https%3A%2F%2Fhost%2Fp")!!

        assertThat(parsed.signature).isEqualTo("abc")
        assertThat(parsed.url).isEqualTo("https://host/p")
        assertThat(parsed.parameter).isEqualTo("sig")
    }

    @Test
    fun `s wins over sig when both are present`() {
        val parsed = SignatureCipher.parse("s=aaa&sig=bbb&url=https%3A%2F%2Fhost%2Fp")!!

        assertThat(parsed.signature).isEqualTo("aaa")
    }

    @Test
    fun `a doubly encoded url decodes fully`() {
        val parsed = SignatureCipher.parse("s=abc&url=https%253A%252F%252Fhost%252Fp")!!

        assertThat(parsed.url).isEqualTo("https://host/p")
    }

    @Test
    fun `a doubly encoded signature decodes fully`() {
        val parsed = SignatureCipher.parse("s=AB%252FC&url=https%3A%2F%2Fhost%2Fp")!!

        assertThat(parsed.signature).isEqualTo("AB/C")
    }

    @Test
    fun `a singly encoded value is not decoded twice`() {
        // %2F decodes to a literal slash once; a second pass would have nothing left to do,
        // and must not mangle the value.
        val parsed = SignatureCipher.parse("s=AB%2FC&url=https%3A%2F%2Fhost%2Fp")!!

        assertThat(parsed.signature).isEqualTo("AB/C")
    }

    @Test
    fun `describe names the fields present with their lengths`() {
        assertThat(SignatureCipher.describe("s=abc&sp=sig&url=https%3A%2F%2Fhost%2Fp"))
            .isEqualTo("s=3,sp=3,url=22")
        // A cipher with a url but no signature key is present-but-unparseable, not absent.
        assertThat(SignatureCipher.describe("sp=sig&url=https%3A%2F%2Fhost")).isEqualTo("sp=3,url=18")
        assertThat(SignatureCipher.describe(null)).isNull()
        assertThat(SignatureCipher.describe("")).isNull()
    }
}
