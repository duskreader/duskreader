package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class GetGalleryTitlesTest {

    private val service = FakePornhwaDbService().apply {
        results = listOf(SeriesSearchResult(596, "100% Personal"))
    }
    private val preferences = PornhwaDbPreferences(InMemoryPreferenceStore())
    private val getGalleryTitles = GetGalleryTitles(service, preferences)

    @Test
    fun `finds titles however a source writes them`() = runTest {
        preferences.apiKey.set("key")

        val titles = getGalleryTitles.await()

        ("100% personal (Uncensored)" in titles) shouldBe true
        ("Personal" in titles) shouldBe false
        ("" in titles) shouldBe false
    }

    @Test
    fun `is empty without an API key`() = runTest {
        getGalleryTitles.await().isEmpty shouldBe true
    }
}
