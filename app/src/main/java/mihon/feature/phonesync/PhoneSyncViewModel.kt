package mihon.feature.phonesync

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.icerock.moko.resources.StringResource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.domain.phonesync.interactor.PairWithPc
import mihon.domain.phonesync.interactor.UnpairPc
import mihon.domain.phonesync.model.PairingInvite
import mihon.domain.phonesync.model.PhoneSyncResult
import mihon.domain.phonesync.service.PhoneSyncPreferences
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import java.io.IOException

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class PhoneSyncViewModel(
    private val pairWithPc: PairWithPc,
    private val unpairPc: UnpairPc,
    preferences: PhoneSyncPreferences,
) : ViewModel() {

    val pairing: StateFlow<Pairing?>
        field = MutableStateFlow<Pairing?>(null)

    val state: StateFlow<State> = combine(
        preferences.deviceId.changes(),
        preferences.pcName.changes(),
        preferences.lastResult.changes(),
        preferences.lastSuccessAt.changes(),
    ) { deviceId, pcName, lastResult, lastSuccessAt ->
        State(
            pcName = pcName.takeIf { deviceId.isNotEmpty() },
            lastResult = lastResult,
            lastSuccessAt = lastSuccessAt,
        )
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State())

    /**
     * A typed-in address comes without the fingerprint, so the user compares the one of the PC that answered with the
     * one on the PC's Phone sync page first.
     */
    fun onTypedIn(address: String, code: String) {
        val invite = PairingInvite.typedIn(address, code)
        if (invite == null) {
            pairing.value = Pairing.Failed(MR.strings.phone_sync_invalid_input)
            return
        }
        pairing.value = Pairing.Working
        viewModelScope.launch {
            pairing.value = try {
                Pairing.Compare(invite, pairWithPc.getFingerprint(invite.addresses.single()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                Pairing.Failed(MR.strings.phone_sync_not_found)
            }
        }
    }

    /** The QR code holds the fingerprint too, so there is nothing to compare. */
    fun onScanned(context: Context, text: String) {
        val invite = PairingInvite.scanned(text)
        if (invite == null) {
            pairing.value = Pairing.Failed(MR.strings.phone_sync_invalid_qr)
        } else {
            pair(context, invite)
        }
    }

    fun onCameraRefused() {
        pairing.value = Pairing.Failed(MR.strings.phone_sync_camera_refused)
    }

    fun confirmFingerprint(context: Context, compare: Pairing.Compare) {
        pair(context, compare.invite.copy(fingerprint = compare.fingerprint))
    }

    fun dismissPairing() {
        pairing.value = null
    }

    fun syncNow(context: Context) = PhoneSyncWorker.startNow(context)

    fun unpair(context: Context) {
        viewModelScope.launch {
            PhoneSyncWorker.stop(context)
            unpairPc.await()
        }
    }

    private fun pair(context: Context, invite: PairingInvite) {
        pairing.value = Pairing.Working
        viewModelScope.launch {
            try {
                pairWithPc.await(invite, deviceName = Build.MODEL)
                pairing.value = null
                PhoneSyncWorker.setupTask(context)
                PhoneSyncWorker.startNow(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                val message = when (e) {
                    is HttpException -> MR.strings.phone_sync_wrong_code
                    is IOException -> MR.strings.phone_sync_not_found
                    else -> MR.strings.phone_sync_failed
                }
                pairing.value = Pairing.Failed(message)
            }
        }
    }

    /** @param pcName null while not paired. */
    @Immutable
    data class State(
        val pcName: String? = null,
        val lastResult: PhoneSyncResult? = null,
        val lastSuccessAt: Long = 0,
    )

    @Immutable
    sealed interface Pairing {
        data object Working : Pairing

        data class Compare(val invite: PairingInvite, val fingerprint: String) : Pairing

        data class Failed(val message: StringResource) : Pairing
    }
}
