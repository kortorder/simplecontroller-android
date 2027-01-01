package com.example.simplecontroller.io

import com.example.simplecontroller.model.*
import org.junit.Assert.*
import org.junit.Test

class LegacyLayoutFieldsTest {
    @Test fun keepInactiveGesturesOutOfLegacyFilesAndRoundTripNewChoices() {
        val button = Control("face", ControlType.BUTTON, 1f, 1f, 32f, 32f, "X360A")
        val legacy = ControllerProfile(homePageId = "p", pages = listOf(
            ControllerPage("p", "Walk", listOf(button))
        ))
        val oldJson = encodeControllerProfile(legacy)
        for (key in listOf("tapToHoldEnabled", "doubleTapRepeatEnabled", "tripleTapRepeatEnabled",
            "centerLeftStickBeforePress", "holdToLatchAimEnabled", "holdFiresImmediately",
            "buttonAimStickInputMapping", "buttonAimInvertX", "buttonAimNitroPayload",
            "stickPlusEdgeRearmHysteresis", "aimStartBoostPercent")) {
            assertFalse(key, oldJson.contains("\"$key\""))
        }
        assertEquals(oldJson, encodeControllerProfile(decodeControllerProfile(oldJson, "default").profile))
        button.tripleTapRepeatEnabled = true
        val active = legacy.copy(aimStartBoostPercent = 12)
        val restored = decodeControllerProfile(encodeControllerProfile(active), "default").profile
        assertEquals(18, restored.formatVersion)
        assertTrue(restored.pages.single().controls.single().tripleTapRepeatEnabled)
        assertEquals(12, restored.aimStartBoostPercent)
    }
}
