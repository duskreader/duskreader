package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import mihon.domain.privacy.service.PrivateCategoriesLock
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository

@Inject
class GetCategories(
    private val categoryRepository: CategoryRepository,
    private val lock: PrivateCategoriesLock,
) {

    /** For showing them, so closed private categories come without their name. */
    fun subscribe(): Flow<List<Category>> {
        return combine(categoryRepository.getAllAsFlow(), lock.isUnlocked) { categories, isUnlocked ->
            if (isUnlocked) categories else categories.map(::hideName)
        }
    }

    fun subscribe(mangaId: Long): Flow<List<Category>> {
        return categoryRepository.getCategoriesByMangaIdAsFlow(mangaId)
    }

    suspend fun await(): List<Category> {
        return categoryRepository.getAll()
    }

    suspend fun awaitForDisplay(): List<Category> = subscribe().first()

    suspend fun await(mangaId: Long): List<Category> {
        return categoryRepository.getCategoriesByMangaId(mangaId)
    }

    private fun hideName(category: Category): Category {
        return if (category.isPrivate) category.copy(name = "", isLocked = true) else category
    }
}
