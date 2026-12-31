package mihon.feature.images

import io.kotest.matchers.floats.shouldBeBetween
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ZoomSizesTest {

    private val sizes = ZoomSizes.Images

    /** Tiles are 100, 160, 266, 400 and 800 wide. */
    private val gridWidth = 800f

    @Test
    fun `tiles of an exact size are only of that size`() {
        sizes.indices.map { sizes.around(sizes.getTileWidth(it, gridWidth), gridWidth) } shouldBe
            listOf(0..0, 1..1, 2..2, 3..3, 4..4)
    }

    @Test
    fun `other tiles are between two sizes`() {
        sizes.around(120f, gridWidth) shouldBe 0..1
        sizes.around(500f, gridWidth) shouldBe 3..4
    }

    @Test
    fun `tiles past the last sizes stay at them`() {
        sizes.around(50f, gridWidth) shouldBe 0..0
        sizes.around(1000f, gridWidth) shouldBe 4..4
    }

    @Test
    fun `tiles resist going past the last sizes`() {
        sizes.resist(500f, gridWidth) shouldBe 500f
        sizes.resist(1600f, gridWidth).shouldBeBetween(801f, 1100f, 0f)
        sizes.resist(50f, gridWidth).shouldBeBetween(75f, 99f, 0f)
    }

    @Test
    fun `tiles settle at the nearest size, or where they were going`() {
        sizes.settle(420f, 0f, gridWidth) shouldBe 3
        sizes.settle(780f, 0f, gridWidth) shouldBe 4
        sizes.settle(420f, 5f, gridWidth) shouldBe 4
        sizes.settle(780f, -5f, gridWidth) shouldBe 3
    }
}
