package mihon.feature.saved.image

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import mihon.domain.saved.model.ImageEdit
import kotlin.math.abs

/** Everything the user did to an image, of which the step at [index] is shown. */
@Immutable
data class EditHistory(private val steps: List<ImageEdit>, private val index: Int = steps.lastIndex) {

    val current: ImageEdit get() = steps[index]
    val canUndo: Boolean get() = index > 0
    val canRedo: Boolean get() = index < steps.lastIndex

    /** What was undone before can't be redone anymore. */
    fun add(edit: ImageEdit): EditHistory = if (edit == current) this else EditHistory(steps.take(index + 1) + edit)

    fun undo(): EditHistory = if (canUndo) copy(index = index - 1) else this

    fun redo(): EditHistory = if (canRedo) copy(index = index + 1) else this

    fun save(): List<Float> = steps.flatMap { edit ->
        listOf(edit.left, edit.top, edit.right, edit.bottom, if (edit.isFlipped) 1f else 0f)
    } + index.toFloat()

    companion object {
        private const val VALUES = 5

        fun restore(saved: List<Float>) = EditHistory(
            steps = saved.dropLast(1).chunked(VALUES).map { ImageEdit(it[0], it[1], it[2], it[3], it[4] == 1f) },
            index = saved.last().toInt(),
        )
    }
}

/** The part to keep of an image of [size], as it is seen when the image is flipped too. */
fun ImageEdit.toArea(size: Size) = Rect(
    left = (if (isFlipped) 1f - right else left) * size.width,
    top = top * size.height,
    right = (if (isFlipped) 1f - left else right) * size.width,
    bottom = bottom * size.height,
)

/** The opposite of [toArea]. An edge that is nearly at that of the image is put there. */
fun Rect.toImageEdit(size: Size, isFlipped: Boolean): ImageEdit {
    fun relative(value: Float, length: Float): Float {
        return when {
            value < 1f -> 0f
            value > length - 1f -> 1f
            else -> value / length
        }
    }
    val start = relative(left, size.width)
    val end = relative(right, size.width)
    return ImageEdit(
        left = if (isFlipped) 1f - end else start,
        top = relative(top, size.height),
        right = if (isFlipped) 1f - start else end,
        bottom = relative(bottom, size.height),
        isFlipped = isFlipped,
    )
}

/** The part of an image without the plain borders around it, or null when it is plain all over. */
fun findContent(pixels: IntArray, width: Int, height: Int): IntRect? {
    val row = { y: Int, x: Int -> pixels[y * width + x] }
    val top = countPlain(0..<height, width, row)
    if (top == height) return null
    val bottom = height - countPlain(height - 1 downTo top, width, row)
    val columns = findColumns(pixels, width, top..<bottom) ?: return null
    return IntRect(columns.first, top, columns.last + 1, bottom)
}

/** The columns of an image between its plain sides, looking only at [rows], or null when all of them are plain. */
fun findColumns(pixels: IntArray, width: Int, rows: IntRange): IntRange? {
    val column = { x: Int, y: Int -> pixels[(rows.first + y) * width + x] }
    val left = countPlain(0..<width, rows.count(), column)
    if (left == width) return null
    val right = width - countPlain(width - 1 downTo left, rows.count(), column)
    return left..<right
}

/** This itself when there are none, or when it is plain all over. */
fun Bitmap.withoutSides(): Bitmap {
    // The pixels of one that is on the GPU can't be read
    val readable = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    val pixels = IntArray(width * height)
    readable.getPixels(pixels, 0, width, 0, 0, width, height)
    val columns = findColumns(pixels, width, 0..<height) ?: return this
    return Bitmap.createBitmap(readable, columns.first, 0, columns.count(), height)
}

/** How many of the lines from [lines] are as plain as the first one, and of the same color. */
private fun countPlain(lines: IntProgression, length: Int, getPixel: (line: Int, position: Int) -> Int): Int {
    val color = getPixel(lines.first, 0)
    val allowed = length / MAX_SPECKS
    return lines.takeWhile { line ->
        (0..<length).count { !isSimilar(getPixel(line, it), color) } <= allowed
    }.size
}

/** One in so many pixels of a border can be different, such as those that compressing the image left. */
private const val MAX_SPECKS = 200

private fun isSimilar(color: Int, other: Int): Boolean = (0..16 step 8).all { shift ->
    abs((color shr shift and 0xFF) - (other shr shift and 0xFF)) <= 24
}
