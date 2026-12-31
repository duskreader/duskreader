package mihon.feature.saved.components

import android.content.Context
import android.graphics.Bitmap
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
import mihon.domain.saved.model.ImageEdit
import mihon.feature.saved.image.SavedImageDecoder
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.i18n.MR
import java.io.ByteArrayOutputStream
import java.io.InputStream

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

    fun edit(screenshot: ChapterScreenshot, edit: ImageEdit) {
        appScope.launch { editChapterMemory.setImageEdit(screenshot.id, edit) }
    }

    /** The file as it is, unless the user edited the image. */
    private fun open(context: Context, screenshot: ChapterScreenshot): InputStream {
        val uri = screenshot.uri!!.toUri()
        fun openFile() = context.contentResolver.openInputStream(uri)!!
        if (screenshot.edit == ImageEdit.None) return openFile()

        val isJpeg = openFile().use { ImageUtil.findImageType(it) } == ImageUtil.ImageType.JPEG
        val format = if (isJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
        val bitmap = SavedImageDecoder.open(context, uri, screenshot.edit).use { it.decode() }
        val output = ByteArrayOutputStream()
        check(bitmap.compress(format, 95, output))
        bitmap.recycle()
        return output.toByteArray().inputStream()
    }

    private suspend fun copy(
        context: Context,
        screenshot: ChapterScreenshot,
        location: Location,
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val chapter = formatChapterNumber(screenshot.chapterNumber).takeIf { screenshot.hasChapter }
            // The saver opens it more than once
            val image = open(context, screenshot).use { it.readBytes() }
            imageSaver.save(
                Image.Page(
                    inputStream = { image.inputStream() },
                    name = listOfNotNull(getTitle(screenshot.mangaId), chapter, screenshot.id).joinToString(" - "),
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
