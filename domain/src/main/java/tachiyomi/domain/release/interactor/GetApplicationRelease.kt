package tachiyomi.domain.release.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

@Inject
class GetApplicationRelease(
    private val service: ReleaseService,
) {
    suspend fun await(currentVersion: String): Result {
        val release = service.latest() ?: return Result.NoNewUpdate

        return if (isNewVersion(currentVersion, release.version)) {
            Result.NewUpdate(release)
        } else {
            Result.NoNewUpdate
        }
    }

    private fun isNewVersion(currentVersion: String, latestVersion: String): Boolean {
        val current = currentVersion.toVersionParts()
        val latest = latestVersion.toVersionParts()
        for (index in 0 until maxOf(current.size, latest.size)) {
            val currentPart = current.getOrElse(index) { 0 }
            val latestPart = latest.getOrElse(index) { 0 }
            if (currentPart != latestPart) return latestPart > currentPart
        }
        return false
    }

    private fun String.toVersionParts(): List<Int> = removePrefix("v").substringBefore("-").split(".").map {
        it.toInt()
    }

    sealed interface Result {
        data class NewUpdate(val release: Release) : Result
        data object NoNewUpdate : Result
        data object OsTooOld : Result
    }
}
