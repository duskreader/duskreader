package mihon.feature.images

import io.kotest.matchers.shouldBe
import mihon.domain.saved.model.ChapterScreenshot
import org.junit.jupiter.api.Test

class ImageSeriesTest {

    private val old = series(id = 1, title = "banana", imageIds = listOf(3, 2, 1))
    private val new = series(id = 2, title = "Apple", imageIds = listOf(9))
    private val empty = series(id = 3, title = "Cherry", imageIds = emptyList())
    private val all = listOf(empty, old, new)

    @Test
    fun `series are sorted by their images or title`() {
        all.sortSeries(SeriesSort.LatestImage, emptySet()) shouldBe listOf(new, old, empty)
        all.sortSeries(SeriesSort.MostImages, emptySet()) shouldBe listOf(old, new, empty)
        all.sortSeries(SeriesSort.Title, emptySet()) shouldBe listOf(new, old, empty)
    }

    @Test
    fun `pinned series come first`() {
        all.sortSeries(SeriesSort.LatestImage, setOf("3")) shouldBe listOf(empty, new, old)
    }

    @Test
    fun `series are found by any of their titles`() {
        val series = old.copy(altTitles = listOf("Yellow Fruit"))
        series.matches("NAN") shouldBe true
        series.matches("fruit") shouldBe true
        series.matches("apple") shouldBe false
    }

    @Test
    fun `imported images can count up from the first page`() {
        val destination = ImageDestination(mangaId = 1, chapterNumber = 2.0, firstPage = 5, countsUp = true)
        destination.getPosition(0)?.page shouldBe 4
        destination.getPosition(3)?.page shouldBe 7
        destination.copy(countsUp = false).getPosition(3)?.page shouldBe 4
        destination.copy(firstPage = null).getPosition(3) shouldBe null
    }

    private fun series(id: Long, title: String, imageIds: List<Long>) = ImageSeries(
        mangaId = id,
        title = title,
        altTitles = emptyList(),
        cover = null,
        categoryIds = emptySet(),
        images = imageIds.map { ChapterScreenshot(it, id, 1.0, "$it.jpg") },
    )
}
