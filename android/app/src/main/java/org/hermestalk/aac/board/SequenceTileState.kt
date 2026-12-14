package org.hermestalk.aac.board

/**
 * Pure JVM helper managing in-memory step progression for Sequential "Story / Joke / Counting"
 * tiles (F31). Each tile starts at line 1 (`index = 0`), speaks the active line on tap, advances
 * to the next line, and wraps cleanly back to line 1 after the final line.
 */
object SequenceTileState {

    data class StepOutcome(
        val spokenLine: String,
        val spokenIndex: Int,
        val nextIndex: Int,
        val updatedSteps: Map<String, Int>
    )

    fun tileKey(boardId: String, buttonId: String): String = "$boardId::$buttonId"

    fun currentIndex(steps: Map<String, Int>, tileKey: String, lineCount: Int): Int {
        if (lineCount <= 0) return 0
        val raw = steps[tileKey] ?: 0
        return ((raw % lineCount) + lineCount) % lineCount
    }

    fun badgeText(steps: Map<String, Int>, tileKey: String, lineCount: Int): String? {
        if (lineCount <= 0) return null
        val idx = currentIndex(steps, tileKey, lineCount)
        return "${idx + 1}/$lineCount"
    }

    fun advance(
        steps: Map<String, Int>,
        tileKey: String,
        lines: List<String>
    ): StepOutcome? {
        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return null
        val spokenIndex = currentIndex(steps, tileKey, cleaned.size)
        val nextIndex = (spokenIndex + 1) % cleaned.size
        val updated = steps + (tileKey to nextIndex)
        return StepOutcome(
            spokenLine = cleaned[spokenIndex],
            spokenIndex = spokenIndex,
            nextIndex = nextIndex,
            updatedSteps = updated
        )
    }

    fun parseMultilineInput(raw: String): List<String> =
        raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
}
