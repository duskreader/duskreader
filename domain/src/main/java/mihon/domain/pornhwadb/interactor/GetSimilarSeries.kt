package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.SimilarSeries
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class GetSimilarSeries(
    private val service: PornhwaDbService,
) {

    suspend fun await(seriesId: Long): List<SimilarSeries> {
        return service.getSimilarSeries(seriesId).filter { it.series.id != seriesId }
    }
}
