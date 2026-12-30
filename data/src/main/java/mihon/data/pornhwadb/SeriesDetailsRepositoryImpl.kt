package mihon.data.pornhwadb

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import tachiyomi.data.subscribeToOneOrNull

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SeriesDetailsRepositoryImpl(
    private val database: Database,
) : SeriesDetailsRepository {

    override fun getByMangaIdAsFlow(mangaId: Long): Flow<SeriesDetails?> {
        return database.series_detailsQueries.getByMangaId(mangaId, ::SeriesDetails).subscribeToOneOrNull()
    }

    override fun getByMangaIdsAsFlow(mangaIds: Collection<Long>): Flow<Map<Long, SeriesDetails>> {
        return database.series_detailsQueries
            .getByMangaIds(mangaIds) { mangaId, seriesId, slug, title, hasGallery, characters, scenes, fetchedAt ->
                mangaId to SeriesDetails(seriesId, slug, title, hasGallery, characters, scenes, fetchedAt)
            }
            .subscribeToList()
            .map { it.toMap() }
    }

    override fun getAllAsFlow(): Flow<Map<Long, SeriesDetails>> {
        return database.series_detailsQueries
            .getAll { mangaId, seriesId, slug, title, hasGallery, characters, scenes, fetchedAt ->
                mangaId to SeriesDetails(seriesId, slug, title, hasGallery, characters, scenes, fetchedAt)
            }
            .subscribeToList()
            .map { it.toMap() }
    }

    override fun getSeriesIdsAsFlow(): Flow<Map<Long, Long>> {
        return database.series_detailsQueries
            .getSeriesIds { mangaId, seriesId -> mangaId to seriesId }
            .subscribeToList()
            .map { it.toMap() }
            .distinctUntilChanged()
    }

    override suspend fun getByMangaId(mangaId: Long): SeriesDetails? {
        return database.series_detailsQueries.getByMangaId(mangaId, ::SeriesDetails).awaitAsOneOrNull()
    }

    override suspend fun upsert(mangaId: Long, details: SeriesDetails) {
        database.series_detailsQueries.upsert(
            mangaId = mangaId,
            seriesId = details.seriesId,
            slug = details.slug,
            title = details.title,
            hasGallery = details.hasGallery,
            characters = details.characters,
            scenes = details.scenes,
            fetchedAt = details.fetchedAt,
        )
    }
}
