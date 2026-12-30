package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.repository.SavedRepository
import java.io.InputStream

/** Changes the note and screenshots the user keeps for a chapter. */
@Inject
class EditChapterMemory(
    private val repository: SavedRepository,
) {

    suspend fun setNote(mangaId: Long, chapterNumber: Double, text: String) {
        repository.setNote(mangaId, chapterNumber, text.trim())
    }

    suspend fun addScreenshot(mangaId: Long, chapterNumber: Double, image: InputStream) {
        repository.addScreenshot(mangaId, chapterNumber, image)
    }

    suspend fun deleteScreenshot(screenshot: ChapterScreenshot) {
        repository.deleteScreenshot(screenshot)
    }
}
