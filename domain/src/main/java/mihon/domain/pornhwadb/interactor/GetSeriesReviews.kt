package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class GetSeriesReviews(
    private val service: PornhwaDbService,
) {

    /** @return the newest reviews first, and nothing after the last page. */
    suspend fun await(seriesId: Long, page: Int): List<SeriesReview> = service.getReviews(seriesId, page)
}
