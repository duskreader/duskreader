package mihon.domain.privacy.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import mihon.domain.privacy.service.PrivateCategoriesLock
import tachiyomi.domain.category.repository.CategoryRepository

/** The entries that mustn't show up anywhere because they are in a private category. */
@Inject
class GetHiddenManga(
    private val categoryRepository: CategoryRepository,
    private val lock: PrivateCategoriesLock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun subscribe(): Flow<Set<Long>> {
        return lock.isUnlocked
            .flatMapLatest { isUnlocked -> if (isUnlocked) flowOf(emptySet()) else subscribePrivate() }
            .distinctUntilChanged()
    }

    suspend fun await(): Set<Long> = subscribe().first()

    /** Also those that are open in the app, for what is visible outside of it. */
    fun subscribePrivate(): Flow<Set<Long>> = categoryRepository.getPrivateMangaIdsAsFlow()

    suspend fun awaitPrivate(): Set<Long> = subscribePrivate().first()
}

/** Leaves out what belongs to the entries in [hiddenIds]. */
fun <T> Flow<List<T>>.withoutHidden(hiddenIds: Flow<Set<Long>>, getMangaId: (T) -> Long): Flow<List<T>> {
    return combine(hiddenIds) { items, hidden ->
        if (hidden.isEmpty()) items else items.filterNot { getMangaId(it) in hidden }
    }
}
