package tachiyomi.domain.release.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

class GetApplicationReleaseTest {

    private var latest: Release? = null
    private val getApplicationRelease = GetApplicationRelease(
        object : ReleaseService {
            override suspend fun latest() = latest
        },
    )

    @ParameterizedTest
    @CsvSource(
        "1.1.0, v1.1.1",
        "1.1.0, v1.2.0",
        "1.9.0, v1.10.0",
        "1.9.9, v2.0.0",
        "1.2, v1.2.1",
        "1.1.0-benchmark, v1.2.0",
    )
    fun `offers a newer version`(current: String, latestVersion: String) = runTest {
        val release = release(latestVersion)
        latest = release

        getApplicationRelease.await(current) shouldBe GetApplicationRelease.Result.NewUpdate(release)
    }

    @ParameterizedTest
    @CsvSource(
        "1.2.0, v1.2.0",
        "1.2.0, v1.2",
        "1.2.0, v1.1.5",
        "2.0.0, v1.9.9",
        "1.10.0, v1.9.0",
    )
    fun `offers nothing for the same or an older version`(current: String, latestVersion: String) = runTest {
        latest = release(latestVersion)

        getApplicationRelease.await(current) shouldBe GetApplicationRelease.Result.NoNewUpdate
    }

    @Test
    fun `offers nothing when no file fits the device`() = runTest {
        latest = null

        getApplicationRelease.await("1.0.0") shouldBe GetApplicationRelease.Result.NoNewUpdate
    }

    private fun release(version: String) = Release(
        version = version,
        info = "info",
        releaseLink = "https://example.com/release",
        downloadLink = "https://example.com/release.apk",
    )
}
