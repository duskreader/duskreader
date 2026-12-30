package mihon.domain.pornhwadb.interactor

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.first
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * Marks the chapters as read that the user read elsewhere, going by their Pornhwa Database library. The furthest progress
 * wins, so nothing is ever marked as unread, and an entry that is further here is left alone.
 */
@Inject
class ImportReadingProgress(
    private val getLibraryManga: GetLibraryManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val updateChapter: UpdateChapter,
    private val repository: SeriesDetailsRepository,
    private val service: PornhwaDbService,
    private val preferences: PornhwaDbPreferences,
) {

    /** Finds the library entries that are further on Pornhwa Database. */
    suspend fun find(): List<ReadElsewhere> {
        val progress = service.getAllReadingProgress()
        val seriesIds = repository.getSeriesIdsAsFlow().first()
        return getLibraryManga.await()
            .filter { it.unreadCount > 0 }
            .mapNotNull { item ->
                val remoteChapter = progress[seriesIds[item.id]]?.currentChapter ?: return@mapNotNull null
                getReadElsewhere(item.manga, remoteChapter)
            }
    }

    // The chapters aren't sent back, since only what Pornhwa Database already knows is marked
    suspend fun apply(entries: List<ReadElsewhere>) {
        updateChapter.awaitAll(entries.flatMap { it.chapters }.map { ChapterUpdate(it.id) { read = true } })
    }

    /**
     * Does it for the whole library when the user turned that on, unless it was done a short while ago.
     *
     * @return the number of entries that changed.
     */
    suspend fun awaitLibrary(now: Instant = Clock.System.now()): Int {
        if (!isEnabled()) return 0
        val lastImport = Instant.fromEpochMilliseconds(preferences.lastImport.get())
        if (now - lastImport < MIN_INTERVAL) return 0
        val progress = service.getAllReadingProgress()
        val seriesIds = repository.getSeriesIdsAsFlow().first()
        val changedCount = getLibraryManga.await().count { item ->
            val seriesId = seriesIds[item.id] ?: return@count false
            val remoteChapter = progress[seriesId]?.currentChapter ?: return@count false
            importNew(item.manga, seriesId, remoteChapter) > 0
        }
        preferences.lastImport.set(now.toEpochMilliseconds())
        return changedCount
    }

    /**
     * Does it for an entry when the user turned that on.
     *
     * @return the number of chapters that were marked as read.
     */
    suspend fun await(manga: Manga): Int {
        if (!isEnabled() || !manga.favorite) return 0
        val seriesId = repository.getByMangaId(manga.id)?.seriesId ?: return 0
        val remoteChapter = service.getReadingProgress(seriesId)?.currentChapter ?: return 0
        return importNew(manga, seriesId, remoteChapter)
    }

    /** Leaves out what was read both here and there before, so that marking it as unread here lasts. */
    private suspend fun importNew(manga: Manga, seriesId: Long, remoteChapter: Int): Int {
        val syncedChapter = preferences.syncedChapters.get()[seriesId]
        if (syncedChapter != null && syncedChapter >= remoteChapter) return 0

        val chapters = getReadElsewhere(manga, remoteChapter)?.chapters.orEmpty()
            .filter { syncedChapter == null || it.chapterNumber > syncedChapter }
        if (chapters.isNotEmpty()) updateChapter.awaitAll(chapters.map { ChapterUpdate(it.id) { read = true } })

        // Chapters that the source adds later are still to be marked
        val lastReached = getChaptersByMangaId.await(manga.id)
            .filter { it.isRecognizedNumber && it.chapterNumber <= remoteChapter }
            .maxOfOrNull { it.chapterNumber }
        if (lastReached != null) preferences.setSyncedChapter(seriesId, lastReached)
        return chapters.size
    }

    private fun isEnabled() = preferences.importReading.get() && preferences.apiKey.get().isNotBlank()

    private suspend fun getReadElsewhere(manga: Manga, remoteChapter: Int): ReadElsewhere? {
        val chapters = getChaptersByMangaId.await(manga.id).filter { it.isRecognizedNumber }
        val localChapter = chapters.filter { it.read }.maxOfOrNull { it.chapterNumber }
        if (localChapter != null && localChapter >= remoteChapter) return null

        val chaptersToMark = chapters.filter { !it.read && it.chapterNumber <= remoteChapter }
        if (chaptersToMark.isEmpty()) return null
        return ReadElsewhere(manga, localChapter, remoteChapter, chaptersToMark)
    }

    companion object {
        private val MIN_INTERVAL = 1.hours
    }
}

/**
 * @param localChapter the latest chapter read here, or null when none is.
 * @param remoteChapter the latest chapter read according to Pornhwa Database.
 * @param chapters the chapters to mark as read. Can be fewer than were read, since not all of them have to be here.
 */
@Immutable
data class ReadElsewhere(
    val manga: Manga,
    val localChapter: Double?,
    val remoteChapter: Int,
    val chapters: List<Chapter>,
)
