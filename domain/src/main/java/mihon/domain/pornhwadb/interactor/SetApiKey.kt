package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService
import tachiyomi.core.common.util.system.logcat

@Inject
class SetApiKey(
    private val service: PornhwaDbService,
    private val preferences: PornhwaDbPreferences,
) {

    /** Saves [apiKey] unless Pornhwa Database rejects it, so also while it can't be reached. */
    suspend fun await(apiKey: String): Result {
        val result = try {
            service.checkApiKey(apiKey)
            Result.Connected
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Headers can't hold every character, so a key with others is never a valid one
            val isRejected = e is IllegalArgumentException || (e is HttpException && e.code in REJECTED_CODES)
            if (isRejected) {
                Result.Rejected
            } else {
                logcat(LogPriority.WARN, e)
                Result.Unchecked
            }
        }
        if (result != Result.Rejected) preferences.apiKey.set(apiKey)
        return result
    }

    sealed interface Result {
        data object Connected : Result
        data object Rejected : Result
        data object Unchecked : Result
    }

    companion object {
        private val REJECTED_CODES = setOf(401, 403)
    }
}
