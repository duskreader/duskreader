package mihon.domain.pornhwadb.interactor

import androidx.compose.runtime.Immutable
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.toComparableTitle
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import tachiyomi.domain.manga.interactor.GetLibraryManga

@Inject
class GetLibrarySeries(
    private val getLibraryManga: GetLibraryManga,
    private val repository: SeriesDetailsRepository,
) {

    fun subscribe(): Flow<LibrarySeries> {
        return combine(getLibraryManga.subscribe(), repository.getSeriesIdsAsFlow()) { library, seriesIds ->
            LibrarySeries(
                mangaIdsBySeries = library.mapNotNull { item -> seriesIds[item.id]?.let { it to item.id } }.toMap(),
                mangaIdsByTitle = library
                    .filter { it.id !in seriesIds }
                    .mapNotNull { item -> item.manga.title.toComparableTitle()?.let { it to item.id } }
                    .toMap(),
            )
        }
    }
}

/** Entries that were never opened aren't matched with a series yet, so those are told apart by their title. */
@Immutable
data class LibrarySeries(
    private val mangaIdsBySeries: Map<Long, Long>,
    private val mangaIdsByTitle: Map<String, Long>,
) {

    fun findMangaId(series: SeriesSearchResult): Long? {
        return mangaIdsBySeries[series.id] ?: series.title.toComparableTitle()?.let(mangaIdsByTitle::get)
    }
}
