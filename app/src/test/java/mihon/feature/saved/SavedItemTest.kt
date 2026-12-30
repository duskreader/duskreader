package mihon.feature.saved

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesScene
import mihon.domain.saved.model.BookmarkTarget
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.SavedData
import org.junit.jupiter.api.Test
import kotlin.time.Instant

class SavedItemTest {

    @Test
    fun `find a literal fragment in a note and show its matching line`() {
        val note = BookmarksViewModel.Note(7, "Sample", "First\nПример 50%_off\nLast")
        note.matchingText("РИМ") shouldBe "Пример 50%_off"
        note.matchingText("%_") shouldBe "Пример 50%_off"
        note.matchingText("fF\nL") shouldBe "Пример 50%_off\nLast"
        note.matchingText("") shouldBe note.text
        note.matchingText("missing") shouldBe null
        note.copy(text = "ordinary").matchingText("%") shouldBe null
        note.copy(text = "ordinary").matchingText("_") shouldBe null
    }

    private val scene = SeriesScene(5, 2.0, 4.0, null, emptyList(), emptyList())
    private val series = SeriesDetails(1, "slug", "Title", false, emptyList(), listOf(scene), Instant.DISTANT_PAST)

    @Test
    fun `a scene covers its chapters`() {
        scene.chapterNumbers shouldContainExactly listOf(2.0, 3.0, 4.0)
        scene.copy(chapterStart = 12.5, chapterEnd = 14.0).chapterNumbers shouldContainExactly listOf(12.5, 13.0, 14.0)
        scene.copy(chapterEnd = null).chapterNumbers shouldContainExactly listOf(2.0)
        (3.5 in scene) shouldBe true
        (4.5 in scene) shouldBe false
    }

    @Test
    fun `lists bookmarked chapters and scenes with the latest first`() {
        val data = SavedData(bookmarks = mapOf(BookmarkTarget(1, 2.0, 5) to setOf(1L)))
        val chapters = listOf(chapter(1.0, bookmark = true), chapter(2.0), chapter(9.0, bookmark = true))

        val items = getItems(data, chapters, includeUnbookmarked = false)

        items.map { it.title } shouldContainExactly listOf("Chapter 9.0", "Scene", "Chapter 1.0")
        items[1].chapterId shouldBe 2L
    }

    @Test
    fun `lists chapters with only a note or image when asked to`() {
        val data = SavedData(
            notes = mapOf(1.0 to "Note"),
            screenshots = mapOf(2.0 to listOf(ChapterScreenshot(1, 1, 2.0, "path"))),
        )
        val chapters = listOf(chapter(1.0), chapter(2.0), chapter(3.0))

        getItems(data, chapters, includeUnbookmarked = false) shouldBe emptyList()
        getItems(data, chapters, includeUnbookmarked = true).map { it.title } shouldContainExactly
            listOf("Chapter 2.0", "Chapter 1.0")
    }

    @Test
    fun `ignores the types of a chapter that is no longer bookmarked`() {
        val data = SavedData(bookmarks = mapOf(BookmarkTarget(1, 1.0) to setOf(3L)))

        chapter(1.0).toSavedItem(1, data, series).typeIds shouldBe emptySet()
        chapter(1.0, bookmark = true).toSavedItem(1, data, series).typeIds shouldBe setOf(3L)
    }

    private fun getItems(data: SavedData, chapters: List<SavedItemChapter>, includeUnbookmarked: Boolean) =
        getSavedItems(1, data, chapters, series, { "Scene" }, includeUnbookmarked)

    private fun chapter(number: Double, bookmark: Boolean = false) =
        SavedItemChapter(number.toLong(), "Chapter $number", number, read = false, bookmark = bookmark)
}
