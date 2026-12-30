package mihon.domain.pornhwadb.service

import mihon.domain.pornhwadb.model.ReadingProgress
import mihon.domain.pornhwadb.model.SeriesDetails
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.SimilarSeries

interface PornhwaDbService {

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
}
