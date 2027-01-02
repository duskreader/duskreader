package mihon.domain.library.interactor

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import mihon.domain.library.model.LibraryTag
import org.junit.jupiter.api.Test
import tachiyomi.domain.library.model.LibraryManga
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.model.Manga

class GetLibraryTagsTest {

    private suspend fun getTags(vararg genres: List<String>?): List<LibraryTag> {
        val library = genres.map { genre ->
            mockk<LibraryManga> { every { manga } returns Manga.create().copy(genre = genre) }
        }
        val getLibraryManga = mockk<GetLibraryManga> { every { subscribe() } returns flowOf(library) }
        return GetLibraryTags(getLibraryManga).subscribe().first()
    }

    @Test
    fun `the most used tags come first and equal ones by name`() = runTest {
        getTags(listOf("Romance", "drama"), listOf("Romance", "Action"), null) shouldBe
            listOf(LibraryTag("Romance", 2), LibraryTag("Action", 1), LibraryTag("drama", 1))
    }

    @Test
    fun `other spellings are one tag with the most common name`() = runTest {
        getTags(listOf("slice-of-life"), listOf("Slice of Life"), listOf("Slice of Life ")) shouldBe
            listOf(LibraryTag("Slice of Life", 3))
    }

    @Test
    fun `a tag listed twice by an entry counts once and blank tags are left out`() = runTest {
        getTags(listOf("Action", "action", " ", "-")) shouldBe listOf(LibraryTag("Action", 1))
    }
}
