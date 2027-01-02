package mihon.domain.phonesync.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SyncImagesTest {

    @Test
    fun `takes an image with the hash that was asked for`() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3)

        png.isAcceptableImage(png.sha256()) shouldBe true
        png.isAcceptableImage(png.sha256().uppercase()) shouldBe true
    }

    @Test
    fun `refuses another file than the one asked for`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1)
        val other = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 2)

        jpeg.isAcceptableImage(other.sha256()) shouldBe false
    }

    @Test
    fun `refuses a file that isn't an image`() {
        val text = "made-up text".encodeToByteArray()

        text.isAcceptableImage(text.sha256()) shouldBe false
    }

    @Test
    fun `knows WebP and AVIF`() {
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".encodeToByteArray()
        val avif = "\u0000\u0000\u0000\u0020ftypavif".encodeToByteArray()

        webp.isAcceptableImage(webp.sha256()) shouldBe true
        avif.isAcceptableImage(avif.sha256()) shouldBe true
    }

    @Test
    fun `hashes like sha256sum`() {
        "abc".encodeToByteArray().sha256() shouldBe "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    }
}
