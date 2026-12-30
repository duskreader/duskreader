package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.SeriesSearchResult
import org.junit.jupiter.api.Test

class SearchSeriesTest {

    private val service = FakePornhwaDbService()
    private val searchSeries = SearchSeries(service)
    private val series = listOf(SeriesSearchResult(596, "The Night Ferry"))

    @Test
    fun `searches the whole title first`() = runTest {
        service.results = series

        searchSeries.await("The Night Ferry (Official)") shouldBe series

        service.lastQuery shouldBe "The Night Ferry"
    }

    @Test
    fun `finds a title with extra words`() = runTest {
        service.resultsByQuery = mapOf("The Night" to series)

        searchSeries.await("The Night Ferry Uncut") shouldBe series
    }

    @Test
    fun `finds a title whose start differs`() = runTest {
        service.resultsByQuery = mapOf("Night Ferry" to series)

        searchSeries.await("A Certain Night Ferry") shouldBe series
    }

    @Test
    fun `finds a title listed with the other apostrophe`() = runTest {
        service.resultsByQuery = mapOf("Ferry’s End" to series)

        searchSeries.await("Ferry's End") shouldBe series
    }

    @Test
    fun `lists the closest titles first`() = runTest {
        val other = SeriesSearchResult(1, "The Night Train")
        val closest = SeriesSearchResult(2, "The Night Ferry’s Last Crossing")
        service.resultsByQuery = mapOf("The Night" to listOf(other, closest))

        searchSeries.await("The Night Ferry's Last Crossing Uncut") shouldBe listOf(closest, other)
    }

    @Test
    fun `finds nothing when no part of the title is listed`() = runTest {
        service.resultsByQuery = emptyMap()

        searchSeries.await("Something Else") shouldBe emptyList()
    }
}
