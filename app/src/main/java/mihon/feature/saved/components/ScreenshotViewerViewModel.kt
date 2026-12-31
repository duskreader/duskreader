package mihon.feature.saved.components

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.util.system.startActivityOrToast
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.saved.interactor.EditChapterMemory
import mihon.domain.saved.model.ChapterScreenshot
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.i18n.MR

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ScreenshotViewerViewModel(
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val imageSaver: ImageSaver,
    private val editChapterMemory: EditChapterMemory,
    private val getManga: GetManga,
    private val getChaptersByMangaId: GetChaptersByMangaId,
) : ViewModel() {

    suspend fun getTitle(mangaId: Long): String = getManga.await(mangaId)?.title.orEmpty()

    /** Opens the chapter where [screenshot] was taken. */
    fun openChapter(context: Context, screenshot: ChapterScreenshot) {
        viewModelScope.launch {
            val chapter = getChaptersByMangaId.await(screenshot.mangaId)
                .find { it.chapterNumber == screenshot.chapterNumber }
            if (chapter == null) {
                context.toast(MR.strings.image_no_chapter)
                return@launch
            }
            context.startActivity(
                ReaderActivity.newIntent(context, screenshot.mangaId, chapter.id, screenshot.position),
            )
        }
    }

    fun share(context: Context, screenshot: ChapterScreenshot) {
        viewModelScope.launch {
            val uri = copy(context, screenshot, Location.Cache)
            if (uri == null) {
                context.toast(MR.strings.image_missing)
            } else {
                context.startActivityOrToast(uri.toShareIntent(context))
            }
        }
    }

    /** Saves [screenshot] to the pictures of the device. */
    fun save(context: Context, screenshot: ChapterScreenshot) {
        viewModelScope.launch {
            val uri = copy(context, screenshot, Location.Pictures.create())
            context.toast(if (uri == null) MR.strings.error_saving_picture else MR.strings.picture_saved)
        }
    }

    fun delete(screenshot: ChapterScreenshot) {
        appScope.launch { editChapterMemory.deleteScreenshot(screenshot) }
    }

    private suspend fun copy(
        context: Context,
        screenshot: ChapterScreenshot,
        location: Location,
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val chapter = formatChapterNumber(screenshot.chapterNumber)
            imageSaver.save(
                Image.Page(
                    inputStream = { context.contentResolver.openInputStream(screenshot.uri!!.toUri())!! },
                    name = "${getTitle(screenshot.mangaId)} - $chapter - ${screenshot.id}",
                    location = location,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            null
        }
    }
}
