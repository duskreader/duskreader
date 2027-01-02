package mihon.domain.phonesync.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import mihon.domain.phonesync.repository.PhoneSyncRepository
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.PhoneSyncService
import tachiyomi.core.common.util.system.logcat

/** Unpairs the phone. What was synced stays on both sides. */
@Inject
class UnpairPc(
    private val service: PhoneSyncService,
    private val repository: PhoneSyncRepository,
    private val preferences: PhoneSyncPreferences,
) {

    suspend fun await() {
        try {
            service.unpair()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The PC can unpair the phone on its own too, so a PC out of reach doesn't keep it paired
            logcat(LogPriority.WARN, e)
        }
        forget()
    }

    /** For when the PC already unpaired the phone. */
    suspend fun forget() {
        repository.stopTracking()
        preferences.clear()
    }
}
