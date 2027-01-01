package com.example.simplecontroller.ui

import com.example.simplecontroller.io.*
import com.example.simplecontroller.model.*
import com.example.simplecontroller.net.scx2.Scx2CanonicalOutput
import com.example.simplecontroller.net.scx2.Scx2Output
import org.junit.Assert.*
import org.junit.Test

class DriveParityTest {
    private class Fixture : ButtonAimPayloadTransport, ButtonAimPayloadScheduler {
        private val canonical = Scx2CanonicalOutput()
        private val scheduled = mutableListOf<Pair<Long, () -> Unit>>()
        val gamepad get() = canonical.state.gamepad
        val surface = DriveSession(ButtonAimPayloadExecutor(this, this), this, 1f)
        fun begin(time: Long = 0L, x: Float = 0f, nitro: String = "X360LS") =
            surface.begin(x, 0f, time, nitro, true)
        fun steer(x: Float, y: Float): Float {
            surface.observe(x, y, true, 48f, 4f)
            return surface.steer(x, y, 48f, 4f)
        }
        override fun sendCommand(command: String) {
            check(canonical.accept(command)) { command }
            check(gamepad.leftTrigger == 0 || gamepad.rightTrigger == 0) { "Pedal overlap" }
        }
        override fun sendKey(key: String, pressed: Boolean) = error(key)
        override fun sendStickMacro(stickName: String, x: Float, y: Float) = error(stickName)
        override fun onCameraFollow(command: String) = error(command)
        override fun onScrollToggle() = error("scroll")
        override fun onReleaseAll() = error("stop")
        override fun schedule(delayMs: Long, task: () -> Unit): ButtonAimScheduledTask {
            scheduled += delayMs to task
            return ButtonAimScheduledTask {} // Late callbacks after cancellation must be harmless.
        }
        fun runTimers(ms: Long) = scheduled.filter { it.first == ms }.forEach { it.second() }
    }

    private fun bundledStarter(asset: String): String {
        val path = "src/main/assets/starters/$asset.json"
        return listOf(java.io.File(path), java.io.File("app/$path")).first { it.isFile }.readText()
    }

    private val standardButtons = setOf(
        "X360A", "X360B", "X360X", "X360Y", "X360LB", "X360RB", "LT:1.0", "RT:1.0",
        "X360LS", "X360RS", "X360BACK", "X360START"
    )

    private fun checkGeometry(page: ControllerPage) {
        for ((orientation, width, height) in listOf(
            Triple(LayoutOrientation.PORTRAIT, 720f, 1190f),
            Triple(LayoutOrientation.LANDSCAPE, 1400f, 550f)
        )) {
            assertEquals(page.controls.size, page.geometryFor(orientation)!!.controls.size)
            val controls = page.controlsForOrientation(orientation, width, height)
            for ((index, c) in controls.withIndex()) {
                assertTrue(c.x >= 0 && c.y >= 0 && c.x + c.w <= width && c.y + c.h <= height)
                for (other in controls.drop(index + 1)) {
                    assertTrue("${c.name} overlaps ${other.name}", c.x + c.w <= other.x ||
                        other.x + other.w <= c.x || c.y + c.h <= other.y || other.y + other.h <= c.y)
                }
            }
        }
    }

