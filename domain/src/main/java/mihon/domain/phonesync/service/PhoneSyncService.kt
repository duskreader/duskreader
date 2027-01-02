package mihon.domain.phonesync.service

import mihon.domain.phonesync.model.PairingInvite
import mihon.domain.phonesync.model.SyncRecord
import java.io.IOException

/** The sync API of the paired Duskreader PC. Every request but pairing goes with the device token. */
interface PhoneSyncService {

    /** Connects to [address] and returns the SHA-256 of its certificate, for the user to compare with the PC's. */
    suspend fun getFingerprint(address: String): String

    /** Pairs with the code of [invite], and keeps the device token the PC answers with. */
    suspend fun pair(invite: PairingInvite, deviceName: String): PairedPc

    /** Tells the PC this phone is unpaired. The token is forgotten even if the PC can't be reached. */
    suspend fun unpair()

    /** The changes after [cursor], without those this phone sent itself. [clientTime] is the phone's clock. */
    suspend fun pull(cursor: Long, clientTime: Long): PullPage

    /** Sends the phone's changes, whose times are by [clientTime]'s clock. [cursor] is where the phone's pull got to. */
    suspend fun push(records: List<SyncRecord>, clientTime: Long, cursor: Long): PushResult

    /** Which of [sha256s] the PC has no file for. */
    suspend fun getMissingImages(sha256s: List<String>): Set<String>

    suspend fun uploadImage(sha256: String, bytes: ByteArray)

    suspend fun downloadImage(sha256: String): ByteArray
}

data class PairedPc(
    val deviceId: String,
)

/**
 * @param serverTime the PC's clock when it answered, to move the phone's times to it.
 * @param more whether another page follows, pulled from [cursor].
 * @param full whether the PC started again from the beginning, since the phone's cursor was too old or too new.
 */
data class PullPage(
    val records: List<SyncRecord>,
    val cursor: Long,
    val serverTime: Long,
    val more: Boolean,
    val full: Boolean,
)

/**
 * @param cursor where the phone's next pull starts. It moves on only when nothing else changed on the PC meanwhile.
 * @param merged the records the PC stored differently from what was sent, as the PC has them now.
 * @param refused the records the PC didn't take, with its reason, such as `first-round` for a deletion in the first
 * round.
 * @param needFiles the SHA-256 of the image files the PC waits for.
 */
data class PushResult(
    val cursor: Long,
    val serverTime: Long,
    val merged: List<SyncRecord>,
    val refused: List<RefusedRecord>,
    val needFiles: List<String>,
)

data class RefusedRecord(
    val record: SyncRecord,
    val reason: String,
)

/** The PC refused the device token, so it was unpaired there. */
class UnpairedException : IOException("Unpaired on the PC")

/** The PC answered with another certificate than the one paired with. */
class WrongCertificateException : IOException("Not the paired PC's certificate")
