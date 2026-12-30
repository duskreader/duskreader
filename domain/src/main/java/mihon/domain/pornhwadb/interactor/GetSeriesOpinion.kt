package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import mihon.domain.pornhwadb.model.SeriesOpinion
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class GetSeriesOpinion(
    private val service: PornhwaDbService,
) {

    suspend fun await(seriesId: Long): SeriesOpinion = coroutineScope {
        val progress = async { service.getReadingProgress(seriesId) }
        val rating = async { service.getRating(seriesId) }
        val isFavorite = async { service.isFavorite(seriesId) }
        SeriesOpinion(
            status = progress.await()?.status,
            rating = rating.await(),
            isFavorite = isFavorite.await(),
        )
    }
}
