package mihon.domain.phonesync.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.serialization.json.Json
import mihon.domain.phonesync.model.PhoneSyncResult
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

/** The pairing belongs to this device, so none of it goes into backups. The token is kept apart, encrypted. */
@Inject
@SingleIn(AppScope::class)
class PhoneSyncPreferences(
    preferenceStore: PreferenceStore,
) {

    /** Empty while not paired. */
    val deviceId: Preference<String> = preferenceStore.getString(Preference.appStateKey("phone_sync_device_id"), "")

    val pcName: Preference<String> = preferenceStore.getString(Preference.appStateKey("phone_sync_pc_name"), "")

    /** As `host:port`, in the order to try them. */
    val addresses: Preference<List<String>> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("phone_sync_addresses"),
        defaultValue = emptyList(),
        serializer = { Json.encodeToString(it) },
        deserializer = { Json.decodeFromString(it) },
    )

    /** The address that answered last, which is tried first. */
    val lastAddress: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("phone_sync_last_address"),
        "",
    )

    /** The SHA-256 of the PC's certificate, the only one accepted. */
    val fingerprint: Preference<String> = preferenceStore.getString(
        Preference.appStateKey("phone_sync_fingerprint"),
        "",
    )

    val isFirstRoundDone: Preference<Boolean> = preferenceStore.getBoolean(
        Preference.appStateKey("phone_sync_first_round_done"),
        false,
    )

    val lastResult: Preference<PhoneSyncResult?> = preferenceStore.getObjectFromString(
        key = Preference.appStateKey("phone_sync_last_result"),
        defaultValue = null,
        serializer = { Json.encodeToString(it) },
        deserializer = { Json.decodeFromString(it) },
    )

    /** When a round last went through, so the user hears when the PC was out of reach for long. */
    val lastSuccessAt: Preference<Long> = preferenceStore.getLong(Preference.appStateKey("phone_sync_last_success"), 0)

    fun clear() {
        listOf(deviceId, pcName, addresses, lastAddress, fingerprint, isFirstRoundDone, lastResult, lastSuccessAt)
            .forEach { it.delete() }
    }
}

val PhoneSyncPreferences.isPaired: Boolean
    get() = deviceId.get().isNotEmpty()
