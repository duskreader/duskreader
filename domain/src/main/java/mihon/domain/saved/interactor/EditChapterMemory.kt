package mihon.domain.saved.interactor

import dev.zacsweers.metro.Inject
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.ImageEdit
import mihon.domain.saved.model.PagePosition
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

    suspend fun addScreenshot(
        mangaId: Long,
        chapterNumber: Double,
        image: InputStream,
        position: PagePosition? = null,
    ): ChapterScreenshot {
        return repository.addScreenshot(mangaId, chapterNumber, image, position)
    }

    /** The file stays as it is, so [ImageEdit.None] brings back the whole image. */
    suspend fun setImageEdit(screenshotId: Long, edit: ImageEdit) {
        repository.setImageEdit(screenshotId, edit)
    }

    suspend fun deleteScreenshot(screenshot: ChapterScreenshot) {
        repository.deleteScreenshot(screenshot)
    }
}
