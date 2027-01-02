package mihon.domain.library.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import mihon.domain.library.model.LibraryTag
import mihon.domain.library.model.normalizeName
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga

@Inject
class GetLibraryTags(
    private val getLibraryManga: GetLibraryManga,
) {

    /** The tags of all entries that aren't hidden, the most used first. */
    fun subscribe(): Flow<List<LibraryTag>> {
        return getLibraryManga.subscribe().map(::getTags).distinctUntilChanged()
    }

    private fun getTags(library: List<LibraryManga>): List<LibraryTag> {
        return library
            .flatMap { entry ->
                entry.manga.genre.orEmpty()
                    .map { it.trim() }
                    .filter { normalizeName(it).isNotEmpty() }
                    .distinctBy(::normalizeName)
            }
            .groupBy(::normalizeName)
            .map { (_, spellings) ->
                LibraryTag(
                    name = spellings.groupingBy { it }.eachCount().maxBy { it.value }.key,
                    mangaCount = spellings.size,
                )
            }
            .sortedWith(compareByDescending<LibraryTag> { it.mangaCount }.thenBy { it.name.lowercase() })
    }
}
