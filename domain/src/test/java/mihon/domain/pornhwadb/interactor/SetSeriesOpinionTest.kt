package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesOpinion
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class SetSeriesOpinionTest {

    private val service = FakePornhwaDbService()
    private val preferences = PornhwaDbPreferences(InMemoryPreferenceStore())
    private val getSeriesOpinion = GetSeriesOpinion(service)
    private val setSeriesOpinion = SetSeriesOpinion(service, preferences)

    @Test
    fun `rates and favorites a series and takes it back`() = runTest {
        setSeriesOpinion.awaitAdd(SERIES_ID, ReadingStatus.Reading)
        val _ = setSeriesOpinion.awaitRating(SERIES_ID, 4.5)
        setSeriesOpinion.awaitFavorite(SERIES_ID, true)
        getSeriesOpinion.await(SERIES_ID) shouldBe
            SeriesOpinion(ReadingStatus.Reading, SeriesRating(4.5, isPending = false), isFavorite = true)

        val _ = setSeriesOpinion.awaitRating(SERIES_ID, null)
        setSeriesOpinion.awaitFavorite(SERIES_ID, false)
        getSeriesOpinion.await(SERIES_ID) shouldBe
            SeriesOpinion(ReadingStatus.Reading, SeriesRating(null, isPending = false), isFavorite = false)
    }

    @Test
    fun `adds a series the way the user wants, but keeps one that is there`() = runTest {
        preferences.syncPrivately.set(true)
        setSeriesOpinion.awaitAdd(SERIES_ID, ReadingStatus.PlanToRead)
        service.progress[SERIES_ID] shouldBe ReadingProgress(ReadingStatus.PlanToRead, null, isPrivate = true)

        val progress = ReadingProgress(ReadingStatus.Reading, 12, isPrivate = false)
        service.progress[SERIES_ID] = progress
        setSeriesOpinion.awaitAdd(SERIES_ID, ReadingStatus.Completed)
        service.progress[SERIES_ID] shouldBe progress
    }

    private companion object {
        const val SERIES_ID = 596L
    }
}