    @Test fun palworldStarter_hasFullControlsAndNavigation() {
        val loaded = decodeControllerProfileTransfer(bundledStarter("palworld"), "fallback")
        assertEquals("Palworld", loaded.suggestedName)
        assertTrue(loaded.result.warnings.joinToString(), loaded.result.warnings.isEmpty())
        val profile = loaded.result.profile
        assertNull(validateControllerProfileForSave(profile))
        assertTrue(profile.safeControlArea)
        assertEquals(listOf("Play", "Pals", "Controls"), profile.pages.map { it.name })
        val (play, pals, keys) = profile.pages
        assertEquals(play.id, profile.homePageId)
        fun targets(page: ControllerPage) = page.controls.filter { it.pageAction == PageAction.GO_TO }
            .map { it.pageTargetId }.toSet()
        assertEquals(setOf(pals.id, keys.id), targets(play))
        assertEquals(setOf(play.id, keys.id), targets(pals))
        assertEquals(setOf(play.id), targets(keys))
        assertTrue(keys.controls.map { it.payload }.containsAll(
            standardButtons + setOf("X360UP", "X360DOWN", "X360LEFT", "X360RIGHT")
        ))
        assertFalse(play.controls.single { it.payload == "STICK_L" }.autoCenter)
        assertTrue(play.controls.single { it.payload == "STICK_R" }.autoCenter)
        val aim = play.controls.single { it.name == "Aim + fire" }
        assertEquals("LT:1.0,RT:1.0", aim.payload)
        assertTrue(aim.buttonAimEnabled)
        assertEquals(ButtonAimOutput.RIGHT_STICK, aim.buttonAimOutput)
        profile.pages.forEach(::checkGeometry)
    }

    private fun demo(): ControllerProfile {
        val path = "profiles/One-finger-demo.simplecontroller-profile.json"
        val file = listOf(java.io.File(path), java.io.File("../$path")).first { it.isFile }
        assertEquals(file.readText(), bundledStarter("one_finger_demo"))
        val loaded = decodeControllerProfileTransfer(file.readText(), "fallback")
        assertEquals("One-finger demo", loaded.suggestedName)
        assertTrue(loaded.result.warnings.joinToString(), loaded.result.warnings.isEmpty())
        return loaded.result.profile
    }

    @Test fun oneFingerDemo_roundTripsWithoutRepairsAndFitsBothOrientations() {
        val profile = demo()
        assertNull(validateControllerProfileForSave(profile))
        assertTrue(profile.safeControlArea)
        assertEquals(12, profile.aimStartBoostPercent)
        assertEquals(listOf("Walk", "Drive"), profile.pages.map { it.name })
        assertEquals(profile, decodeControllerProfileTransfer(
            encodeControllerProfileTransfer("Demo", profile), "fallback").result.profile)
        val pages = ControllerPageSession(profile.homePageId, profile.pages.map { it.id })
        for (page in profile.pages) {
            assertEquals(page.id, pages.activePageId)
            val go = page.controls.single { it.pageAction == PageAction.GO_TO }
            assertTrue(pages.perform(go.pageAction, go.pageTargetId, {}, {}).changed)
            assertTrue(page.controls.single { it.name == "D-pad" }.buttonAimOutput == ButtonAimOutput.DPAD)
            assertTrue(page.controls.map { it.payload }.containsAll(standardButtons + setOf("STICK_L", "STICK_R")))
            assertTrue(page.controls.allCenterByDefault())
            val toggle = LiveCenter.parse(page.controls.single { it.name == "Auto" }.payload)!!
            assertFalse(toggle.apply(true))
            assertTrue(toggle.apply(false))
            checkGeometry(page)
        }
        assertEquals(profile.homePageId, pages.activePageId)
    }

