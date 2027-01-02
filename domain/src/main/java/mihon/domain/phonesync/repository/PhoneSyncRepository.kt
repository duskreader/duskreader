package mihon.domain.phonesync.repository

import mihon.domain.phonesync.model.Merged
import mihon.domain.phonesync.model.SyncEntry
import mihon.domain.phonesync.model.SyncRecord

/**
 * What phone sync stores on the phone. Records of the phone carry its own clock's times, changes it noted for the PC.
 */
interface PhoneSyncRepository {

    /** Notes every later change, and everything already there for the first round. */
    suspend fun startTracking()

    /** Notes everything already there, as older than any change of the PC. */
    suspend fun noteEverything()

    /** Stops noting changes and forgets those not sent yet. The saved images keep their sync ids. */
    suspend fun stopTracking()

    suspend fun getCursor(): Long

    /**
     * Runs [block] without noting its changes for the PC, such as restoring a backup, whose rows would otherwise all
     * count as new changes and win over the PC's newer data.
     */
    suspend fun <T> withoutRecording(block: suspend () -> T): T

    /** The ids of those of [entries] that are on the phone, by [SyncEntry.key]. */
    suspend fun getMangaIds(entries: Collection<SyncEntry>): Map<String, Long>

    /**
     * Stores [records] from the PC in one go, and then [cursor] if it isn't null. Each record is first merged by
     * [merge] with the phone's version, given only when it changed since it was last sent. Records of [hiddenMangaIds]
     * and of private categories are left out. Progress whose chapters aren't there yet, and images whose file isn't,
     * wait.
     */
    suspend fun store(
        records: List<SyncRecord>,
        cursor: Long?,
        hiddenMangaIds: Set<Long>,
        merge: (phone: SyncRecord?, pc: SyncRecord) -> Merged,
    )

    /**
     * Tries again the progress that waited for chapters, and drops what came before [receivedBefore].
     *
     * @return how much progress still waits.
     */
    suspend fun storeWaiting(
        receivedBefore: Long,
        hiddenMangaIds: Set<Long>,
        merge: (phone: SyncRecord?, pc: SyncRecord) -> Merged,
    ): Int

    /**
     * The phone's changes since they were last sent, leaving out [hiddenMangaIds] and private categories. A note
     * carries the PC's change number of the version last received.
     */
    suspend fun getChanges(hiddenMangaIds: Set<Long>): List<PhoneChange>

    /** Forgets [changes] that didn't change again meanwhile. */
    suspend fun markSent(changes: List<PhoneChange>)

    /** Gives every saved image a sync id and hash, taking those of the PC's for the same file of the same entry. */
    suspend fun prepareImages()

    suspend fun getImageHashes(): List<String>

    suspend fun readImage(sha256: String): ByteArray?

    /** The hashes of received images whose file isn't on the phone. */
    suspend fun getWantedImages(): List<String>

    /** Adds the images that waited for the file with [sha256]. */
    suspend fun storeImage(sha256: String, bytes: ByteArray)
}

/** @param record what is sent, or null when there is nothing to send, such as for an image not sent before. */
data class PhoneChange(
    val kind: String,
    val mangaId: Long,
    val key: String,
    val changedAt: Long,
    val record: SyncRecord?,
)
