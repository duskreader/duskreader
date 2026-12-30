package mihon.feature.librarysync

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.interactor.SyncReadingProgress
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService
import mihon.domain.pornhwadb.service.RateLimitException
import org.junit.jupiter.api.Test
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LibrarySyncTest {

    private var excludedCategories = emptySet<String>()
    private val preferences = mockk<PornhwaDbPreferences> {
        every { uploadCategoriesExclude.get() } answers { excludedCategories }
        every { syncPrivately.get() } returns true
    }
    private val remote = mutableMapOf<Long, ReadingProgress>()
    private val sent = mutableListOf<Pair<Long, ReadingProgress>>()
    private val service = mockk<PornhwaDbService> {
        coEvery { getAllReadingProgress() } returns remote
        coEvery { setReadingProgress(any(), any()) } coAnswers {
            delay(1.seconds)
            sent += firstArg<Long>() to secondArg()
        }
    }

    // The manga ids are the ids of their series too
    private val librarySync = LibrarySync(
        getLibraryManga = mockk {
            coEvery { await() } returns listOf(
                libraryManga(1, readCount = 5, categories = listOf(1)),
                libraryManga(2, readCount = 5, categories = listOf(1, 2)),
                libraryManga(3, readCount = 0, categories = listOf(2)),
            )
        },
        getChaptersByMangaId = mockk {
            coEvery { await(any()) } returns List(10) {
                Chapter.create().copy(number = "${it + 1}", read = it < 5)
            }
        },
        getSeriesDetails = mockk {
            every { subscribe(any<Long>()) } answers {
                val id = firstArg<Long>()
                flowOf(mockk { every { seriesId } returns id })
            }
        },
        syncSeriesDetails = mockk(),
        syncReadingProgress = SyncReadingProgress(mockk(), service, preferences),
        preferences = preferences,
    )

    @Test
    fun `lists started entries that are in any chosen category`() = runTest {
        review().titles.map { it.seriesId } shouldContainExactly listOf(1L, 2L)

        excludedCategories = setOf("1")
        review().titles.map { it.seriesId } shouldContainExactly listOf(2L)
    }

    @Test
    fun `sends what was chosen for each entry`() = runTest {
        val _ = review()
        librarySync.choose(1, LibrarySync.Choice.Completed)
        upload()

        sent shouldContainExactly listOf(
            1L to ReadingProgress(ReadingStatus.Completed, 10, isPrivate = true),
            2L to ReadingProgress(ReadingStatus.Reading, 5, isPrivate = true),
        )
        librarySync.state.value shouldBe LibrarySync.State.Done(uploadedCount = 2, failedCount = 0)
    }

    @Test
    fun `leaves entries alone that are up to date unless completed`() = runTest {
        remote[1] = ReadingProgress(ReadingStatus.Reading, 5, isPrivate = false)
        remote[2] = ReadingProgress(ReadingStatus.Completed, 10, isPrivate = false)

        review().uploads shouldBe emptyList()
        librarySync.chooseAll(LibrarySync.Choice.ReadSoFar)
        (librarySync.state.value as LibrarySync.State.Review).uploads shouldBe emptyList()

        librarySync.chooseAll(LibrarySync.Choice.Completed)
        upload()
        sent shouldContainExactly listOf(1L to ReadingProgress(ReadingStatus.Completed, 10, isPrivate = false))
    }

    @Test
    fun `waits until the limit is over`() = runTest {
        val _ = review()
        coEvery { service.setReadingProgress(1, any()) } throws RateLimitException(40.minutes) andThen Unit
        upload()

        currentTime shouldBe (40.minutes + 1.seconds).inWholeMilliseconds
        librarySync.state.value shouldBe LibrarySync.State.Done(uploadedCount = 2, failedCount = 0)
    }

    @Test
    fun `goes on where it was stopped`() = runTest {
        val _ = review()
        librarySync.prepareUpload()
        val stopped = launch { librarySync.run() }
        advanceTimeBy(1.5.seconds)
        stopped.cancelAndJoin()
        librarySync.run()

        sent.map { it.first } shouldContainExactly listOf(1L, 2L)
        librarySync.state.value shouldBe LibrarySync.State.Done(uploadedCount = 2, failedCount = 0)
    }

    @Test
    fun `stops when cancelled`() = runTest {
        val _ = review()
        librarySync.prepareUpload()
        val running = launch { librarySync.run() }
        advanceTimeBy(1.5.seconds)
        librarySync.cancel()
        running.join()

        sent.map { it.first } shouldContainExactly listOf(1L)
        librarySync.state.value shouldBe LibrarySync.State.Done(uploadedCount = 1, failedCount = 0)
    }

    private suspend fun review(): LibrarySync.State.Review {
        librarySync.prepareFinding()
        librarySync.run()
        return librarySync.state.value as LibrarySync.State.Review
    }

    private suspend fun upload() {
        librarySync.prepareUpload()
        librarySync.run()
    }

    private fun libraryManga(id: Long, readCount: Long, categories: List<Long>) = LibraryManga(
        manga = Manga.create().copy(id = id),
        categories = categories,
        totalChapters = 10,
        readCount = readCount,
        bookmarkCount = 0,
        latestUpload = null,
        chapterFetchedAt = null,
        lastRead = null,
    )
}
