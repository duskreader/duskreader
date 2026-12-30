package mihon.domain.pornhwadb.interactor

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import kotlin.time.Clock

class SyncReadingProgressTest {

    private val repository = FakeSeriesDetailsRepository()
    private val service = FakePornhwaDbService()
    private val preferences = PornhwaDbPreferences(InMemoryPreferenceStore()).apply {
        apiKey.set("key")
        syncReading.set(true)
    }
    private val syncReadingProgress = SyncReadingProgress(repository, service, preferences)

    @Test
    fun `adds a series privately`() = runTest {
        match()

        syncReadingProgress.await(MANGA_ID, 12.5)

        service.progress[SERIES_ID] shouldBe ReadingProgress(ReadingStatus.Reading, 12, isPrivate = true)
    }

    @Test
    fun `sends nothing while turned off`() = runTest {
        match()
        preferences.syncReading.set(false)

        syncReadingProgress.await(MANGA_ID, 12.0)

        service.progress shouldBe emptyMap()
    }

    @Test
    fun `sends nothing for an entry without a match`() = runTest {
        syncReadingProgress.await(MANGA_ID, 12.0)

        service.progress shouldBe emptyMap()
    }

    @Test
    fun `never lowers the chapter`() = runTest {
        match()
        val remote = ReadingProgress(ReadingStatus.Reading, 40, isPrivate = false)
        service.progress[SERIES_ID] = remote

        syncReadingProgress.await(MANGA_ID, 12.0)

        service.progress[SERIES_ID] shouldBe remote
    }

    @Test
    fun `keeps the visibility and a finished status`() = runTest {
        match()
        service.progress[SERIES_ID] = ReadingProgress(ReadingStatus.Completed, 40, isPrivate = false)

        syncReadingProgress.await(MANGA_ID, 41.0)

        service.progress[SERIES_ID] shouldBe ReadingProgress(ReadingStatus.Completed, 41, isPrivate = false)
    }

    @Test
    fun `starts a series that was planned`() = runTest {
        match()
        service.progress[SERIES_ID] = ReadingProgress(ReadingStatus.PlanToRead, null, isPrivate = false)

        syncReadingProgress.await(MANGA_ID, 1.0)

        service.progress[SERIES_ID] shouldBe ReadingProgress(ReadingStatus.Reading, 1, isPrivate = false)
    }

    private suspend fun match() = repository.upsert(MANGA_ID, seriesDetails(SERIES_ID, Clock.System.now()))

    private companion object {
        const val MANGA_ID = 1L
        const val SERIES_ID = 596L
    }
}
