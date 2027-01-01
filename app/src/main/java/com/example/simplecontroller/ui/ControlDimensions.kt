package com.example.simplecontroller.ui

import kotlin.math.roundToInt

// The size sliders are integral and may show only part of a scaled layout's range.
internal fun dimensionSliderPosition(original: Float, maximum: Int): Int =
    original.roundToInt().coerceIn(1, maximum)

internal fun dimensionAfterEdit(original: Float, progress: Int, maximum: Int): Float {
    if (original > 0f && original.isFinite() && progress == dimensionSliderPosition(original, maximum)) {
        return original
    }
    return progress.coerceIn(40, maximum).toFloat()
}
