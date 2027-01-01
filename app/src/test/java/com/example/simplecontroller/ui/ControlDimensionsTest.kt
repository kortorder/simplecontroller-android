package com.example.simplecontroller.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ControlDimensionsTest {
    @Test fun changingTheActionKeepsTheSizeIncludingScaledAndTinyControls() {
        for (original in listOf(23.75f, 39f, 90.5f, 600f, 757.25f)) {
            val displayed = dimensionSliderPosition(original, 600)
            assertEquals(original, dimensionAfterEdit(original, displayed, 600), 0f)
        }
    }
    @Test fun intentionalChangesStillApplyIndependentlyAndKeepTheResizeFloor() {
        assertEquals(72f, dimensionAfterEdit(24f, 72, 600), 0f)
        assertEquals(40f, dimensionAfterEdit(88f, 5, 600), 0f)
    }
}
