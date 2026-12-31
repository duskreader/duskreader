package mihon.feature.pagecrop

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toAndroidRect
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.unit.IntRect
import androidx.core.graphics.createBitmap
import ca.mpreg.imagedecoder.ImageDecoder
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlin.math.ceil
import kotlin.math.floor
import android.graphics.Canvas as AndroidCanvas

/** The loaded pages right around this one, in order, as a panel can be cut off at the end of a page. */
fun ReaderPage.withNeighbours(): List<ReaderPage> {
    val pages = chapter.pages.orEmpty()
    val index = pages.indexOf(this)
    if (index < 0) return listOf(this)
    fun ReaderPage.isLoaded() = status == Page.State.Ready && stream != null
    val before = pages.subList(0, index).takeLast(MAX_NEIGHBOURS).takeLastWhile { it.isLoaded() }
    val after = pages.drop(index + 1).take(MAX_NEIGHBOURS).takeWhile { it.isLoaded() }
    return before + this + after
}

private const val MAX_NEIGHBOURS = 3

/** Where a page is in a [PageStrip], with [scale] pixels of the strip for each of its own. */
internal class StripPart(val width: Int, val height: Int, val top: Float, val scale: Float) {
    val bottom get() = top + height * scale

    /** Where [area] of this page is in the strip, from its top left and in widths of it. */
    fun toStrip(area: Rect): Rect {
        val shownWidth = width * scale
        return Rect(
            left = area.left * shownWidth,
            top = top + area.top * shownWidth,
            right = area.right * shownWidth,
            bottom = top + area.bottom * shownWidth,
        )
    }
}

/** A part of a page, in its own pixels, and where it goes, in pixels from the top left of what is cut out. */
internal class StripSlice(val index: Int, val source: IntRect, val target: Rect)

/** Puts pages with these sizes below each other, all as wide as [width]. */
internal fun layOutStrip(width: Int, sizes: List<Pair<Int, Int>>): List<StripPart> {
    var top = 0f
    return sizes.map { (pageWidth, pageHeight) ->
        StripPart(pageWidth, pageHeight, top, scale = width.toFloat() / pageWidth).also { top = it.bottom }
    }
}

/** What each page has of [region]. */
internal fun List<StripPart>.slice(region: IntRect): List<StripSlice> = mapIndexedNotNull { index, part ->
    if (part.bottom <= region.top || part.top >= region.bottom) return@mapIndexedNotNull null
    val left = floor(region.left / part.scale).toInt().coerceIn(0, part.width)
    val right = ceil(region.right / part.scale).toInt().coerceIn(0, part.width)
    val top = floor((region.top - part.top) / part.scale).toInt().coerceIn(0, part.height)
    val bottom = ceil((region.bottom - part.top) / part.scale).toInt().coerceIn(0, part.height)
    if (left >= right || top >= bottom) return@mapIndexedNotNull null
    StripSlice(
        index = index,
        source = IntRect(left, top, right, bottom),
        target = Rect(
            left * part.scale - region.left,
            top * part.scale + part.top - region.top,
            right * part.scale - region.left,
            bottom * part.scale + part.top - region.top,
        ),
    )
}

/** Pages below each other as if they were one picture. Everything here blocks. */
internal class PageStrip private constructor(
    private val pages: List<ReaderPage>,
    private val decoders: List<ImageDecoder>,
    val width: Int,
) : AutoCloseable {

    val parts = layOutStrip(width, decoders.map { it.width to it.height })
    val height = parts.last().bottom

    private var isClosed = false

    /** How far down the strip the point at [offset] of [page] is. */
    fun getTop(page: ReaderPage, offset: Float): Float {
        val part = parts[pages.indexOf(page)]
        return part.top + (part.bottom - part.top) * offset
    }

    /** Where [area] is, which is from the top left of [page] and in widths of it. */
    fun getArea(page: ReaderPage, area: Rect): Rect = parts[pages.indexOf(page)].toStrip(area)

    /** The page at [top], and how far down that page it is, from 0 to 1. */
    fun getPosition(top: Float): Pair<ReaderPage, Float> {
        val index = parts.indexOfFirst { top < it.bottom }.takeIf { it >= 0 } ?: parts.lastIndex
        val part = parts[index]
        return pages[index] to ((top - part.top) / (part.bottom - part.top)).coerceIn(0f, 1f)
    }

    /** Null once this is closed. */
    @Synchronized
    fun decode(index: Int, source: IntRect, sampleSize: Int): Bitmap? {
        if (isClosed) return null
        return decoders[index].decodeToBitmap(source.toAndroidRect(), sampleSize)
    }

    fun cut(region: IntRect): Bitmap {
        val slices = parts.slice(region)
        slices.singleOrNull()?.let { return checkNotNull(decode(it.index, it.source, sampleSize = 1)) }
        val result = createBitmap(region.width, region.height)
        val canvas = AndroidCanvas(result)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        for (slice in slices) {
            val bitmap = checkNotNull(decode(slice.index, slice.source, sampleSize = 1))
            canvas.drawBitmap(bitmap, null, slice.target.toAndroidRectF(), paint)
            bitmap.recycle()
        }
        return result
    }

    @Synchronized
    override fun close() {
        isClosed = true
        decoders.forEach { it.close() }
    }

    companion object {
        /** The strip is as wide as [main], and stops at the first page on either side of it that can't be opened. */
        fun open(pages: List<ReaderPage>, main: ReaderPage): PageStrip {
            val mainDecoder = main.openDecoder()
            val opened = mutableListOf(main to mainDecoder)
            try {
                val mainIndex = pages.indexOf(main)
                for (page in pages.take(mainIndex).reversed()) {
                    opened.add(0, page to (page.tryOpenDecoder() ?: break))
                }
                for (page in pages.drop(mainIndex + 1)) {
                    opened.add(page to (page.tryOpenDecoder() ?: break))
                }
                return PageStrip(opened.map { it.first }, opened.map { it.second }, mainDecoder.width)
            } catch (e: Throwable) {
                opened.forEach { it.second.close() }
                throw e
            }
        }

        private fun ReaderPage.openDecoder() = stream!!().use { ImageDecoder.open(it) }

        private fun ReaderPage.tryOpenDecoder() = try {
            openDecoder()
        } catch (_: Exception) {
            null
        }
    }
}
