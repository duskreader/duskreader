package mihon.domain.phonesync.interactor

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import mihon.domain.phonesync.model.Merged
import mihon.domain.phonesync.model.OtherVersion
import mihon.domain.phonesync.model.PhoneSyncResult
import mihon.domain.phonesync.model.SyncData
import mihon.domain.phonesync.model.SyncMergeContext
import mihon.domain.phonesync.model.SyncRecord
import mihon.domain.phonesync.model.entry
import mihon.domain.phonesync.model.isAcceptableImage
import mihon.domain.phonesync.model.mergeRecords
import mihon.domain.phonesync.repository.PhoneSyncRepository
import mihon.domain.phonesync.service.PhoneSyncPreferences
import mihon.domain.phonesync.service.PhoneSyncService
import mihon.domain.phonesync.service.UnpairedException
import mihon.domain.phonesync.service.WrongCertificateException
import mihon.domain.phonesync.service.isPaired
import mihon.domain.privacy.interactor.GetHiddenManga
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * One sync round with the paired PC: its changes are pulled and merged, the phone's are pushed, then image files
 * travel. A round that is cut off is simply run again, since storing a change twice changes nothing.
 */
@Inject
@SingleIn(AppScope::class)
class RunPhoneSync(
    private val service: PhoneSyncService,
    private val repository: PhoneSyncRepository,
    private val preferences: PhoneSyncPreferences,
    private val getHiddenManga: GetHiddenManga,
    private val networkToLocalManga: NetworkToLocalManga,
    private val unpairPc: UnpairPc,
) {

    private val mutex = Mutex()

    /**
     * @param transferImages whether image files are sent and received, which is only done on Wi-Fi.
     * @param otherVersionLabel the line above the older text of a note that both sides changed.
     * @return null when the phone isn't paired.
     */
    suspend fun await(
        transferImages: Boolean,
        otherVersionLabel: (OtherVersion) -> String,
    ): PhoneSyncResult? = mutex.withLock {
        if (!preferences.isPaired) return null
        val result = try {
            round(transferImages, otherVersionLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnpairedException) {
            logcat(LogPriority.WARN, e)
            unpairPc.forget()
            failure(PhoneSyncResult.Error.Unpaired)
        } catch (e: WrongCertificateException) {
            logcat(LogPriority.ERROR, e)
            failure(PhoneSyncResult.Error.WrongCertificate)
        } catch (e: IOException) {
            logcat(LogPriority.WARN, e)
            failure(PhoneSyncResult.Error.NotReachable)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            failure(PhoneSyncResult.Error.Failed)
        }
        if (preferences.isPaired) {
            preferences.lastResult.set(result)
            if (result.error == null) preferences.lastSuccessAt.set(result.finishedAt)
        }
        result
    }

    private suspend fun round(
        transferImages: Boolean,
        otherVersionLabel: (OtherVersion) -> String,
    ): PhoneSyncResult {
        val hiddenMangaIds = getHiddenManga.awaitPrivate()
        val isFirstRound = !preferences.isFirstRoundDone.get()
        val phoneEntryAdds = latestEntryAdds(repository.getChanges(hiddenMangaIds).mapNotNull { it.record })

        var cursor = repository.getCursor()
        var received = 0
        var clockOffset = 0L
        do {
            val page = service.pull(cursor, now())
            clockOffset = page.serverTime - now()
            // The first round only adds and updates; the PC sends it no deletions anyway
            val records = if (isFirstRound) page.records.filterNot { it.deleted } else page.records
            addMissingEntries(records)
            val merge = merger(clockOffset, latestEntryAdds(records), phoneEntryAdds, otherVersionLabel)
            repository.store(records, page.cursor, hiddenMangaIds, merge)
            cursor = page.cursor
            received += records.size
        } while (page.more)

        val merge = merger(clockOffset, emptyMap(), phoneEntryAdds, otherVersionLabel)
        val progressWaiting = repository.storeWaiting(now() - MAX_WAITING.inWholeMilliseconds, hiddenMangaIds, merge)
        repository.prepareImages()

        var sent = 0
        val neededFiles = mutableSetOf<String>()
        val batches = repository.getChanges(hiddenMangaIds).chunked(PUSH_BATCH_SIZE)
        // The PC backs up and stops refusing deletions only after the phone's first push, so one is made even empty
        val pushes = if (isFirstRound && batches.isEmpty()) listOf(emptyList()) else batches
        pushes.forEach { changes ->
            val records = changes.mapNotNull { it.record }.filterNot { isFirstRound && it.deleted }
            if (records.isEmpty() && !isFirstRound) {
                repository.markSent(changes)
                return@forEach
            }
            val result = service.push(records, now(), cursor)
            // Forgotten first, so what the PC merged is stored over them, but not over what changed meanwhile
            repository.markSent(changes)
            result.refused.forEach { logcat(LogPriority.WARN) { "The PC refused ${it.record.data.key}: ${it.reason}" } }
            val pushMerge = merger(result.serverTime - now(), emptyMap(), emptyMap(), otherVersionLabel)
            repository.store(result.merged, result.cursor, hiddenMangaIds, pushMerge)
            cursor = result.cursor
            neededFiles += result.needFiles
            sent += records.size - result.refused.size
        }
        preferences.isFirstRoundDone.set(true)

        val images = if (transferImages) transferImages(neededFiles) else ImageCounts()
        return PhoneSyncResult(
            finishedAt = now(),
            received = received,
            sent = sent,
            imagesReceived = images.received,
            imagesSent = images.sent,
            imagesRejected = images.rejected,
            imagesWaiting = repository.getWantedImages().size,
            progressWaiting = progressWaiting,
        )
    }

    /**
     * Merges by the PC's clock, and gives the result back by the phone's, in which its changes are noted. A record the
     * phone changed too was changed on both sides since the last round.
     *
     * @param pcEntryAdds when the PC last added an entry to each category, by lower-case name, by the PC's clock.
     * @param phoneEntryAdds the same of the phone, by its own clock.
     */
    private fun merger(
        clockOffset: Long,
        pcEntryAdds: Map<String, Long>,
        phoneEntryAdds: Map<String, Long>,
        otherVersionLabel: (OtherVersion) -> String,
    ): (SyncRecord?, SyncRecord) -> Merged = { phone, pc ->
        val phoneOnPcClock = phone?.let { it.copy(updatedAt = it.updatedAt + clockOffset) }
        val category = (pc.data as? SyncData.Category)?.name?.lowercase()
        val context = SyncMergeContext(
            concurrent = true,
            pcLatestEntryAddedAt = category?.let { pcEntryAdds[it] },
            phoneLatestEntryAddedAt = category?.let { phoneEntryAdds[it] }?.plus(clockOffset),
            otherVersionLabel = otherVersionLabel,
        )
        val merged = mergeRecords(phoneOnPcClock, pc, context)
        merged.copy(record = merged.record.copy(updatedAt = merged.record.updatedAt - clockOffset))
    }

    /** When an entry was last added to each category, by its name in lower case. */
    private fun latestEntryAdds(records: List<SyncRecord>): Map<String, Long> {
        return records
            .filter { it.data is SyncData.EntryCategory && !it.deleted }
            .groupBy { (it.data as SyncData.EntryCategory).category.lowercase() }
            .mapValues { (_, adds) -> adds.maxOf { it.updatedAt } }
    }

    /** Entries only the PC has are added like a restored backup does, even when their source isn't installed. */
    private suspend fun addMissingEntries(records: List<SyncRecord>) {
        val entries = records.filterNot { it.deleted }.mapNotNull { it.data.entry }.distinctBy { it.key }
        if (entries.isEmpty()) return
        val existing = repository.getMangaIds(entries)
        val missing = entries.filter { it.key !in existing }
        if (missing.isEmpty()) return
        val _ = networkToLocalManga(
            missing.map { Manga.create().copy(source = it.sourceId, url = it.url, title = it.title) },
        )
    }

    /** Sends the files the PC waits for, then fetches those images here wait for. */
    private suspend fun transferImages(neededFiles: Set<String>): ImageCounts {
        var counts = ImageCounts()
        val missingOnPc = neededFiles + service.getMissingImages(repository.getImageHashes())
        missingOnPc.forEach { sha256 ->
            val bytes = repository.readImage(sha256) ?: return@forEach
            try {
                service.uploadImage(sha256, bytes)
            } catch (e: HttpException) {
                // Such as a file whose image the PC doesn't expect yet; the others still go
                logcat(LogPriority.WARN, e)
                return@forEach
            }
            counts = counts.copy(sent = counts.sent + 1)
        }
        repository.getWantedImages().forEach { sha256 ->
            val bytes = try {
                service.downloadImage(sha256)
            } catch (e: HttpException) {
                // The PC lost the file, which shouldn't keep the others from coming
                logcat(LogPriority.WARN, e)
                return@forEach
            }
            counts = if (bytes.isAcceptableImage(sha256)) {
                repository.storeImage(sha256, bytes)
                counts.copy(received = counts.received + 1)
            } else {
                logcat(LogPriority.WARN) { "Rejected the received image $sha256" }
                counts.copy(rejected = counts.rejected + 1)
            }
        }
        return counts
    }

    private fun failure(error: PhoneSyncResult.Error) = PhoneSyncResult(finishedAt = now(), error = error)

    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    private data class ImageCounts(val received: Int = 0, val sent: Int = 0, val rejected: Int = 0)

    companion object {
        private const val PUSH_BATCH_SIZE = 500
        private val MAX_WAITING = 365.days
    }
}
