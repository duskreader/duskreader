package mihon.feature.pagecrop

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class PageStripTest {

    /** The second page has twice the resolution of the others. */
    private val parts = layOutStrip(width = 100, sizes = listOf(100 to 300, 200 to 400, 100 to 50))

    @Test
    fun `puts pages of different sizes below each other`() {
        parts.map { it.top to it.bottom } shouldContainExactly listOf(0f to 300f, 300f to 500f, 500f to 550f)
    }

    @Test
    fun `cuts from a single page`() {
        val slice = parts.slice(IntRect(10, 20, 60, 120)).single()

        slice.index shouldBe 0
        slice.source shouldBe IntRect(10, 20, 60, 120)
        slice.target shouldBe Rect(0f, 0f, 50f, 100f)
    }

    @Test
    fun `cuts across the end of a page`() {
        val slices = parts.slice(IntRect(0, 250, 100, 350))

        slices.map { it.index } shouldContainExactly listOf(0, 1)
        slices.map { it.source } shouldContainExactly listOf(IntRect(0, 250, 100, 300), IntRect(0, 0, 200, 100))
        slices.map { it.target } shouldContainExactly listOf(Rect(0f, 0f, 100f, 50f), Rect(0f, 50f, 100f, 100f))
    }

    @Test
    fun `finds what the screen shows in the strip`() {
        // The second page is as wide as the others here, whatever its resolution
        parts[1].toStrip(Rect(-0.1f, -0.5f, 1.1f, 1f)) shouldBe Rect(-10f, 250f, 110f, 400f)
    }

    @Test
    fun `leaves out pages that only touch the selection`() {
        parts.slice(IntRect(0, 300, 100, 500)).map { it.index } shouldContainExactly listOf(1)
    }
}
