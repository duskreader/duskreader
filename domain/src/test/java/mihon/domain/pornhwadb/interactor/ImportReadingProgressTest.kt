package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterUpdate
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class ImportReadingProgressTest {

    private val manga = Manga.create().copy(id = MANGA_ID, favoriteAt = Clock.System.now())
    private val repository = FakeSeriesDetailsRepository()
    private val service = FakePornhwaDbService()
    private val preferences = PornhwaDbPreferences(InMemoryPreferenceStore()).apply {
        apiKey.set("key")
        importReading.set(true)
    }
    private val getChaptersByMangaId = mockk<GetChaptersByMangaId>()
    private val getLibraryManga = mockk<GetLibraryManga> {
        coEvery { await() } returns listOf(
            LibraryManga(
                manga = manga,
                categories = emptyList(),
                totalChapters = 5,
                readCount = 1,
                bookmarkCount = 0,
                latestUpload = null,
                chapterFetchedAt = null,
                lastRead = null,
            ),
        )
    }
    private val updates = slot<List<ChapterUpdate>>()
    private val updateChapter = mockk<UpdateChapter> { coEvery { awaitAll(capture(updates)) } returns Unit }
    private val importReadingProgress = ImportReadingProgress(
        getLibraryManga = getLibraryManga,
        getChaptersByMangaId = getChaptersByMangaId,
        updateChapter = updateChapter,
        repository = repository,
        service = service,
        preferences = preferences,
    )

    @Test
    fun `marks the chapters up to the one read elsewhere`() = runTest {
        setUp(remoteChapter = 3, chapter(1.0, read = true), chapter(2.0), chapter(2.5), chapter(3.0), chapter(4.0))

        importReadingProgress.await(manga) shouldBe 3

        updates.captured.map { it.id } shouldContainExactly listOf(20L, 25L, 30L)
        updates.captured.all { it.read == true } shouldBe true
    }

    @Test
    fun `leaves an entry alone that is further here`() = runTest {
        setUp(remoteChapter = 3, chapter(1.0), chapter(2.0), chapter(5.0, read = true))

        importReadingProgress.await(manga) shouldBe 0
        importReadingProgress.find().shouldBeEmpty()
    }

    @Test
    fun `skips chapters without a number and progress without a chapter`() = runTest {
        setUp(remoteChapter = 3, chapter(-1.0))
        importReadingProgress.await(manga) shouldBe 0

        setUp(remoteChapter = null, chapter(1.0))
        importReadingProgress.await(manga) shouldBe 0
    }

    @Test
    fun `does nothing on its own while turned off`() = runTest {
        setUp(remoteChapter = 3, chapter(1.0))
        preferences.importReading.set(false)

        importReadingProgress.await(manga) shouldBe 0
        importReadingProgress.awaitLibrary() shouldBe 0
        coVerify(exactly = 0) { updateChapter.awaitAll(any()) }

        // Comparing by hand still works
        importReadingProgress.find().map { it.remoteChapter } shouldContainExactly listOf(3)
    }

    @Test
    fun `asks for the library at most once an hour`() = runTest {
        setUp(remoteChapter = 3, chapter(1.0))
        val now = Clock.System.now()

        importReadingProgress.awaitLibrary(now) shouldBe 1
        setUp(remoteChapter = 4, chapter(1.0, read = true), chapter(4.0))
        importReadingProgress.awaitLibrary(now + 10.minutes) shouldBe 0
        importReadingProgress.awaitLibrary(now + 2.hours) shouldBe 1
    }

    @Test
    fun `leaves chapters unread that were marked as unread afterwards`() = runTest {
        setUp(remoteChapter = 3, chapter(1.0), chapter(2.0))
        importReadingProgress.await(manga) shouldBe 2

        // Still unread here, as if the user had marked them so, while the source added a chapter
        setUp(remoteChapter = 3, chapter(1.0), chapter(2.0), chapter(3.0))
        importReadingProgress.await(manga) shouldBe 1
        updates.captured.map { it.id } shouldContainExactly listOf(30L)
        importReadingProgress.await(manga) shouldBe 0
    }

    private suspend fun setUp(remoteChapter: Int?, vararg chapters: Chapter) {
        repository.upsert(MANGA_ID, seriesDetails(SERIES_ID, Clock.System.now()))
        service.progress[SERIES_ID] = ReadingProgress(ReadingStatus.Reading, remoteChapter, isPrivate = true)
        coEvery { getChaptersByMangaId.await(MANGA_ID) } returns chapters.toList()
    }

    private fun chapter(number: Double, read: Boolean = false): Chapter {
        return Chapter.create().copy(id = (number * 10).toLong(), number = number.toString(), read = read)
    }

    private companion object {
        const val MANGA_ID = 1L
        const val SERIES_ID = 596L
    }
}
