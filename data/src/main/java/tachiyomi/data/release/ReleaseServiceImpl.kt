package tachiyomi.data.release

import android.os.Build
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class ReleaseServiceImpl(
    private val networkService: NetworkHelper,
    private val json: Json,
) : ReleaseService {

    override suspend fun latest(): Release? {
        val release = withContext(Dispatchers.IO) {
            with(json) {
                networkService.client
                    .newCall(GET(LATEST_RELEASE_URL))
                    .awaitSuccess()
                    .parseAs<GitLabRelease>()
            }
        }
        return release.toRelease(Build.SUPPORTED_ABIS.toList())
    }

    private companion object {
        /** The project is addressed by its ID, which stays the same if it is renamed or moved. */
        const val LATEST_RELEASE_URL = "https://gitlab.com/api/v4/projects/90902313/releases/permalink/latest"
    }
}
