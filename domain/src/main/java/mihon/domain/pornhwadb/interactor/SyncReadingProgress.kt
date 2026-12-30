package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class SyncReadingProgress(
    private val repository: SeriesDetailsRepository,
    private val service: PornhwaDbService,
    private val preferences: PornhwaDbPreferences,
) {

    /** Sends that the user read up to [chapterNumber], if they turned that on and the entry is matched with a series. */
    suspend fun await(mangaId: Long, chapterNumber: Double) {
        if (!preferences.syncReading.get() || preferences.apiKey.get().isBlank()) return
        val seriesId = repository.getByMangaId(mangaId)?.seriesId ?: return
        val update = getUpdate(service.getReadingProgress(seriesId), chapterNumber)
        if (update != null) send(seriesId, update)
        preferences.setSyncedChapter(seriesId, chapterNumber)
    }

    suspend fun getAllRemote(): Map<Long, ReadingProgress> = service.getAllReadingProgress()

    suspend fun send(seriesId: Long, progress: ReadingProgress) = service.setReadingProgress(seriesId, progress)

    /** What to send for having read up to [chapterNumber], or null when [remote] is already there or further. */
    fun getUpdate(remote: ReadingProgress?, chapterNumber: Double): ReadingProgress? {
        val chapter = chapterNumber.toInt()
        if (chapter < 0) return null
        if (remote == null) return ReadingProgress(ReadingStatus.Reading, chapter, preferences.syncPrivately.get())
        if (chapter <= (remote.currentChapter ?: 0)) return null

        val hasResumed = remote.status == ReadingStatus.PlanToRead || remote.status == ReadingStatus.OnHold
        return remote.copy(
            status = if (hasResumed) ReadingStatus.Reading else remote.status,
            currentChapter = chapter,
        )
    }

    /** What to send for having completed all chapters up to [lastChapter], or null when [remote] is already there. */
    fun getCompletion(remote: ReadingProgress?, lastChapter: Double): ReadingProgress? {
        val completed = ReadingProgress(
            status = ReadingStatus.Completed,
            currentChapter = maxOf(lastChapter.toInt(), remote?.currentChapter ?: 0),
            isPrivate = remote?.isPrivate ?: preferences.syncPrivately.get(),
        )
        return completed.takeIf { it != remote }
    }
}
