package tachiyomi.domain.manga.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retry
import logcat.LogPriority
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.privacy.interactor.withoutHidden
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.repository.MangaRepository
import kotlin.time.Duration.Companion.seconds

@Inject
class GetLibraryManga(
    private val mangaRepository: MangaRepository,
    private val getHiddenManga: GetHiddenManga,
) {

    /** Every entry, also the hidden ones. */
    suspend fun await(): List<LibraryManga> {
        return mangaRepository.getLibraryManga()
    }

    /** Without the entries hidden in private categories. */
    fun subscribe(): Flow<List<LibraryManga>> {
        return mangaRepository.getLibraryMangaAsFlow()
            .withoutHidden(getHiddenManga.subscribe()) { it.id }
            .retry {
                if (it is NullPointerException) {
                    delay(0.5.seconds)
                    true
                } else {
                    false
                }
            }.catch {
                this@GetLibraryManga.logcat(LogPriority.ERROR, it)
            }
    }
}