    @Test fun oneFingerDemo_activatesFocusHoldToggleTripleTapAndDriveWithNitro() {
        val profile = demo()
        val walk = profile.pages.first().controls.associateBy { it.name }
        val f = Fixture()
        val executor = ButtonAimPayloadExecutor(f, f)
        val aim = AimHoldGesture(walk.getValue("Aim + Focus"), f, executor, 1f, {})
        assertTrue(aim.down(2f, 2f, 0, true))
        assertEquals(65535, f.gamepad.leftTrigger)
        aim.up(1001)
        assertTrue(aim.latched)
        assertEquals(768, f.gamepad.buttons)
        f.runTimers(150)
        assertEquals(0, f.gamepad.buttons)
        assertEquals(65535, f.gamepad.leftTrigger)
        aim.reset()
        val toggle = ButtonTapGestures(walk.getValue("RB"), f, executor, {})
        toggle.down(0, true)
        toggle.up(50, true)
        assertEquals(32, f.gamepad.buttons)
        toggle.down(600, true)
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        val repeat = ButtonTapGestures(walk.getValue("A"), f, executor, {})
        repeat.down(0, true)
        repeat.up(1001, true)
        assertTrue(repeat.latched)
        assertEquals(1, f.gamepad.buttons)
        repeat.down(1300, true)
        repeat.up(1350, true)
        for (ms in listOf(2000L, 2090L, 2180L)) {
            repeat.down(ms, true)
            repeat.up(ms + 30, true)
        }
        assertTrue(repeat.repeating)
        f.runTimers(70)
        assertEquals(1, f.gamepad.buttons)
        repeat.reset()
        val pad = profile.pages.last().controls.single { it.name == "Drive + Brake" }
        assertEquals(ButtonAimStickInputMapping.DRIVE_AND_BRAKE, pad.buttonAimStickInputMapping)
        f.begin(nitro = pad.buttonAimNitroPayload)
        f.surface.lift(50)
        f.begin(140, nitro = pad.buttonAimNitroPayload)
        assertEquals(256, f.gamepad.buttons)
        assertEquals(65535, f.gamepad.rightTrigger)
        f.surface.steer(0f, 99f, pad.buttonAimStickFullDisplacementPx, pad.buttonAimStickDeadzonePx)
        assertEquals(65535, f.gamepad.leftTrigger)
        f.surface.cancel()
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
    }

    @Test fun brakeMaintainsItsSignAndPedalThroughCenterAndSidewaysDrift() {
        val f = Fixture()
        f.begin()
        assertEquals(65535, f.gamepad.rightTrigger)
        assertEquals(22f, f.steer(22f, 1f))
        assertEquals(22f, f.steer(22f, 27f))
        assertEquals(65535, f.gamepad.rightTrigger)
        assertEquals(-28f, f.steer(22f, 28f))
        assertEquals(65535, f.gamepad.leftTrigger)
        assertEquals(0f, f.steer(0f, 0f), 0f)
        assertEquals(65535, f.gamepad.leftTrigger)
        assertEquals(20f, f.steer(10f, -20f))
        assertEquals(-26f, f.steer(29f, 26f))
        assertEquals(-34f, f.steer(-34f, 26f))
        assertEquals(65535, f.gamepad.rightTrigger)
        f.surface.lift(130)
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        assertFalse(f.surface.hasState)
    }

    @Test fun coalescedBrakeSampleChoosesBrakeWhenEndingNearDiagonal() {
        val f = Fixture()
        f.begin()
        f.surface.observe(0f, 40f, true, 48f, 4f)
        assertEquals(65535, f.gamepad.rightTrigger)
        assertEquals(-26f, f.steer(29f, 26f))
        assertEquals(65535, f.gamepad.leftTrigger)
        f.surface.cancel()
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
    }

    @Test fun nitroPressEndsAt200msWithoutInterruptingSteeringOrBrakes() {
        val f = Fixture()
        f.begin()
        f.surface.lift(90)
        f.begin(220)
        assertEquals(256, f.gamepad.buttons)
        f.steer(0f, 18f)
        assertEquals(256, f.gamepad.buttons)
        f.runTimers(200)
        assertEquals(0, f.gamepad.buttons)
        assertEquals(65535, f.gamepad.leftTrigger)
        f.surface.lift(550)
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        assertFalse(f.surface.hasState)
    }

    @Test fun allSelectableNitroActionsAreDigitalAndReleasedAfterALift() {
        for (action in DriveButtons.choices.keys) {
            val f = Fixture()
            f.begin(nitro = action)
            f.surface.lift(32)
            f.begin(109, nitro = action)
            f.surface.lift(120)
            assertEquals(action.isEmpty(), f.gamepad == Scx2Output.NEUTRAL)
            f.runTimers(200)
            assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        }
    }

