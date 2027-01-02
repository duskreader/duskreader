package mihon.domain.phonesync.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.phonesync.model.PairingInvite
import mihon.domain.phonesync.repository.PhoneSyncRepository
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.PhoneSyncService

@Inject
class PairWithPc(
    private val service: PhoneSyncService,
    private val repository: PhoneSyncRepository,
    private val preferences: PhoneSyncPreferences,
) {

    /** For a typed-in address, whose certificate the user compares with the one the PC shows before pairing. */
    suspend fun getFingerprint(address: String): String = service.getFingerprint(address)

    /** Pairs with the PC of [invite], whose fingerprint must be known by now. */
    suspend fun await(invite: PairingInvite, deviceName: String) {
        val fingerprint = requireNotNull(invite.fingerprint)
        preferences.addresses.set(invite.addresses)
        preferences.fingerprint.set(fingerprint)
        val paired = try {
            service.pair(invite, deviceName)
        } catch (e: Exception) {
            preferences.clear()
            throw e
        }
        // The PC's API doesn't give its name, so the PC is shown by the address that answered
        preferences.pcName.set(preferences.lastAddress.get())
        repository.startTracking()
        preferences.isFirstRoundDone.set(false)
        // Set last, since it tells that the phone is paired
        preferences.deviceId.set(paired.deviceId)
    }
}
