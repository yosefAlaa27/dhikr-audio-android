package com.dhikr.audio.audio

import java.util.Locale
import kotlin.math.abs

/**
 * Supported playback speed presets from 1.0x up to 2.0x (1.0, 1.25, 1.5, 1.75, 2.0).
 */
object PlaybackSpeed {

    const val MIN_SPEED = 1.0f
    const val MAX_SPEED = 2.0f
    const val DEFAULT_SPEED = 1.0f

    val PRESETS: List<Float> = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

    fun clamp(speed: Float): Float =
        if (speed.isNaN() || speed.isInfinite()) DEFAULT_SPEED else speed.coerceIn(MIN_SPEED, MAX_SPEED)

    fun snapToNearestPreset(speed: Float): Float {
        val clamped = clamp(speed)
        return PRESETS.minByOrNull { abs(it - clamped) } ?: DEFAULT_SPEED
    }

    fun nextPreset(current: Float): Float {
        val snapped = snapToNearestPreset(current)
        val idx = PRESETS.indexOf(snapped)
        return if (idx < 0 || idx >= PRESETS.lastIndex) PRESETS.first() else PRESETS[idx + 1]
    }

    fun formatLabel(speed: Float): String {
        val s = clamp(speed)
        return when {
            abs(s - 1.0f) < 0.01f -> "1x"
            abs(s - 1.25f) < 0.01f -> "1.25x"
            abs(s - 1.5f) < 0.01f -> "1.5x"
            abs(s - 1.75f) < 0.01f -> "1.75x"
            abs(s - 2.0f) < 0.01f -> "2x"
            else -> String.format(Locale.US, "%.2fx", s)
        }
    }
}
