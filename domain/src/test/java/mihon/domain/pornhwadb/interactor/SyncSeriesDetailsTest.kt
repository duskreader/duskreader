package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.SeriesSearchResult
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

class SyncSeriesDetailsTest {

    private val repository = FakeSeriesDetailsRepository()
    private val service = FakePornhwaDbService()
    private val syncSeriesDetails = SyncSeriesDetails(repository, service)

    @Test
    fun `matches a title regardless of case and punctuation`() = runTest {
        service.results = listOf(result(1, "Other"), result(596, "100% Personal"))

        syncSeriesDetails.await(manga("100% PERSONAL!"), force = false) shouldBe true

        repository.getByMangaId(MANGA_ID)?.seriesId shouldBe 596
    }

    @Test
    fun `matches an alternative title`() = runTest {
        service.results = listOf(result(1, "Hidden Motive"), result(596, "100% Personal"))
        service.alternativeTitles[596] = listOf("A Hidden Motive")

        syncSeriesDetails.await(manga("A Hidden Motive"), force = false) shouldBe true

        repository.getByMangaId(MANGA_ID)?.seriesId shouldBe 596
    }

    @Test
    fun `ignores notes in brackets`() = runTest {
        service.results = listOf(result(596, "100% Personal"))

        syncSeriesDetails.await(manga("100% Personal (Uncensored) [Official]"), force = false) shouldBe true

        service.lastQuery shouldBe "100% Personal"
    }

    @Test
    fun `matches a title listed with the other apostrophe`() = runTest {
        service.resultsByQuery = mapOf("The Baker’s Son" to listOf(result(596, "The Baker’s Son")))

        syncSeriesDetails.await(manga("The Baker's Son"), force = false) shouldBe true

        repository.getByMangaId(MANGA_ID)?.seriesId shouldBe 596
    }

    @Test
    fun `leaves a title that is only similar unmatched`() = runTest {
        service.results = listOf(result(596, "100% Personal Season 2"))

        syncSeriesDetails.await(manga("100% Personal"), force = false) shouldBe false

        repository.getByMangaId(MANGA_ID) shouldBe null
    }

    @Test
    fun `leaves a title that several series share unmatched`() = runTest {
        service.results = listOf(result(1, "Secret"), result(2, "Secret"))

        syncSeriesDetails.await(manga("Secret"), force = false) shouldBe false
    }

    @Test
    fun `keeps recent details unless forced`() = runTest {
        repository.upsert(MANGA_ID, seriesDetails(596, Clock.System.now() - 1.days))

        syncSeriesDetails.await(manga("Title"), force = false) shouldBe true
        service.detailsRequests shouldBe 0

        syncSeriesDetails.await(manga("Title"), force = true) shouldBe true
        service.detailsRequests shouldBe 1
    }

    @Test
    fun `refreshes old details of the matched series without searching`() = runTest {
        repository.upsert(MANGA_ID, seriesDetails(596, Clock.System.now() - 8.days))

        syncSeriesDetails.await(manga("Title"), force = false) shouldBe true

        service.detailsRequests shouldBe 1
        service.lastQuery shouldBe null
    }

    private fun manga(title: String) = Manga.create().copy(id = MANGA_ID, title = title)

    private fun result(id: Long, title: String) = SeriesSearchResult(id, title)

    private companion object {
        const val MANGA_ID = 1L
    }
}
