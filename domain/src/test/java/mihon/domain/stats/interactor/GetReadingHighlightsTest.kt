package mihon.domain.stats.interactor

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.stats.model.ReadChapter
import mihon.domain.stats.model.ReadManga
import mihon.domain.stats.model.ReadingHighlights
import mihon.domain.stats.model.ReadingHighlights.Named
import mihon.domain.stats.model.ReadingPeriod
import org.junit.jupiter.api.Test
import tachiyomi.domain.history.repository.HistoryRepository
import kotlin.time.Instant

class GetReadingHighlightsTest {

    private val now = Instant.parse("2026-05-10T12:00:00Z")

    private suspend fun getHighlights(
        chapters: List<ReadChapter>,
        manga: List<ReadManga> = emptyList(),
        details: Map<Long, SeriesDetails> = emptyMap(),
        hiddenIds: Set<Long> = emptySet(),
    ): Map<ReadingPeriod, ReadingHighlights> {
        val history = mockk<HistoryRepository> {
            coEvery { getReadChapters() } returns chapters
            coEvery { getReadManga() } returns manga
        }
        val seriesDetails = mockk<SeriesDetailsRepository> { every { getAllAsFlow() } returns flowOf(details) }
        val hiddenManga = mockk<GetHiddenManga> { coEvery { await() } returns hiddenIds }
        return GetReadingHighlights(history, seriesDetails, hiddenManga).await(now, TimeZone.UTC)
    }

    @Test
    fun `hidden entries are left out`() = runTest {
        val chapters = listOf(ReadChapter(1, 1, 1.0, null), ReadChapter(2, 2, 1.0, null))
        getHighlights(chapters, hiddenIds = setOf(2)).getValue(ReadingPeriod.AllTime).chapterCount shouldBe 1
    }

    @Test
    fun `nothing read has no highlights`() = runTest {
        getHighlights(emptyList()).values.toSet() shouldBe
            setOf(ReadingHighlights(0, emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun `chapters count in the period they were read`() = runTest {
        val highlights = getHighlights(
            listOf(
                ReadChapter(1, 1, 1.0, Instant.parse("2026-05-01T00:00:00Z")),
                ReadChapter(1, 2, 2.0, Instant.parse("2026-04-30T23:59:59Z")),
                ReadChapter(1, 3, 3.0, Instant.parse("2025-12-31T23:59:59Z")),
                ReadChapter(1, 4, 4.0, null),
            ),
        )

        highlights.mapValues { it.value.chapterCount } shouldBe
            mapOf(ReadingPeriod.Month to 1, ReadingPeriod.Year to 2, ReadingPeriod.AllTime to 4)
    }

    @Test
    fun `the same chapter of two scanlators counts once`() = runTest {
        val highlights = getHighlights(
            listOf(
                ReadChapter(1, 1, 1.0, null),
                ReadChapter(1, 2, 1.0, now),
                ReadChapter(2, 3, 1.0, null),
                ReadChapter(2, 4, -1.0, null),
                ReadChapter(2, 5, -1.0, null),
            ),
        )

        highlights.getValue(ReadingPeriod.Month).chapterCount shouldBe 1
        highlights.getValue(ReadingPeriod.AllTime).chapterCount shouldBe 4
    }

    @Test
    fun `names in another spelling count together`() = runTest {
        val highlights = getHighlights(
            chapters = listOf(
                ReadChapter(1, 1, 1.0, null),
                ReadChapter(1, 2, 2.0, null),
                ReadChapter(2, 3, 1.0, null),
                ReadChapter(3, 4, 1.0, null),
            ),
            manga = listOf(
                ReadManga(1, listOf("Slice of Life", "slice-of-life"), author = "Ana", artist = null),
                ReadManga(2, listOf("Slice of Life", "Action"), author = "Someone", artist = "Bo, ANA"),
                ReadManga(3, listOf("slice of life", ""), author = "Ana", artist = ""),
            ),
        ).getValue(ReadingPeriod.AllTime)

        highlights.tags shouldContainExactly listOf(Named("Slice of Life", 4), Named("Action", 1))
        highlights.artists shouldContainExactly listOf(Named("Ana", 4), Named("Bo", 1))
    }

    @Test
    fun `characters count for the read chapters they are in`() = runTest {
        val details = SeriesDetails(
            seriesId = 1,
            slug = "a",
            title = "A",
            hasGallery = false,
            characters = listOf(character(1), character(2), character(3)),
            scenes = listOf(scene(1.0, 3.0, 1, 2), scene(2.0, null, 1), scene(9.0, null, 3)),
            fetchedAt = now,
        )

        val highlights = getHighlights(
            chapters = listOf(1.0, 2.0, 4.0).mapIndexed { index, it -> ReadChapter(7, index.toLong(), it, null) } +
                ReadChapter(8, 9, 1.0, null),
            details = mapOf(7L to details),
        ).getValue(ReadingPeriod.AllTime)

        highlights.characters.map { it.character.id to it.chapterCount } shouldContainExactly listOf(1L to 2, 2L to 2)
        highlights.characters.map { it.mangaId }.toSet() shouldBe setOf(7L)
    }

    private fun character(id: Long) = SeriesCharacter(id, "Character $id", null, null, null)

    private fun scene(start: Double, end: Double?, vararg characterIds: Long) =
        SeriesScene(start.toLong(), start, end, null, emptyList(), characterIds.toList())
}
