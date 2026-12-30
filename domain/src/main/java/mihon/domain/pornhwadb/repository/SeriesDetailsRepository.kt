package mihon.domain.pornhwadb.repository

import kotlinx.coroutines.flow.Flow
import mihon.domain.pornhwadb.model.SeriesDetails

interface SeriesDetailsRepository {

    fun getByMangaIdAsFlow(mangaId: Long): Flow<SeriesDetails?>

    fun getByMangaIdsAsFlow(mangaIds: Collection<Long>): Flow<Map<Long, SeriesDetails>>

    /** By manga id. */
    fun getAllAsFlow(): Flow<Map<Long, SeriesDetails>>

    /** The series each entry is matched with, by manga id. */
    fun getSeriesIdsAsFlow(): Flow<Map<Long, Long>>

    suspend fun getByMangaId(mangaId: Long): SeriesDetails?

    suspend fun upsert(mangaId: Long, details: SeriesDetails)
}
