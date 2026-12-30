package mihon.domain.pornhwadb.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.pornhwadb.model.SeriesSearchResult
import mihon.domain.pornhwadb.model.toComparableTitle
import mihon.domain.pornhwadb.model.withApostropheVariants
import mihon.domain.pornhwadb.model.withoutBracketedNotes
import mihon.domain.pornhwadb.repository.SeriesDetailsRepository
import mihon.domain.pornhwadb.service.PornhwaDbService
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

@Inject
class SyncSeriesDetails(
    private val repository: SeriesDetailsRepository,
    private val service: PornhwaDbService,
) {

    /**
     * Stores the details of the series [manga] is matched with, matching it by title first if it isn't yet.
     *
     * @return whether the entry is matched with a series.
     */
    suspend fun await(manga: Manga, force: Boolean): Boolean {
        val stored = repository.getByMangaId(manga.id)
        if (stored != null && !force && Clock.System.now() - stored.fetchedAt < MAX_AGE) return true

        val seriesId = stored?.seriesId ?: findSeriesId(manga) ?: return false
        link(manga.id, seriesId)
        return true
    }

    /** Matches the entry with the series the user picked. */
    suspend fun link(mangaId: Long, seriesId: Long) {
        repository.upsert(mangaId, service.getDetails(seriesId))
    }

    private suspend fun findSeriesId(manga: Manga): Long? {
        val query = manga.title.withoutBracketedNotes()
        val titles = (manga.altTitles + manga.title + query).mapNotNullTo(HashSet()) { it.toComparableTitle() }

        val results = query.withApostropheVariants()
            .firstNotNullOfOrNull { variant -> service.search(variant).ifEmpty { null } }
            .orEmpty()
        // Several series can share a title, so only the user can tell which one it is
        return results.filter { it.title.toComparableTitle() in titles }
            .ifEmpty { results.take(MAX_ALTERNATIVE_LOOKUPS).filter { it.hasAlternativeTitle(titles) } }
            .singleOrNull()
            ?.id
    }

    private suspend fun SeriesSearchResult.hasAlternativeTitle(titles: Set<String>): Boolean {
        return service.getAlternativeTitles(id).any { it.toComparableTitle() in titles }
    }

    companion object {
        private val MAX_AGE = 7.days
        private const val MAX_ALTERNATIVE_LOOKUPS = 5
    }
}
