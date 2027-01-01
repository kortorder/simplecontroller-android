package com.example.simplecontroller.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class StickEdgeSelectionTest {
    private val stick = Control("stick", ControlType.STICK, 0f, 0f, 140f, 140f, "STICK_L",
        stickPlusMode = true, upCommand = "", upBoostCommand = "X360LS",
        upSuperBoostCommand = "X360A(U100)", rightSuperBoostCommand = "AUTO_CENTER_TOGGLE",
        boostThreshold = 0.5f, superBoostThreshold = 0.99f, stickPlusEdgeRearmHysteresis = 0.04f)
    private val edges = StickEdgeSelection()
    private fun up(amount: Float) = edges.select(stick, 0f, -amount)[StickDirection.UP]

    @Test fun timedEdgeNeedsInwardTravelToTriggerAgain() {
        assertEquals(DirectionalStickStage.BOOST, up(0.98f))
        assertEquals(DirectionalStickStage.SUPER, up(0.99f))
        assertEquals(DirectionalStickStage.SUPER, up(0.97f))
        assertEquals(DirectionalStickStage.SUPER, up(1f))
        assertEquals(DirectionalStickStage.BOOST, up(0.95f))
        assertEquals(DirectionalStickStage.SUPER, up(0.99f))
        edges.reset()
        assertEquals(DirectionalStickStage.BOOST, up(0.97f))
    }

    @Test fun historicalThresholdsStayStrictAndSteadyPressesDoNotStick() {
        stick.stickPlusEdgeRearmHysteresis = null
        assertEquals(DirectionalStickStage.BOOST, up(0.99f))
        assertEquals(DirectionalStickStage.SUPER, up(1f))
        assertEquals(DirectionalStickStage.BOOST, up(0.98f))
        stick.stickPlusEdgeRearmHysteresis = 0.08f
        for (payload in listOf("X360A", "X360A(R100)(U30)")) {
            stick.upSuperBoostCommand = payload
            assertEquals(DirectionalStickStage.SUPER, up(1f))
            assertEquals(DirectionalStickStage.BOOST, up(0.98f))
        }
    }

    @Test fun outwardTravelAndIndependentDirectionsTakeEffectImmediately() {
        stick.extendedBoost = ExtendedBoostSettings(enabled = true, mode = ExtendedBoostMode.ADD_OUTER_STAGE,
            outerCommands = DirectionalCommands(up = "X360Y(U50)"))
        assertEquals(DirectionalStickStage.SUPER, up(1f))
        assertEquals(DirectionalStickStage.OUTER, up(1.25f))
        val both = edges.select(stick, 0.99f, -1.23f)
        assertEquals(DirectionalStickStage.OUTER, both[StickDirection.UP])
        assertEquals(DirectionalStickStage.SUPER, both[StickDirection.RIGHT])
        assertEquals(DirectionalStickStage.SUPER, up(1.19f))
        assertNull(up(0f))
    }

    @Test fun customThresholdsAndAutoCenterCanShareTheSameStick() {
        val local = CenterEdges()
        val toggles = mutableListOf<LiveCenter>()
        stick.extendedBoost = ExtendedBoostSettings(enabled = true)
        fun sample(value: Float) {
            val selected = edges.select(stick, value, -value)
            local.update(stick, value, -value, selected) { toggles += it }
        }
        sample(0.74f)
        assertTrue(toggles.isEmpty())
        sample(0.75f)
        sample(0.72f)
        sample(0.75f)
        assertEquals(listOf(LiveCenter.TOGGLE), toggles)
        sample(0.70f)
        sample(0.75f)
        assertEquals(2, toggles.size)
        assertEquals(DirectionalStickStage.SUPER, up(0.72f))
    }

    @Test fun rearmThresholdSurvivesSaveAndPresetApplicationOnlyInNewFormats() {
        val profile = ControllerProfile(homePageId = "p", pages = listOf(ControllerPage("p", "Walk", listOf(stick))))
        assertEquals(INTERACTIVE_CONTROLLER_PROFILE_FORMAT_VERSION, profile.requiredFormatVersion())
        val preset = requireNotNull(stick.captureStickDirectionalProfile("test", "Edges", 2))
        assertEquals(7, preset.requiredSchemaVersion())
        val restored = Json.decodeFromString(StickDirectionalProfile.serializer(),
            Json.encodeToString(StickDirectionalProfile.serializer(), preset))
        val target = stick.copy(stickPlusEdgeRearmHysteresis = null, autoCenter = false)
        assertTrue(restored.applyCommandsTo(target))
        assertEquals(stick.stickPlusEdgeRearmHysteresis, target.stickPlusEdgeRearmHysteresis)
        assertFalse(target.autoCenter)
        assertNotNull(restored.copy(schemaVersion = 6).validationError())
        assertNull(stick.copy(stickPlusEdgeRearmHysteresis = 0.26f).captureStickDirectionalProfile("test", "Bad", 3))
        assertEquals(7, stick.copy(stickPlusEdgeRearmHysteresis = null)
            .captureStickDirectionalProfile("test", "Center", 4)?.schemaVersion)
    }
}
