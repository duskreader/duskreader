package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.category.repository.CategoryRepository

@Inject
class SetCategoryPrivate(
    private val categoryRepository: CategoryRepository,
) {
    suspend fun await(categoryId: Long, isPrivate: Boolean) {
        categoryRepository.updatePrivate(categoryId, isPrivate)
    }
}
