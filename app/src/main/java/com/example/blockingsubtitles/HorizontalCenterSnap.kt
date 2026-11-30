package com.example.blockingsubtitles

import kotlin.math.abs

internal class HorizontalCenterSnap(private val density: Float) {
    var isSnapped = false
        private set

    fun align(position: Float, centeredPosition: Float): Float {
        val thresholdDp = if (isSnapped) 20f else 12f
        isSnapped = abs(position - centeredPosition) <= thresholdDp * density
        return if (isSnapped) centeredPosition else position
    }

    fun reset() {
        isSnapped = false
    }
}
