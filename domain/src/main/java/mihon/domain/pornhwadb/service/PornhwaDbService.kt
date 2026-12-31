package mihon.domain.pornhwadb.service

import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesRating
import mihon.domain.pornhwadb.model.SeriesReview
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries

interface PornhwaDbService {

    /** Fails unless [apiKey] can read both the catalogue and the user's library. */
    suspend fun checkApiKey(apiKey: String)

    /** Searches titles and alternative titles, though the results only have the main one. */
    suspend fun search(query: String): List<SeriesSearchResult>

    suspend fun getAlternativeTitles(seriesId: Long): List<String>

    suspend fun getDetails(seriesId: Long): SeriesDetails

    /** What to read after a series, the one with the most in common first. */
    suspend fun getSimilarSeries(seriesId: Long): List<SimilarSeries>

    suspend fun getSeriesWithGallery(): List<SeriesSearchResult>

    /** The user's reading progress of every series they track, by series id. */
    suspend fun getAllReadingProgress(): Map<Long, ReadingProgress>

    /** The user's reading progress of a series, or null when they don't track it. */
    suspend fun getReadingProgress(seriesId: Long): ReadingProgress?

    suspend fun setReadingProgress(seriesId: Long, progress: ReadingProgress)

    suspend fun getRating(seriesId: Long): SeriesRating

    /** @param value from 0.5 to 5, in steps of 0.5. */
    suspend fun setRating(seriesId: Long, value: Double): SeriesRating

    suspend fun deleteRating(seriesId: Long)

    suspend fun isFavorite(seriesId: Long): Boolean

    suspend fun setFavorite(seriesId: Long, isFavorite: Boolean)

    /** What others wrote about a series, the newest first. */
    suspend fun getReviews(seriesId: Long, page: Int): List<SeriesReview>
}
