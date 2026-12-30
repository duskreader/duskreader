package mihon.domain.privacy

import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mihon.domain.privacy.interactor.GetHiddenManga
import mihon.domain.privacy.interactor.withoutHidden
import mihon.domain.privacy.service.PrivateCategoriesLock
import org.junit.jupiter.api.Test
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class PrivateCategoriesTest {

    private val reading = Category(1, "Reading", 1, 0)
    private val secret = Category(2, "Secret", 2, 0, isPrivate = true)

    private val repository = mockk<CategoryRepository> {
        every { getPrivateMangaIdsAsFlow() } returns flowOf(setOf(5L))
        every { getAllAsFlow() } returns flowOf(listOf(reading, secret))
        coEvery { getAll() } returns listOf(reading, secret)
    }
    private val lock = PrivateCategoriesLock()
    private val getHiddenManga = GetHiddenManga(repository, lock)
    private val getCategories = GetCategories(repository, lock)

    @Test
    fun `entries are hidden until unlocked and again once locked`() = runTest {
        getHiddenManga.await() shouldBe setOf(5L)
        lock.unlock()
        getHiddenManga.await() shouldBe emptySet()
        lock.lock()
        getHiddenManga.await() shouldBe setOf(5L)
    }

    @Test
    fun `what is visible outside of the app stays hidden while unlocked`() = runTest {
        lock.unlock()
        getHiddenManga.awaitPrivate() shouldBe setOf(5L)
    }

    @Test
    fun `hidden entries are left out of lists`() = runTest {
        flowOf(listOf(4L, 5L, 6L)).withoutHidden(getHiddenManga.subscribe()) { it }.first() shouldBe listOf(4L, 6L)
    }

    @Test
    fun `a closed category is shown without its name`() = runTest {
        getCategories.awaitForDisplay() shouldBe listOf(reading, secret.copy(name = "", isLocked = true))
        // Backups need the name
        getCategories.await() shouldBe listOf(reading, secret)
        lock.unlock()
        getCategories.awaitForDisplay() shouldBe listOf(reading, secret)
    }

    @Test
    fun `leaving the app locks`() {
        lock.unlock()
        lock.onAppHidden(10.seconds)
        lock.isUnlocked.value shouldBe false
    }

    @Test
    fun `picking an image keeps it open for a short time`() {
        lock.unlock()
        lock.expectReturn()
        lock.onAppHidden(10.seconds)
        lock.onAppShown(40.seconds)
        lock.isUnlocked.value shouldBe true

        lock.expectReturn()
        lock.onAppHidden(1.minutes)
        lock.onAppShown(10.minutes)
        lock.isUnlocked.value shouldBe false
    }

    @Test
    fun `leaving again after picking an image locks`() {
        lock.unlock()
        lock.expectReturn()
        lock.onAppHidden(10.seconds)
        lock.onAppShown(20.seconds)
        lock.onAppHidden(30.seconds)
        lock.isUnlocked.value shouldBe false
    }
}
