package mihon.feature.librarysync

import io.kotest.assertions.throwables.shouldThrow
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
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class LibrarySyncTest {

    private var privateIds = emptySet<Long>()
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

    private val matches = mutableMapOf(1L to 1L, 2L to 2L)

    private val librarySync = LibrarySync(
        getLibraryManga = mockk {
            coEvery { await() } returns listOf(
                libraryManga(1, readCount = 5, categories = listOf(1)),
                libraryManga(2, readCount = 5, categories = listOf(1, 2)),
                libraryManga(3, readCount = 0, categories = listOf(2)),
            )
        },
        getHiddenManga = mockk { coEvery { awaitPrivate() } answers { privateIds } },
        getChaptersByMangaId = mockk {
            coEvery { await(any()) } returns List(10) {
                Chapter.create().copy(number = "${it + 1}", read = it < 5)
            }
        },
        getSeriesDetails = mockk {
            every { subscribe(any<Long>()) } answers {
                val id = matches[firstArg()]
                flowOf(
                    id?.let {
                        mockk {
                            every { seriesId } returns it
                            every { title } returns "Series $it"
                        }
                    },
                )
            }
        },
        syncSeriesDetails = mockk {
            coEvery { await(any(), any()) } returns false
            coEvery { link(any(), any()) } coAnswers {
                delay(1.seconds)
                if (secondArg<Long>() == BROKEN_SERIES) throw IOException()
                matches[firstArg()] = secondArg()
            }
        },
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
    fun `leaves out private entries`() = runTest {
        privateIds = setOf(1L)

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

    @Test
    fun `uploads to the series picked for a wrong match`() = runTest {
        librarySync.match(review().titles.first { it.seriesId == 1L }.entries, seriesId = 7)
        upload()

        sent.map { it.first } shouldContainExactly listOf(7L, 2L)
    }

    @Test
    fun `adds an unmatched entry once its series is picked`() = runTest {
        matches -= 1
        val review = review()
        review.titles.map { it.seriesId } shouldContainExactly listOf(2L)
        librarySync.match(review.unmatched, seriesId = 7)

        val matched = librarySync.state.value as LibrarySync.State.Review
        matched.titles.map { it.seriesTitle } shouldContainExactly listOf("Series 7", "Series 2")
        matched.unmatched shouldBe emptyList()
    }

    @Test
    fun `joins entries matched with the same series`() = runTest {
        matches -= 1
        librarySync.match(review().unmatched, seriesId = 2)

        val title = (librarySync.state.value as LibrarySync.State.Review).titles.single()
        title.entries.map { it.id } shouldContainExactly listOf(2L, 1L)
    }

    @Test
    fun `keeps a corrected entry in its place`() = runTest {
        librarySync.match(review().titles.last().entries, seriesId = 7)

        val titles = (librarySync.state.value as LibrarySync.State.Review).titles
        titles.map { it.seriesId } shouldContainExactly listOf(1L, 7L)
    }

    @Test
    fun `uploads nothing while a match is being changed`() = runTest {
        val title = review().titles.first()
        val matching = launch { librarySync.match(title.entries, seriesId = 7) }
        advanceTimeBy(0.5.seconds)
        upload()
        sent shouldBe emptyList()

        matching.join()
        (librarySync.state.value as LibrarySync.State.Review).isMatching shouldBe false
    }

    @Test
    fun `keeps the list when a match can't be changed`() = runTest {
        val review = review()
        shouldThrow<IOException> { librarySync.match(review.titles.first().entries, BROKEN_SERIES) }

        librarySync.state.value shouldBe review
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

    private companion object {
        const val BROKEN_SERIES = 99L
    }
}
