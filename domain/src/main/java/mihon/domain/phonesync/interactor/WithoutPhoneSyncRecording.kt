package mihon.domain.phonesync.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.phonesync.repository.PhoneSyncRepository

/** Runs work whose changes aren't the user's own, such as restoring a backup, without noting them for the PC. */
@Inject
class WithoutPhoneSyncRecording(
    private val repository: PhoneSyncRepository,
) {

    suspend fun <T> await(block: suspend () -> T): T = repository.withoutRecording(block)
}
