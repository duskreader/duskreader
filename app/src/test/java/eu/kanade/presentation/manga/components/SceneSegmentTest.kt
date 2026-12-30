package eu.kanade.presentation.manga.components

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene
import org.junit.jupiter.api.Test

class SceneSegmentTest {

    private val characters = (1L..4L).map { SeriesCharacter(it, "Character $it", null, null, null) }

    @Test
    fun `A scene runs from its first to its last chapter`() {
        val segments = getSegments(listOf(4.0, 3.0, 2.0, 1.0), scene(1, 2.0, 3.5, 1, 2))

        segments[0].shouldBeEmpty()
        segments[3].shouldBeEmpty()
        segments[1].single().let { listOf(it.isTop, it.isBottom) } shouldBe listOf(true, false)
        segments[2].single().let { listOf(it.isTop, it.isBottom) } shouldBe listOf(false, true)
        segments[1].single().characters.map { it.id } shouldBe listOf(1L, 2L)
    }

    @Test
    fun `A line continues through a gap inside a scene but not after it`() {
        val segments = getSegments(listOf(5.0, null, 3.0, null, 1.0), scene(1, 3.0, 5.0, 1))

        segments.map { it.size } shouldBe listOf(1, 1, 1, 0, 0)
        segments[2].single().isBottom shouldBe true
    }

    @Test
    fun `Scenes that share a chapter are next to each other`() {
        val segments = getSegments(
            listOf(1.0, 2.0, 3.0, 4.0),
            scene(1, 1.0, 2.0, 1, 2),
            scene(2, 2.0, 3.0, 2, 3),
            scene(3, 4.0, null, 4),
        )

        segments[1].map { it.lanes } shouldBe listOf(0..1, 2..3)
        segments[2].single().lanes shouldBe 2..3
        segments[3].single().lanes shouldBe 0..0
    }

    @Test
    fun `Scenes without known characters or chapters have no lines`() {
        val segments = getSegments(listOf(1.0, 2.0), scene(1, 1.0, null, 9), scene(2, 7.0, 8.0, 1))

        segments.flatten().shouldBeEmpty()
    }

    private fun getSegments(chapterNumbers: List<Double?>, vararg scenes: SeriesScene) =
        getSceneSegments(chapterNumbers, scenes.toList(), characters)

    private fun scene(id: Long, start: Double, end: Double?, vararg characterIds: Long) =
        SeriesScene(id, start, end, null, emptyList(), characterIds.toList())
}
