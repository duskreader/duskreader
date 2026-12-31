package mihon.feature.images

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.util.lang.compareToCaseInsensitiveNaturalOrder
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.saved.interactor.EditChapterMemory
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.PagePosition
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR

/** Where the images that are added belong. */
data class ImageDestination(
    val mangaId: Long,
    val chapterNumber: Double,
    /** From 1, or null when the page isn't known. */
    val firstPage: Int?,
    /** Whether each image is of the page after that of the one before it. */
    val countsUp: Boolean,
) {
    fun getPosition(index: Int): PagePosition? = firstPage?.let {
        PagePosition(page = it - 1 + if (countsUp) index else 0, offset = 0f)
    }
}

/** Copies any number of images from the device to the saved ones. It goes on when the user leaves the page. */
@Inject
@SingleIn(AppScope::class)
class ImageImporter(
    private val context: Context,
    private val editChapterMemory: EditChapterMemory,
    @AppCoroutineScope private val scope: CoroutineScope,
) {

    data class Progress(val done: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)

    /** Null while nothing is imported. */
    val progress: StateFlow<Progress?> = _progress.asStateFlow()

    private var job: Job? = null

    fun start(uris: List<Uri>, destination: ImageDestination) {
        val previous = job
        job = scope.launch(Dispatchers.IO) {
            previous?.join()
            var added = 0
            try {
                // The newest image comes first, so the first one is added last to keep their order
                uris.withIndex().reversed().forEachIndexed { count, (index, uri) ->
                    _progress.value = Progress(count, uris.size)
                    if (add(uri, destination, index) != null) added++
                }
            } finally {
                _progress.value = null
            }
            withContext(Dispatchers.Main) { showResult(added, failed = uris.size - added) }
        }
    }

    /** The images right in [folder], by name. Tells the user when there are none. */
    suspend fun findImages(folder: Uri): List<Uri> {
        val images = withContext(Dispatchers.IO) { listImages(folder) }
        if (images.isEmpty()) context.toast(MR.strings.images_import_empty)
        return images
    }

    private fun listImages(folder: Uri): List<Uri> {
        val images = mutableListOf<Pair<String, Uri>>()
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            folder,
            DocumentsContract.getTreeDocumentId(folder),
        )
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(children, columns, null, null, null)?.use {
            while (it.moveToNext()) {
                if (it.getString(2)?.startsWith("image/") != true) continue
                images += it.getString(1).orEmpty() to
                    DocumentsContract.buildDocumentUriUsingTree(folder, it.getString(0))
            }
        }
        return images.sortedWith { (name, _), (other, _) -> name.compareToCaseInsensitiveNaturalOrder(other) }
            .map { (_, uri) -> uri }
    }

    /** What was added until now stays. */
    fun stop() {
        job?.cancel()
    }

    private suspend fun add(uri: Uri, destination: ImageDestination, index: Int): ChapterScreenshot? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            if (ImageUtil.findImageType(bytes.inputStream()) == null) return null
            editChapterMemory.addScreenshot(
                mangaId = destination.mangaId,
                chapterNumber = destination.chapterNumber,
                image = bytes.inputStream(),
                position = destination.getPosition(index),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to import an image" }
            null
        }
    }

    private fun showResult(added: Int, failed: Int) {
        val message = context.pluralStringResource(MR.plurals.images_added, added, added)
        context.toast(
            if (failed == 0) {
                message
            } else {
                "$message\n${context.pluralStringResource(MR.plurals.images_not_added, failed, failed)}"
            },
        )
    }
}
