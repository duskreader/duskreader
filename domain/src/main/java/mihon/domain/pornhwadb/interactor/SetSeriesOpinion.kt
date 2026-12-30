package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.ReadingStatus
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService

/** Changes what the user thinks of a series on their Pornhwa Database account. */
@Inject
class SetSeriesOpinion(
    private val service: PornhwaDbService,
    private val preferences: PornhwaDbPreferences,
) {

    /** @param value from 0.5 to 5, or null to remove the rating. */
    suspend fun awaitRating(seriesId: Long, value: Double?): SeriesRating {
        if (value != null) return service.setRating(seriesId, value)
        service.deleteRating(seriesId)
        return SeriesRating(value = null, isPending = false)
    }

    suspend fun awaitFavorite(seriesId: Long, isFavorite: Boolean) = service.setFavorite(seriesId, isFavorite)

    /** Adds the series to the user's library, unless it got there in the meantime. */
    suspend fun awaitAdd(seriesId: Long, status: ReadingStatus) {
        if (service.getReadingProgress(seriesId) != null) return
        val progress = ReadingProgress(status, currentChapter = null, isPrivate = preferences.syncPrivately.get())
        service.setReadingProgress(seriesId, progress)
    }
}
