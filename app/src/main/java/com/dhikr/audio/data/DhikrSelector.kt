package com.dhikr.audio.data

import kotlin.random.Random

enum class SelectionMode {
    SEQUENTIAL,
    RANDOM;

    companion object {
        fun fromStored(value: String?): SelectionMode =
            entries.firstOrNull { it.name == value } ?: SEQUENTIAL
    }
}

object DhikrSelector {

    const val MIN_INTERVAL_MINUTES = 1
    const val MAX_INTERVAL_MINUTES = 1440

    fun clampIntervalMinutes(minutes: Int): Int =
        minutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)

    /**
     * Picks the next item ID from [orderedIds] and returns `(chosenId, updatedIndex)`.
     */
    fun pickNextId(
        orderedIds: List<String>,
        lastIndex: Int,
        mode: SelectionMode,
        randomInt: (Int) -> Int = { bound -> Random.nextInt(bound) }
    ): Pair<String, Int> {
        require(orderedIds.isNotEmpty()) { "orderedIds must not be empty" }
        if (orderedIds.size == 1) {
            return orderedIds[0] to 0
        }
        return when (mode) {
            SelectionMode.SEQUENTIAL -> {
                val safeLast = if (lastIndex < -1) -1 else lastIndex
                val nextIndex = (safeLast + 1) % orderedIds.size
                orderedIds[nextIndex] to nextIndex
            }

            SelectionMode.RANDOM -> {
                var idx = randomInt(orderedIds.size).coerceIn(0, orderedIds.lastIndex)
                if (idx == lastIndex) {
                    idx = (idx + 1) % orderedIds.size
                }
                orderedIds[idx] to idx
            }
        }
    }

    fun formatIntervalArabic(minutes: Int): String {
        val m = clampIntervalMinutes(minutes)
        if (m < 60) {
            return when (m) {
                1 -> "كل دقيقة"
                2 -> "كل دقيقتين"
                in 3..10 -> "كل $m دقائق"
                else -> "كل $m دقيقة"
            }
        }
        val hours = m / 60
        val rem = m % 60
        if (rem == 0) {
            return when (hours) {
                1 -> "كل ساعة"
                2 -> "كل ساعتين"
                in 3..10 -> "كل $hours ساعات"
                else -> "كل $hours ساعة"
            }
        }
        val hoursPart = when (hours) {
            1 -> "ساعة"
            2 -> "ساعتين"
            in 3..10 -> "$hours ساعات"
            else -> "$hours ساعة"
        }
        val minsPart = when (rem) {
            1 -> "دقيقة"
            2 -> "دقيقتين"
            in 3..10 -> "$rem دقائق"
            else -> "$rem دقيقة"
        }
        return "كل $hoursPart و $minsPart"
    }
}
