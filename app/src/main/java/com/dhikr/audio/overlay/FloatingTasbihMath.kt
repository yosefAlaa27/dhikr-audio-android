package com.dhikr.audio.overlay

import java.util.Locale

/**
 * Pure testable math & formatting utilities for the floating transparent mini Tasbih counter.
 */
object FloatingTasbihMath {

    const val MAX_COUNT = 9999
    const val MIN_DIAMETER_DP = 30
    const val MAX_DIAMETER_DP = 68
    const val DEFAULT_DIAMETER_DP = 44

    const val MIN_OPACITY_PERCENT = 25
    const val MAX_OPACITY_PERCENT = 90
    const val DEFAULT_OPACITY_PERCENT = 55

    fun increment(current: Int): Int = (current.coerceAtLeast(0) + 1).coerceAtMost(MAX_COUNT)

    fun clampCount(count: Int): Int = count.coerceIn(0, MAX_COUNT)

    fun clampDiameterDp(dp: Int): Int = dp.coerceIn(MIN_DIAMETER_DP, MAX_DIAMETER_DP)

    fun clampOpacityPercent(percent: Int): Int = percent.coerceIn(MIN_OPACITY_PERCENT, MAX_OPACITY_PERCENT)

    /**
     * Always formats digits in Western/English numerals (0..9999), regardless of Arabic device locale.
     */
    fun formatEnglishCount(count: Int): String =
        String.format(Locale.US, "%d", clampCount(count))

    /**
     * Computes ideal text size (in sp) so even "9999" fits cleanly inside ultra-small diameters (30dp+).
     */
    fun textSizeSpFor(diameterDp: Int, count: Int): Float {
        val d = clampDiameterDp(diameterDp).toFloat()
        val digits = formatEnglishCount(count).length
        val factor = when (digits) {
            1 -> 0.42f
            2 -> 0.37f
            3 -> 0.31f
            else -> 0.25f
        }
        return (d * factor).coerceIn(7.5f, 24f)
    }

    enum class DockSide {
        NONE,
        LEFT,
        RIGHT
    }

    /**
     * Determines whether releasing the bubble at [xPx] should snap & dock to the left or right wall.
     */
    fun detectWallDock(
        xPx: Int,
        bubbleWidthPx: Int,
        screenWidthPx: Int,
        thresholdPx: Int
    ): DockSide {
        if (xPx <= thresholdPx) return DockSide.LEFT
        if (xPx + bubbleWidthPx >= screenWidthPx - thresholdPx) return DockSide.RIGHT
        return DockSide.NONE
    }
}
