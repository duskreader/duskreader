package eu.kanade.presentation.manga.components

import mihon.domain.pornhwadb.model.SeriesCharacter
import mihon.domain.pornhwadb.model.SeriesScene

/** The part of a scene next to one row of the chapter list, with a line for each character. */
data class SceneSegment(
    val scene: SeriesScene,
    val characters: List<SeriesCharacter>,
    /** Where the first character's line is, counted from the start edge. */
    val firstLane: Int,
    val isTop: Boolean,
    val isBottom: Boolean,
) {
    val lanes: IntRange = firstLane..<firstLane + characters.size
}

/**
 * Lays out the scenes next to rows with [chapterNumbers], where null is a gap between chapters. Scenes that share a
 * chapter get lanes next to each other and keep them from their first to their last row.
 */
fun getSceneSegments(
    chapterNumbers: List<Double?>,
    scenes: List<SeriesScene>,
    characters: List<SeriesCharacter>,
): List<List<SceneSegment>> {
    val charactersById = characters.associateBy { it.id }
    val segments = List(chapterNumbers.size) { mutableListOf<SceneSegment>() }

    scenes.sortedBy { it.chapterStart }.forEach { scene ->
        val sceneCharacters = scene.characterIds.distinct().mapNotNull(charactersById::get)
        val chapterRows = chapterNumbers.indices.filter { row -> chapterNumbers[row]?.let { it in scene } == true }
        if (sceneCharacters.isEmpty() || chapterRows.isEmpty()) return@forEach

        val gapRows = chapterNumbers.indices.filter { row ->
            chapterNumbers[row] == null && row - 1 in chapterRows && row + 1 in chapterRows
        }
        val rows = (chapterRows + gapRows).toSet()
        val takenLanes = rows.flatMapTo(mutableSetOf()) { row -> segments[row].flatMap { it.lanes } }
        val firstLane = generateSequence(0) { it + 1 }
            .first { start -> sceneCharacters.indices.none { start + it in takenLanes } }

        rows.forEach { row ->
            segments[row] += SceneSegment(
                scene = scene,
                characters = sceneCharacters,
                firstLane = firstLane,
                isTop = row - 1 !in rows,
                isBottom = row + 1 !in rows,
            )
        }
    }
    return segments
}
