package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.service.PornhwaDbService

@Inject
class SearchSeries(
    private val service: PornhwaDbService,
) {

    suspend fun await(query: String): List<SeriesSearchResult> = service.search(query)
}
