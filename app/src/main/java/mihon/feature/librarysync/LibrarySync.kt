package mihon.feature.librarysync

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.domain.pornhwadb.interactor.GetSeriesDetails
import mihon.domain.pornhwadb.interactor.SyncReadingProgress
import mihon.domain.pornhwadb.interactor.SyncSeriesDetails
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.RateLimitException
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Uploads the reading progress of the library, after the user chose what to send. It outlives the screen, so that
 * [LibrarySyncWorker] can run it in the background.
 */
@Inject
@SingleIn(AppScope::class)
class LibrarySync(
    private val getLibraryManga: GetLibraryManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val getSeriesDetails: GetSeriesDetails,
    private val syncSeriesDetails: SyncSeriesDetails,
    private val syncReadingProgress: SyncReadingProgress,
    private val preferences: PornhwaDbPreferences,
) {

    val state: StateFlow<State>
        field = MutableStateFlow<State>(State.Categories)

    private var job: Job? = null

    fun prepareFinding() {
        state.value = State.Finding(0, 0)
    }

    fun prepareUpload() {
        val review = state.value as? State.Review ?: return
        state.value = State.Uploading(review.uploads)
    }

    fun reset() {
        state.value = State.Categories
    }

    fun choose(seriesId: Long, choice: Choice) = updateTitles { if (it.seriesId == seriesId) it.choose(choice) else it }

    fun chooseAll(choice: Choice) = updateTitles { it.choose(choice) }

    /** Does what was prepared. When this is stopped from outside, the next call goes on with it. */
    suspend fun run() = coroutineScope {
        job = launch {
            when (val current = state.value) {
                is State.Finding -> findMatches()
                is State.Uploading -> upload(current)
                else -> {}
            }
        }
    }

    suspend fun cancel() {
        job?.cancelAndJoin()
        state.update {
            when (it) {
                is State.Finding -> State.Categories
                is State.Uploading -> State.Done(it.uploadedCount, it.failedCount)
                else -> it
            }
        }
    }

    private suspend fun findMatches() {
        try {
            val excludedCategories = preferences.uploadCategoriesExclude.get()
            val readManga = getLibraryManga.await()
                .filter { it.hasStarted && it.isIn(excludedCategories) }
                .map { it.manga }
            // Asked for first, so a rejected API key stops this before any title is sent
            val remote = retrying { syncReadingProgress.getAllRemote() }

            val matches = mutableMapOf<Long, MutableList<Manga>>()
            var unmatchedCount = 0
            readManga.forEachIndexed { index, manga ->
                state.value = State.Finding(index + 1, readManga.size)
                val seriesId = findSeriesId(manga)
                if (seriesId == null) {
                    unmatchedCount++
                } else {
                    matches.getOrPut(seriesId, ::mutableListOf) += manga
                }
            }
            state.value = State.Review(
                titles = matches
                    .mapNotNull { (seriesId, entries) -> getTitle(seriesId, entries, remote[seriesId]) }
                    .sortedBy { it.readSoFar == null },
                unmatchedCount = unmatchedCount,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            state.value = State.Failed(e)
        }
    }

    private suspend fun findSeriesId(manga: Manga): Long? {
        val stored = getSeriesDetails.subscribe(manga.id).first()
        if (stored != null) return stored.seriesId
        try {
            val _ = retrying { syncSeriesDetails.await(manga, force = false) }
        } catch (e: HttpException) {
            // One title the API can't handle shouldn't stop all others
            logcat(LogPriority.WARN, e)
        }
        return getSeriesDetails.subscribe(manga.id).first()?.seriesId
    }

    /** @param entries the library entries of the series, which can be there from several sources. */
    private suspend fun getTitle(seriesId: Long, entries: List<Manga>, remote: ReadingProgress?): Title? {
        val chapters = entries.flatMap { getChaptersByMangaId.await(it.id) }.filter { it.isRecognizedNumber }
        val lastChapter = chapters.maxOfOrNull { it.chapterNumber } ?: return null
        val lastRead = chapters.filter { it.read }.maxOfOrNull { it.chapterNumber } ?: return null
        val readSoFar = syncReadingProgress.getUpdate(remote, lastRead)
        val completed = syncReadingProgress.getCompletion(remote, lastChapter)
        if (readSoFar == null && completed == null) return null
        return Title(
            manga = entries.first(),
            seriesId = seriesId,
            remoteChapter = remote?.currentChapter,
            readChapter = lastRead.toInt(),
            lastChapter = lastChapter.toInt(),
            readSoFar = readSoFar,
            completed = completed,
            choice = if (readSoFar != null) Choice.ReadSoFar else Choice.None,
        )
    }

    private suspend fun upload(start: State.Uploading) {
        var progress = start
        while (progress.current < progress.uploads.size) {
            val upload = progress.uploads[progress.current]
            progress = try {
                retrying { syncReadingProgress.send(upload.seriesId, upload.progress) }
                progress.copy(uploadedCount = progress.uploadedCount + 1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                progress.copy(failedCount = progress.failedCount + 1)
            }
            state.value = progress
        }
        state.value = State.Done(progress.uploadedCount, progress.failedCount)
    }

    private suspend fun <T> retrying(block: suspend () -> T): T {
        repeat(MAX_ATTEMPTS - 1) {
            try {
                return block()
            } catch (e: IOException) {
                val wait = if (e is RateLimitException) e.retryAfter else CONNECTION_RETRY_DELAY
                // The limit per minute is reached all the time, only the one per hour is worth telling
                if (wait > 1.minutes) setUploadPause(Clock.System.now() + wait)
                delay(wait)
                setUploadPause(null)
            }
        }
        return block()
    }

    private fun setUploadPause(pausedUntil: Instant?) {
        state.update { if (it is State.Uploading) it.copy(pausedUntil = pausedUntil) else it }
    }

    private fun updateTitles(transform: (Title) -> Title) {
        state.update { if (it is State.Review) it.copy(titles = it.titles.map(transform)) else it }
    }

    enum class Choice { Completed, ReadSoFar, None }

    data class Upload(val seriesId: Long, val progress: ReadingProgress)

    /**
     * @param readSoFar what [Choice.ReadSoFar] sends, or null when the user's library there is already up to date.
     * @param completed what [Choice.Completed] sends, or null when the series is already completed there.
     */
    @Immutable
    data class Title(
        val manga: Manga,
        val seriesId: Long,
        val remoteChapter: Int?,
        val readChapter: Int,
        val lastChapter: Int,
        val readSoFar: ReadingProgress?,
        val completed: ReadingProgress?,
        val choice: Choice,
    ) {
        val choices = Choice.entries.filter { it == Choice.None || getProgress(it) != null }
        val upload = getProgress(choice)?.let { Upload(seriesId, it) }

        /** Chooses to send nothing when there is nothing to send for [newChoice]. */
        fun choose(newChoice: Choice) = copy(choice = if (newChoice in choices) newChoice else Choice.None)

        private fun getProgress(choice: Choice): ReadingProgress? = when (choice) {
            Choice.Completed -> completed
            Choice.ReadSoFar -> readSoFar
            Choice.None -> null
        }
    }

    @Immutable
    sealed interface State {
        data object Categories : State
        data class Finding(val current: Int, val total: Int) : State
        data class Review(val titles: List<Title>, val unmatchedCount: Int) : State {
            val uploads = titles.mapNotNull { it.upload }
        }
        data class Uploading(
            val uploads: List<Upload>,
            val uploadedCount: Int = 0,
            val failedCount: Int = 0,
            val pausedUntil: Instant? = null,
        ) : State {
            val current = uploadedCount + failedCount
        }
        data class Done(val uploadedCount: Int, val failedCount: Int) : State
        data class Failed(val error: Exception) : State
    }

    companion object {
        private const val MAX_ATTEMPTS = 5
        private val CONNECTION_RETRY_DELAY = 10.seconds
    }
}

internal fun LibraryManga.isIn(excludedCategories: Set<String>): Boolean {
    return categories.any { it.toString() !in excludedCategories }
}
