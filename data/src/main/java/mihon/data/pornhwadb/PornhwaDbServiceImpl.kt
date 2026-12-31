package mihon.data.pornhwadb

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.DELETE
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.PUT
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.interceptor.rateLimit
import eu.kanade.tachiyomi.network.jsonMime
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries
import mihon.domain.pornhwadb.service.PornhwaDbPreferences
import mihon.domain.pornhwadb.service.PornhwaDbService
import mihon.domain.pornhwadb.service.RateLimitException
import okhttp3.CacheControl
import okhttp3.Headers.Companion.headersOf
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class PornhwaDbServiceImpl(
    networkHelper: NetworkHelper,
    private val json: Json,
    private val preferences: PornhwaDbPreferences,
) : PornhwaDbService {

    // The API allows 100 requests a minute
    private val client = networkHelper.client.newBuilder().rateLimit(permits = 90, period = 1.minutes).build()

    // Changes to the user's library are limited to 30 a minute
    private val trackingClient = client.newBuilder().rateLimit(permits = 28, period = 1.minutes).build()

    override suspend fun checkApiKey(apiKey: String) {
        val headers = headersOf("X-API-Key", apiKey)
        withContext(Dispatchers.IO) {
            listOf(SERIES_URL, TRACKING_URL).forEach {
                val url = it.newBuilder().addQueryParameter("limit", "1").build()
                client.awaitResponse(GET(url, headers, CacheControl.FORCE_NETWORK)).close()
            }
        }
    }

    override suspend fun search(query: String): List<SeriesSearchResult> {
        val url = SERIES_URL.newBuilder()
            .addQueryParameter("search", query.take(MAX_QUERY_LENGTH))
            .addQueryParameter("fields", "id,title,coverImage,authors,artists")
            .addQueryParameter("limit", "50")
            .build()
        return get<List<SeriesSearchResultDto>>(url).map { it.toSearchResult() }
    }

    override suspend fun getAlternativeTitles(seriesId: Long): List<String> {
        val url = SERIES_URL.newBuilder()
            .addPathSegment(seriesId.toString())
            .addQueryParameter("fields", "alternativeTitles")
            .build()
        return get<AlternativeTitlesDto>(url).alternativeTitles.orEmpty()
    }

    override suspend fun getDetails(seriesId: Long): SeriesDetails {
        val url = SERIES_URL.newBuilder()
            .addPathSegment(seriesId.toString())
            .addQueryParameter("includes", "characters,chapters")
            .build()
        val series = get<SeriesDto>(url)
        return SeriesDetails(
            seriesId = series.id,
            slug = series.slug,
            title = series.title,
            hasGallery = hasGallery(series),
            characters = series.characters.orEmpty().map { it.toCharacter() },
            scenes = series.chapters.orEmpty().map { it.toScene() }.sortedBy { it.chapterStart },
            fetchedAt = Clock.System.now(),
        )
    }

    override suspend fun getSimilarSeries(seriesId: Long): List<SimilarSeries> {
        val url = SERIES_URL.newBuilder()
            .addPathSegment(seriesId.toString())
            .addPathSegment("similar")
            .addQueryParameter("limit", MAX_SIMILAR_SERIES.toString())
            .build()
        return get<List<SimilarSeriesDto>>(url).map { it.toSimilarSeries() }
    }

    override suspend fun getSeriesWithGallery(): List<SeriesSearchResult> {
        return getAllPages<SeriesSearchResultDto> { page ->
            SERIES_URL.newBuilder()
                .addQueryParameter("hasGallery", "true")
                .addQueryParameter("fields", "id,title")
                .addQueryParameter("limit", PAGE_SIZE.toString())
                .addQueryParameter("page", page.toString())
                .build()
        }
            .map { it.toSearchResult() }
    }

    override suspend fun getAllReadingProgress(): Map<Long, ReadingProgress> {
        return getAllPages<ReadingProgressDto> { page ->
            TRACKING_URL.newBuilder()
                .addQueryParameter("limit", PAGE_SIZE.toString())
                .addQueryParameter("page", page.toString())
                .build()
        }
            .associate { it.pornhwa.id to it.toReadingProgress() }
    }

    override suspend fun getReadingProgress(seriesId: Long): ReadingProgress? {
        val url = TRACKING_URL.newBuilder().addQueryParameter("ids", seriesId.toString()).build()
        return get<List<ReadingProgressDto>>(url).firstOrNull()?.toReadingProgress()
    }

    override suspend fun setReadingProgress(seriesId: Long, progress: ReadingProgress) {
        val update = ReadingProgressUpdateDto(progress.status, progress.currentChapter, progress.isPrivate)
        val request = PUT(
            url = "$TRACKING_URL/$seriesId",
            headers = headers(),
            body = json.encodeToString(update).toRequestBody(jsonMime),
            cache = CacheControl.FORCE_NETWORK,
        )
        send(request)
    }

    override suspend fun getRating(seriesId: Long): SeriesRating {
        return get<RatingDto>(trackingUrl(seriesId, "rating")).toSeriesRating()
    }

    override suspend fun setRating(seriesId: Long, value: Double): SeriesRating {
        val request = Request.Builder()
            .url(trackingUrl(seriesId, "rating"))
            .headers(headers())
            .patch(json.encodeToString(RatingUpdateDto(value)).toRequestBody(jsonMime))
            .build()
        return withContext(Dispatchers.IO) {
            with(json) {
                trackingClient.awaitResponse(request)
                    .parseAs<PornhwaDbResponse<RatingUpdateResultDto>>()
                    .data
                    .toSeriesRating()
            }
        }
    }

    override suspend fun deleteRating(seriesId: Long) {
        send(DELETE(trackingUrl(seriesId, "rating").toString(), headers()))
    }

    override suspend fun isFavorite(seriesId: Long): Boolean {
        return get<FavoriteDto>(trackingUrl(seriesId, "favorite")).favorited
    }

    override suspend fun setFavorite(seriesId: Long, isFavorite: Boolean) {
        val url = trackingUrl(seriesId, "favorite").toString()
        send(if (isFavorite) PUT(url, headers(), "{}".toRequestBody(jsonMime)) else DELETE(url, headers()))
    }

    override suspend fun getReviews(seriesId: Long, page: Int): List<SeriesReview> {
        val url = SERIES_URL.newBuilder()
            .addPathSegment(seriesId.toString())
            .addPathSegment("reviews")
            .addQueryParameter("page", page.toString())
            .addQueryParameter("limit", REVIEW_PAGE_SIZE.toString())
            .addQueryParameter("sort", "date")
            .addQueryParameter("order", "desc")
            .build()
        return get<List<ReviewDto>>(url).map { it.toSeriesReview() }
    }

    private fun trackingUrl(seriesId: Long, path: String): HttpUrl {
        return TRACKING_URL.newBuilder().addPathSegment(seriesId.toString()).addPathSegment(path).build()
    }

    private suspend fun send(request: Request) {
        withContext(Dispatchers.IO) { trackingClient.awaitResponse(request).close() }
    }

    /** The details don't say whether there is a gallery, only the search filter does. */
    private suspend fun hasGallery(series: SeriesDto): Boolean {
        val url = SERIES_URL.newBuilder()
            .addQueryParameter("search", series.title.take(MAX_QUERY_LENGTH))
            .addQueryParameter("hasGallery", "true")
            .addQueryParameter("fields", "id")
            .addQueryParameter("limit", "100")
            .build()
        return get<List<IdDto>>(url).any { it.id == series.id }
    }

    private suspend inline fun <reified T> getAllPages(getUrl: (page: Int) -> HttpUrl): List<T> {
        val items = mutableListOf<T>()
        var page = 1
        do {
            val pageItems = get<List<T>>(getUrl(page++))
            items += pageItems
        } while (pageItems.size == PAGE_SIZE)
        return items
    }

    private fun headers() = headersOf("X-API-Key", preferences.apiKey.get())

    private suspend inline fun <reified T> get(url: HttpUrl): T {
        return withContext(Dispatchers.IO) {
            with(json) {
                client.awaitResponse(GET(url, headers(), CacheControl.FORCE_NETWORK))
                    .parseAs<PornhwaDbResponse<T>>()
                    .data
            }
        }
    }

    private suspend fun OkHttpClient.awaitResponse(request: Request): Response {
        val response = newCall(request).await()
        if (response.isSuccessful) return response
        response.close()
        if (response.code == HTTP_TOO_MANY_REQUESTS) {
            throw RateLimitException(response.header("Retry-After")?.toIntOrNull()?.seconds ?: 1.minutes)
        }
        throw HttpException(response.code)
    }

    companion object {
        private val SERIES_URL = "https://pornhwadb.com/api/v1/pornhwa".toHttpUrl()
        private val TRACKING_URL = "https://pornhwadb.com/api/v1/me/tracking".toHttpUrl()
        private const val MAX_QUERY_LENGTH = 200
        private const val PAGE_SIZE = 100
        private const val MAX_SIMILAR_SERIES = 30
        private const val REVIEW_PAGE_SIZE = 20
        private const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
