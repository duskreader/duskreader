package mihon.feature.images

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

/**
 * The sizes a grid can be zoomed to, from the smallest tiles to the largest.
 *
 * @param columns How many tiles are next to each other at each size.
 * @param getRatio The width of a tile by its height at a size.
 */
@Immutable
class ZoomSizes(private val columns: List<Int>, private val getRatio: (size: Int) -> Float) {

    val indices = columns.indices

    fun getColumns(size: Int): Int = columns[size.coerceIn(indices)]

    fun getTileWidth(size: Int, gridWidth: Float): Float = gridWidth / getColumns(size)

    fun getRowHeight(size: Int, gridWidth: Float): Int = (getTileWidth(size, gridWidth) / getRatio(size)).toInt()

    /** The one or two sizes that tiles of [tileWidth] are between. */
    fun around(tileWidth: Float, gridWidth: Float): IntRange {
        val smaller = indices.lastOrNull { getTileWidth(it, gridWidth) <= tileWidth + TOLERANCE } ?: return 0..0
        val isExact = tileWidth - getTileWidth(smaller, gridWidth) <= TOLERANCE
        return if (isExact || smaller == indices.last) smaller..smaller else smaller..smaller + 1
    }

    /** Past the smallest and largest size, tiles follow the fingers less and less. */
    fun resist(tileWidth: Float, gridWidth: Float): Float {
        val min = getTileWidth(indices.first, gridWidth)
        val max = getTileWidth(indices.last, gridWidth)
        return when {
            tileWidth < min -> min * (tileWidth / min).pow(RESISTANCE)
            tileWidth > max -> max * (tileWidth / max).pow(RESISTANCE)
            else -> tileWidth
        }
    }

    /**
     * The size to end up at when the fingers let go of tiles of [tileWidth].
     *
     * @param velocity How fast the logarithm of the width changes, by second.
     */
    fun settle(tileWidth: Float, velocity: Float, gridWidth: Float): Int {
        val projected = tileWidth * exp((velocity * PROJECTION_SECONDS).coerceIn(-1f, 1f))
        return around(tileWidth, gridWidth).minBy { abs(ln(getTileWidth(it, gridWidth) / projected)) }
    }

    override fun equals(other: Any?) = other is ZoomSizes && other.columns == columns

    override fun hashCode() = columns.hashCode()

    companion object {
        /** In pixels. */
        private const val TOLERANCE = 0.5f
        private const val RESISTANCE = 0.3f
        private const val PROJECTION_SECONDS = 0.15f

        /** Where a grid of images starts. */
        const val DEFAULT = 2

        val Images = ZoomSizes(listOf(8, 5, 3, 2, 1)) { 3f / 4f }
        val WideImages = ZoomSizes(listOf(12, 8, 5, 3, 2)) { 3f / 4f }
        val Albums = ZoomSizes(listOf(4, 3, 2, 1)) { if (it == 3) 4f / 3f else 1f }
        val WideAlbums = ZoomSizes(listOf(8, 6, 4, 2)) { if (it == 3) 4f / 3f else 1f }
    }
}
