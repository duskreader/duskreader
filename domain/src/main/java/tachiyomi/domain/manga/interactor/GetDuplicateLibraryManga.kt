package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.privacy.interactor.GetHiddenManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaWithChapterCount
import tachiyomi.domain.manga.repository.MangaRepository

@Inject
class GetDuplicateLibraryManga(
    private val mangaRepository: MangaRepository,
    private val getHiddenManga: GetHiddenManga,
) {

    suspend operator fun invoke(manga: Manga): List<MangaWithChapterCount> {
        val hiddenIds = getHiddenManga.await()
        return mangaRepository.getDuplicateLibraryManga(manga.id, manga.title.lowercase())
            .filterNot { it.manga.id in hiddenIds }
    }
}