    @Test fun otherControlsMovementTimeoutCancelAndThirdTapsNeverBoostAccidentally() {
        for (scenario in 0..7) {
            val f = Fixture()
            f.begin()
            if (scenario == 0) f.steer(0f, 7f)
            if (scenario == 1) f.surface.observe(1f, 1f, false, 48f, 4f)
            f.surface.lift(if (scenario == 2) 251L else 40L)
            when (scenario) {
                3 -> f.surface.interruptTaps()
                4 -> f.surface.cancel()
                5 -> {
                    f.begin(100)
                    f.surface.lift(150)
                    f.begin(180)
                    f.surface.lift(200)
                    f.runTimers(200)
                }
            }
            f.begin(if (scenario == 6) 391 else 320, if (scenario == 7) 25f else 0f)
            assertEquals("case $scenario", 0, f.gamepad.buttons)
            f.surface.cancel()
            f.runTimers(351)
            assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        }
    }

    @Test fun releaseAllCancelsOngoingNitroWithoutAffectingTheNextPress() {
        val f = Fixture()
        f.begin()
        f.surface.lift(90)
        f.begin(200)
        f.surface.cancel()
        assertEquals(Scx2Output.NEUTRAL, f.gamepad)
        f.begin(220)
        f.runTimers(200)
        assertEquals(65535, f.gamepad.rightTrigger)
        assertEquals(0, f.gamepad.buttons)
        f.surface.cancel()
    }

    private fun button() = Control("drive", ControlType.BUTTON, 1f, 2f, 55f, 85f, "RT:1.0",
        buttonAimEnabled = true, buttonAimOutput = ButtonAimOutput.LEFT_STICK,
        buttonAimStickInputMapping = ButtonAimStickInputMapping.DRIVE_AND_BRAKE,
        buttonAimNitroPayload = "X360LS")
    private fun profile(control: Control) = ControllerProfile(homePageId = "home", aimStartBoostPercent = 12,
        pages = listOf(ControllerPage("home", "Base", listOf(control))))

    @Test fun backupRestoresSteeringBoostAndReusablePresetsWithoutChangingOldProfiles() {
        val control = button()
        val old = button().copy(buttonAimStickInputMapping = ButtonAimStickInputMapping.STANDARD,
            buttonAimNitroPayload = "")
        val saved = checkNotNull(control.captureButtonAimProfile("baf74ace-215c-404c-8805-1436138c3a11", "Drive", 12))
        val all = ControllerProfilesBackup(activeControllerProfileName = "Race",
            controllerProfiles = listOf(NamedControllerProfile("Race", profile(control)),
                NamedControllerProfile("Old", profile(old).copy(aimStartBoostPercent = 0))),
            buttonAimProfiles = listOf(saved))
        val restored = decodeControllerProfilesBackup(encodeControllerProfilesBackup(all)).backup
        val race = restored.controllerProfiles.first().profile
        assertEquals(12, race.aimStartBoostPercent)
        assertEquals(control, race.pages.single().controls.single())
        assertEquals(18, race.formatVersion)
        assertEquals(5, restored.controllerProfiles.last().profile.formatVersion)
        assertEquals(0, restored.controllerProfiles.last().profile.aimStartBoostPercent)
        assertEquals(10, restored.buttonAimProfiles.single().schemaVersion)
        assertFalse(saved.applyAimTuningTo(old))
        assertTrue(saved.applyCompleteTo(old))
        assertEquals(control, old)
        assertNotNull(saved.copy(schemaVersion = 9).validationError())
    }

    @Test fun applyingOnlySteeringFeelPreservesPedalsAndNitroChoice() {
        val preset = checkNotNull(button().captureButtonAimProfile("drive", "Drive", 0))
        val other = button().copy(buttonAimNitroPayload = "X360A", buttonAimSensitivity = 2f)
        assertTrue(preset.applyAimTuningTo(other))
        assertEquals(1f, other.buttonAimSensitivity)
        assertEquals("X360A", other.buttonAimNitroPayload)
        val steering = button().copy(buttonAimStickInputMapping = ButtonAimStickInputMapping.VERTICAL_TO_HORIZONTAL,
            buttonAimInvertX = true, buttonAimNitroPayload = "")
        val target = steering.copy(buttonAimStickInputMapping = ButtonAimStickInputMapping.STANDARD,
            buttonAimInvertX = false, payload = "LT:1.0")
        assertTrue(steering.captureButtonAimProfile("a", "Up/down", 0)!!.applyAimTuningTo(target))
        assertTrue(target.buttonAimInvertX)
        assertEquals(ButtonAimStickInputMapping.VERTICAL_TO_HORIZONTAL, target.buttonAimStickInputMapping)
        assertEquals("LT:1.0", target.payload)
    }

