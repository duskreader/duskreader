package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository

@Inject
class GetSeriesDetails(
    private val repository: SeriesDetailsRepository,
) {

    /** By entry id. */
    fun subscribe(mangaIds: Collection<Long>): Flow<Map<Long, SeriesDetails>> {
        return repository.getByMangaIdsAsFlow(mangaIds)
    }

    fun subscribe(mangaId: Long): Flow<SeriesDetails?> = repository.getByMangaIdAsFlow(mangaId)
}
