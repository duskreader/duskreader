package mihon.feature.saved.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.geometry.Rect
import androidx.core.graphics.scale
import ca.mpreg.imagedecoder.ImageDecoder
import mihon.domain.saved.model.ImageEdit
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sqrt
import android.graphics.Rect as AndroidRect

/** The part of the whole image that [region] of the edited one shows. Both are relative to the size of their image. */
fun ImageEdit.toWholeImage(region: Rect): Rect {
    val width = right - left
    val height = bottom - top
    val regionLeft = if (isFlipped) 1f - region.right else region.left
    val regionRight = if (isFlipped) 1f - region.left else region.right
    return Rect(
        left = left + regionLeft * width,
        top = top + region.top * height,
        right = left + regionRight * width,
        bottom = top + region.bottom * height,
    )
}

/** Reads a saved image the way the user edited it. Everything here blocks. */
class SavedImageDecoder private constructor(
    private val decoder: ImageDecoder,
    private val edit: ImageEdit,
) : AutoCloseable {

    /** The size of the edited image. */
    val width: Float get() = decoder.width * (edit.right - edit.left)
    val height: Float get() = decoder.height * (edit.bottom - edit.top)

    /** @param region The part to decode, relative to the size of the edited image. */
    fun decode(region: Rect = WholeImage, sampleSize: Int = 1): Bitmap {
        val source = edit.toWholeImage(region)
        val bounds = AndroidRect(
            floor(source.left * decoder.width + ROUNDING).toInt().coerceIn(0, decoder.width - 1),
            floor(source.top * decoder.height + ROUNDING).toInt().coerceIn(0, decoder.height - 1),
            ceil(source.right * decoder.width - ROUNDING).toInt().coerceIn(1, decoder.width),
            ceil(source.bottom * decoder.height - ROUNDING).toInt().coerceIn(1, decoder.height),
        )
        val bitmap = decoder.decodeToBitmap(bounds, sampleSize)
        if (!edit.isFlipped) return bitmap
        val mirror = Matrix().apply { setScale(-1f, 1f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, mirror, true)
    }

    /** Decodes the whole edited image, with at most [maxPixels] and no side longer than [maxSide]. */
    fun decodeWithin(maxPixels: Int, maxSide: Int): Bitmap {
        var sampleSize = 1
        while (width / sampleSize * (height / sampleSize) > maxPixels || maxOf(width, height) / sampleSize > maxSide) {
            sampleSize *= 2
        }
        return decode(sampleSize = sampleSize)
    }

    /** Decodes the image so that it covers [coverWidth] by [coverHeight], and is no larger than needed for that. */
    fun decodeToCover(coverWidth: Int, coverHeight: Int): Bitmap {
        val coverScale = maxOf(coverWidth / width, coverHeight / height)
        // An image that is many screens long would otherwise take as many times the memory
        val maxScale = sqrt(coverWidth * coverHeight * MAX_COVERS / (width * height))
        val scale = min(min(coverScale, maxScale), 1f)
        var sampleSize = 1
        while (scale * sampleSize * 2 <= 1f) sampleSize *= 2
        val bitmap = decode(sampleSize = sampleSize)
        val newWidth = (width * scale).toInt().coerceAtLeast(1)
        val newHeight = (height * scale).toInt().coerceAtLeast(1)
        if (newWidth >= bitmap.width || newHeight >= bitmap.height) return bitmap
        return bitmap.scale(newWidth, newHeight)
    }

    override fun close() = decoder.close()

    companion object {
        private val WholeImage = Rect(0f, 0f, 1f, 1f)
        private const val MAX_COVERS = 4f

        /** Keeps an edge that is a hair past a pixel, from the imprecision of the numbers, from adding that pixel. */
        private const val ROUNDING = 0.01f

        fun open(context: Context, uri: Uri, edit: ImageEdit): SavedImageDecoder {
            val decoder = context.contentResolver.openInputStream(uri)!!.use { ImageDecoder.open(it) }
            return SavedImageDecoder(decoder, edit)
        }
    }
}
