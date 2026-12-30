package mihon.feature.saved

import eu.kanade.domain.ui.BookmarkSort
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.SavedData
import mihon.feature.saved.components.FILTER_NOTES
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.MangaCover
import kotlin.time.Instant

class BookmarkGroupTest {

    private val ferry = group(
        id = 1,
        title = "The Night Ferry",
        chapters = listOf(chapter(1, bookmark = true), chapter(2), chapter(3, bookmark = true)),
        data = SavedData(
            bookmarks = mapOf(BookmarkTarget(1, 1.0) to setOf(4L)),
            notes = mapOf(2.0 to "The harbour, 50%_off"),
        ),
        character = "Mina Seo",
        lastRead = Instant.fromEpochSeconds(10),
    )
    private val lanterns = group(
        id = 2,
        title = "Paper Lanterns",
        chapters = listOf(chapter(7, bookmark = true)),
        lastRead = Instant.fromEpochSeconds(20),
    )
    private val noteOnly = group(id = 3, title = "Room 304", note = "Ask Mina about it")
    private val groups = listOf(lanterns, noteOnly, ferry)

    @Test
    fun `lists only bookmarks when nothing is searched for`() {
        groups.search("", null).map { it.mangaId to it.count } shouldContainExactly listOf(2L to 1, 1L to 2)
    }

    @Test
    fun `finds titles, chapters, characters and notes in any case`() {
        find("night f") shouldContainExactly listOf("Chapter 3", "Chapter 1")
        find("CHAPTER 7") shouldContainExactly listOf("Chapter 7")
        find("harbour") shouldContainExactly listOf("Chapter 2")
        find("%_") shouldContainExactly listOf("Chapter 2")
        find("seo") shouldContainExactly listOf("Chapter 1")
        find("missing").shouldBeEmpty()
    }

    @Test
    fun `finds the notes of entries without bookmarks`() {
        val results = groups.search("mina", null)

        results.map { it.mangaId } shouldContainExactly listOf(3L, 1L)
        results.first().note shouldBe "Ask Mina about it"
        results.last().note shouldBe null
    }

    @Test
    fun `combines the search with the filter`() {
        groups.search("", 4).flatMap { it.items }.map { it.title } shouldContainExactly listOf("Chapter 1")
        groups.search("lanterns", 4).shouldBeEmpty()
        groups.search("", FILTER_NOTES).map { it.mangaId to it.count } shouldContainExactly listOf(3L to 1, 1L to 1)
    }

    @Test
    fun `sorts entries`() {
        groups.sortedWith(BookmarkSort.LastRead).map { it.mangaId } shouldContainExactly listOf(2L, 1L, 3L)
        groups.sortedWith(BookmarkSort.Title).map { it.mangaId } shouldContainExactly listOf(2L, 3L, 1L)
        groups.sortedWith(BookmarkSort.Count).map { it.mangaId } shouldContainExactly listOf(1L, 2L, 3L)
    }

    private fun find(query: String) = groups.search(query, null).flatMap { it.items }.map { it.title }

    /** Its character is in the first chapter. */
    private fun group(
        id: Long,
        title: String,
        chapters: List<SavedItemChapter> = emptyList(),
        data: SavedData = SavedData(),
        character: String? = null,
        note: String? = null,
        lastRead: Instant? = null,
    ): BookmarkGroup {
        val series = character?.let {
            SeriesDetails(
                seriesId = id,
                slug = "slug",
                title = title,
                hasGallery = false,
                characters = listOf(SeriesCharacter(CHARACTER_ID, it, null, null, null)),
                scenes = listOf(SeriesScene(5, 1.0, null, null, emptyList(), listOf(CHARACTER_ID))),
                fetchedAt = Instant.DISTANT_PAST,
            )
        }
        val cover = MangaCover(id, 0, true, null, null)
        return BookmarksViewModel.Entry(title, cover, chapters, series, note, lastRead).toGroup(data) { "Scene" }
    }

    private fun chapter(number: Int, bookmark: Boolean = false) =
        SavedItemChapter(number.toLong(), "Chapter $number", number.toDouble(), read = false, bookmark = bookmark)
}

private const val CHARACTER_ID = 9L
