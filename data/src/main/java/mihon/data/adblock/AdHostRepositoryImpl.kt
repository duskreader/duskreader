package mihon.data.adblock

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.adblock.repository.AdHostRepository
import tachiyomi.core.common.util.system.logcat
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Keeps the ad hosts of EasyList, and downloads them again once they are a week old. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AdHostRepositoryImpl(
    context: Context,
    networkHelper: NetworkHelper,
) : AdHostRepository {

    // The gallery waits for this, and an old list is better than a long wait
    private val client = networkHelper.client.newBuilder().callTimeout(10.seconds).build()

    private val file = File(context.cacheDir, "ad_hosts.txt")
    private val mutex = Mutex()

    override suspend fun getAdHosts(): Set<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updatedAt = Instant.fromEpochMilliseconds(file.lastModified())
            if (Clock.System.now() - updatedAt > MAX_AGE) {
                download()
            }
            if (file.exists()) file.readLines().toHashSet() else emptySet()
        }
    }

    private suspend fun download() {
        try {
            val hosts = client.newCall(GET(LIST_URL)).awaitSuccess().use { response ->
                response.body.charStream().useLines { getAdHosts(it) }
            }
            if (hosts.isNotEmpty()) file.writeText(hosts.joinToString("\n"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e)
        }
    }

    companion object {
        private const val LIST_URL = "https://easylist.to/easylist/easylist.txt"
        private val MAX_AGE = 7.days
    }
}

// Rules with any other option only apply to some websites or some kinds of requests
private val hostRule = Regex("""\|\|([a-z0-9.-]+)\^(\$(third-party|popup)(,(third-party|popup))?)?""")

/** The hosts that [filterList], in the format of Adblock Plus, blocks completely. */
internal fun getAdHosts(filterList: Sequence<String>): Set<String> {
    return filterList.mapNotNullTo(HashSet()) { hostRule.matchEntire(it)?.groupValues?.get(1) }
}
