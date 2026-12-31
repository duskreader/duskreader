package mihon.feature.saved

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import io.kotest.matchers.shouldBe
import mihon.domain.saved.model.ImageEdit
import mihon.feature.saved.image.EditHistory
import mihon.feature.saved.image.findContent
import mihon.feature.saved.image.toArea
import mihon.feature.saved.image.toImageEdit
import mihon.feature.saved.image.toWholeImage
import org.junit.jupiter.api.Test

class ImageEditingTest {

    private val cropped = ImageEdit(left = 0.25f, top = 0.5f, right = 0.5f, bottom = 1f)
    private val flipped = cropped.copy(isFlipped = true)
    private val size = Size(400f, 200f)

    @Test
    fun `edits can be undone and redone`() {
        val history = EditHistory(listOf(ImageEdit.None)).add(cropped).add(flipped)
        history.undo().current shouldBe cropped
        history.undo().undo().canUndo shouldBe false
        history.undo().redo() shouldBe history
        history.canRedo shouldBe false
    }

    @Test
    fun `a new edit replaces what was undone`() {
        val history = EditHistory(listOf(ImageEdit.None)).add(cropped).undo().add(flipped)
        history.canRedo shouldBe false
        history.undo().current shouldBe ImageEdit.None
    }

    @Test
    fun `an edit that changes nothing isn't a step`() {
        val history = EditHistory(listOf(cropped))
        history.add(cropped) shouldBe history
    }

    @Test
    fun `the history survives being saved`() {
        val history = EditHistory(listOf(ImageEdit.None)).add(cropped).add(flipped).undo()
        EditHistory.restore(history.save()) shouldBe history
    }

    @Test
    fun `the part to keep is mirrored in a flipped image`() {
        cropped.toArea(size) shouldBe Rect(100f, 100f, 200f, 200f)
        flipped.toArea(size) shouldBe Rect(200f, 100f, 300f, 200f)
        flipped.toArea(size).toImageEdit(size, isFlipped = true) shouldBe flipped
    }

    @Test
    fun `nearly the whole image is the whole image`() {
        Rect(0.5f, 0f, 399.5f, 199.8f).toImageEdit(size, isFlipped = false) shouldBe ImageEdit.None
    }

    @Test
    fun `a part of an edited image is found in the whole one`() {
        val leftHalf = Rect(0f, 0f, 0.5f, 1f)
        cropped.toWholeImage(leftHalf) shouldBe Rect(0.25f, 0.5f, 0.375f, 1f)
        flipped.toWholeImage(leftHalf) shouldBe Rect(0.375f, 0.5f, 0.5f, 1f)
    }

    @Test
    fun `plain borders are left out`() {
        val content = IntRect(3, 2, 8, 9)
        findContent(picture(content), WIDTH, HEIGHT) shouldBe content
    }

    @Test
    fun `an image without borders is kept whole`() {
        val pixels = IntArray(WIDTH * HEIGHT) { if ((it + it / WIDTH) % 2 == 0) WHITE else BLACK }
        findContent(pixels, WIDTH, HEIGHT) shouldBe IntRect(0, 0, WIDTH, HEIGHT)
    }

    @Test
    fun `a plain image has no content`() {
        findContent(IntArray(WIDTH * HEIGHT) { WHITE }, WIDTH, HEIGHT) shouldBe null
    }

    private fun picture(content: IntRect) = IntArray(WIDTH * HEIGHT) {
        val x = it % WIDTH
        val y = it / WIDTH
        if (x in content.left..<content.right && y in content.top..<content.bottom) BLACK else WHITE
    }

    private companion object {
        const val WIDTH = 10
        const val HEIGHT = 12
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
    }
}