    @Test fun scopedAimPresetsPreserveTheLockAndTimedPress() {
        val scoped = button().copy(buttonAimStickInputMapping = ButtonAimStickInputMapping.STANDARD,
            buttonAimOutput = ButtonAimOutput.RIGHT_STICK, buttonAimNitroPayload = "",
            payload = "LT:0.8,X360RS(D200)(U200)", holdToLatchAimEnabled = true)
        val saved = checkNotNull(scoped.captureButtonAimProfile("scope", "Scoped", 20))
        val ordinary = button()
        assertTrue(saved.applyCompleteTo(ordinary))
        assertEquals(scoped, ordinary)
        assertNotNull(saved.copy(schemaVersion = 9).validationError())
    }

    @Test fun driveSettingsRejectInvalidActionsAndUnexpectedPayloads() {
        assertNull(validateControllerProfileForSave(profile(button())))
        for (invalid in listOf(button().copy(payload = "RT:0.7"), button().copy(holdToggle = true),
                button().copy(buttonAimInvertX = true), button().copy(buttonAimOutput = ButtonAimOutput.MOUSE),
                button().copy(buttonAimNitroPayload = "X360LS,X360A"),
                button().copy(buttonAimNitroPayload = "X360B(U200)"),
                button().copy(buttonAimStickUsesTouchPosition = true))) {
            assertNotNull(validateControllerProfileForSave(profile(invalid)))
        }
        assertNotNull(validateControllerProfileForSave(profile(button()).copy(aimStartBoostPercent = 21)))
    }

    @Test fun boostIsMonotoneImmediateRadialAndGoneAtFortyPercent() {
        var previous = 0f
        for (i in 0..1000) {
            val x = i / 1000f
            val (value, y) = boostAimStart(x, 0f, 20)
            assertTrue(value >= previous && value >= x)
            if (i in 1..399) assertTrue(value > x)
            if (i >= 400) assertEquals(x, value)
            assertEquals(0f, y)
            previous = value
        }
        val (x, y) = boostAimStart(0.01f, -0.02f, 12)
        assertTrue(x > 0.01f)
        assertEquals(-2 * x, y, 0.00001f)
        assertEquals(0.01f to 0.02f, boostAimStart(0.01f, 0.02f, 0))
    }

    @Test fun onlyPlainLtRightStickButtonsUseAimStartBoost() {
        val aim = button().copy(buttonAimStickInputMapping = ButtonAimStickInputMapping.STANDARD,
            buttonAimOutput = ButtonAimOutput.RIGHT_STICK, buttonAimNitroPayload = "", payload = "LT:0.5,RT:1.0(R120)")
        assertTrue(aim.isDirectTriggerAim())
        assertTrue(aim.copy(payload = "LT:1,X360LS,X360RS", holdToLatchAimEnabled = true).isDirectTriggerAim())
        assertFalse(aim.copy(payload = "RT:1.0").isDirectTriggerAim())
        assertFalse(aim.copy(payload = "LT:1(D100)").isDirectTriggerAim())
        assertFalse(aim.copy(payload = "LT:0.5P1").isDirectTriggerAim())
        assertFalse(aim.copy(buttonAimOutput = ButtonAimOutput.LEFT_STICK).isDirectTriggerAim())
        assertFalse(aim.copy(buttonAimOneShotAlternateEnabled = true).isDirectTriggerAim())
    }
}
