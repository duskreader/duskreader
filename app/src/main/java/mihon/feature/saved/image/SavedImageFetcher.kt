package mihon.feature.saved.image

import android.content.Context
import android.graphics.Bitmap
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import logcat.LogPriority
import mihon.domain.saved.model.ChapterScreenshot
import mihon.domain.saved.model.ImageEdit
import tachiyomi.core.common.util.system.logcat

/** Smaller copies of an image, wide enough for a tile of up to [width] pixels. */
enum class PreviewSize(val width: Int) {
    Small(256),
    Medium(640),
    Large(1440),
    ;

    companion object {
        /** A little too few pixels can't be seen, and saves loading many times as many. */
        fun forTile(width: Int): PreviewSize = entries.find { it.width >= width * 0.85f } ?: Large
    }
}

/** A saved image the way the user edited it: a preview of it, or as large as the screen without a [size]. */
data class EditedImage(
    val fileName: String,
    val uri: String?,
    val edit: ImageEdit,
    val size: PreviewSize?,
) {
    val key: String
        get() {
            val crop = if (edit.isCropped) "${edit.left},${edit.top},${edit.right},${edit.bottom}" else ""
            return "saved-image:$fileName:$crop:${edit.isFlipped}:$size"
        }
}

fun ChapterScreenshot.toEditedImage(size: PreviewSize?) = EditedImage(fileName, uri, edit, size)

/**
 * Loads an [EditedImage]. Its previews are kept on the device, so that they don't have to be made from the whole image
 * again, and are there before the file itself was found.
 */
class SavedImageFetcher private constructor(
    private val image: EditedImage,
    private val options: Options,
    private val previews: DiskCache,
    private val decoding: Semaphore,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        previews.takeIf { image.size != null }?.openSnapshot(image.key)?.let { snapshot ->
            return SourceFetchResult(
                source = ImageSource(snapshot.data, previews.fileSystem, image.key, snapshot),
                mimeType = "image/jpeg",
                dataSource = DataSource.DISK,
            )
        }
        val uri = checkNotNull(image.uri) { "The image isn't found" }.toUri()
        val bitmap = decoding.withPermit {
            SavedImageDecoder.open(options.context, uri, image.edit).use {
                if (image.size == null) {
                    it.decodeWithin(MAX_PIXELS, MAX_SIDE)
                } else {
                    it.decodeToCover(image.size.width, image.size.width * 4 / 3)
                }
            }
        }
        if (image.size != null) store(bitmap)
        return ImageFetchResult(bitmap.asImage(), isSampled = false, dataSource = DataSource.DISK)
    }

    private fun store(bitmap: Bitmap) {
        val editor = previews.openEditor(image.key) ?: return
        try {
            previews.fileSystem.write(editor.data) {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, outputStream()))
            }
            editor.commit()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            editor.abort()
        }
    }

    class Factory(context: Context) : Fetcher.Factory<EditedImage> {

        private val previews by lazy {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("saved_image_previews"))
                .maxSizeBytes(400L * 1024 * 1024)
                .build()
        }

        /** Whole images are large, so only a few are in the memory at once. */
        private val decoding = Semaphore(3)

        override fun create(data: EditedImage, options: Options, imageLoader: ImageLoader): Fetcher {
            return SavedImageFetcher(data, options, previews, decoding)
        }
    }

    private companion object {
        const val MAX_PIXELS = 12_000_000
        const val MAX_SIDE = 8192
    }
}
