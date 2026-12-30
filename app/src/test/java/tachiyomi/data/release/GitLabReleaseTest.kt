package tachiyomi.data.release

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import tachiyomi.domain.release.model.Release

class GitLabReleaseTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `picks the file for the device's preferred architecture`() {
        val release = release("universal", "x86", "x86_64", "armeabi-v7a", "arm64-v8a")

        release.toRelease(listOf("arm64-v8a", "armeabi-v7a")) shouldBe expected("arm64-v8a")
        release.toRelease(listOf("x86_64", "x86")) shouldBe expected("x86_64")
        release.toRelease(listOf("x86")) shouldBe expected("x86")
    }

    @Test
    fun `falls back to another supported architecture, then to the universal file`() {
        release("universal", "armeabi-v7a").toRelease(listOf("arm64-v8a", "armeabi-v7a")) shouldBe
            expected("armeabi-v7a")
        release("universal", "x86").toRelease(listOf("arm64-v8a")) shouldBe expected("universal")
    }

    @Test
    fun `is null when no file fits the device`() {
        release("x86").toRelease(listOf("arm64-v8a")) shouldBe null
        release().toRelease(listOf("arm64-v8a")) shouldBe null
    }

    private fun expected(abi: String) = Release(
        version = "v1.2.0",
        info = "Notes",
        releaseLink = "https://example.com/releases/v1.2.0",
        downloadLink = "https://example.com/uploads/reader-1.2.0-$abi.apk",
    )

    private fun release(vararg abis: String): GitLabRelease {
        val links = abis.joinToString {
            """{"id": 1, "name": "reader-1.2.0-$it.apk", "url": "https://example.com/uploads/reader-1.2.0-$it.apk"}"""
        }
        return json.decodeFromString(
            """{"name": "Reader 1.2.0", "tag_name": "v1.2.0", "description": "Notes",
                "assets": {"count": 1, "sources": [], "links": [$links]},
                "_links": {"self": "https://example.com/releases/v1.2.0"}}""",
        )
    }
}
