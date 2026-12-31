package mihon.domain.pornhwadb.interactor

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.pornhwadb.service.PornhwaDbService
import kotlin.time.Clock
import kotlin.time.Instant

internal class FakeSeriesDetailsRepository : SeriesDetailsRepository {
    private val stored = MutableStateFlow(emptyMap<Long, SeriesDetails>())

    override fun getByMangaIdAsFlow(mangaId: Long): Flow<SeriesDetails?> = stored.map { it[mangaId] }

    override fun getByMangaIdsAsFlow(mangaIds: Collection<Long>): Flow<Map<Long, SeriesDetails>> {
        return stored.map { it.filterKeys(mangaIds::contains) }
    }

    override fun getAllAsFlow(): Flow<Map<Long, SeriesDetails>> = stored

    override fun getSeriesIdsAsFlow(): Flow<Map<Long, Long>> {
        return stored.map { stored -> stored.mapValues { it.value.seriesId } }
    }

    override suspend fun getByMangaId(mangaId: Long): SeriesDetails? = stored.value[mangaId]

    override suspend fun upsert(mangaId: Long, details: SeriesDetails) {
        stored.value += mangaId to details
    }
}

internal class FakePornhwaDbService : PornhwaDbService {
    var results = emptyList<SeriesSearchResult>()

    /** Finds only these while set, and [results] for any query otherwise. */
    var resultsByQuery: Map<String, List<SeriesSearchResult>>? = null
    val alternativeTitles = mutableMapOf<Long, List<String>>()
    var lastQuery: String? = null
    var detailsRequests = 0
    val progress = mutableMapOf<Long, ReadingProgress>()
    private val ratings = mutableMapOf<Long, Double>()
    private val favorites = mutableSetOf<Long>()

    var apiKeyError: Exception? = null

    override suspend fun checkApiKey(apiKey: String) {
        apiKeyError?.let { throw it }
    }

    override suspend fun search(query: String): List<SeriesSearchResult> {
        lastQuery = query
        return resultsByQuery?.let { it[query].orEmpty() } ?: results
    }

    override suspend fun getAlternativeTitles(seriesId: Long): List<String> = alternativeTitles[seriesId].orEmpty()

    override suspend fun getDetails(seriesId: Long): SeriesDetails {
        detailsRequests++
        return seriesDetails(seriesId, Clock.System.now())
    }

    override suspend fun getSimilarSeries(seriesId: Long): List<SimilarSeries> = emptyList()

    override suspend fun getSeriesWithGallery(): List<SeriesSearchResult> = results

    override suspend fun getAllReadingProgress(): Map<Long, ReadingProgress> = progress

    override suspend fun getReadingProgress(seriesId: Long): ReadingProgress? = progress[seriesId]

    override suspend fun setReadingProgress(seriesId: Long, progress: ReadingProgress) {
        this.progress[seriesId] = progress
    }

    override suspend fun getRating(seriesId: Long): SeriesRating = SeriesRating(ratings[seriesId], isPending = false)

    override suspend fun setRating(seriesId: Long, value: Double): SeriesRating {
        ratings[seriesId] = value
        return getRating(seriesId)
    }

    override suspend fun deleteRating(seriesId: Long) {
        ratings -= seriesId
    }

    override suspend fun isFavorite(seriesId: Long): Boolean = seriesId in favorites

    override suspend fun setFavorite(seriesId: Long, isFavorite: Boolean) {
        if (isFavorite) favorites += seriesId else favorites -= seriesId
    }

    override suspend fun getReviews(seriesId: Long, page: Int): List<SeriesReview> = emptyList()
}

internal fun seriesDetails(seriesId: Long, fetchedAt: Instant) = SeriesDetails(
    seriesId = seriesId,
    slug = "slug",
    title = "Title",
    hasGallery = false,
    characters = emptyList(),
    scenes = emptyList(),
    fetchedAt = fetchedAt,
)
