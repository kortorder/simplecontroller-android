package com.example.simplecontroller.ui

import com.example.simplecontroller.model.*
import com.example.simplecontroller.net.PhoneOutputCoordinator
import com.example.simplecontroller.net.scx2.Scx2CanonicalOutput
import com.example.simplecontroller.net.scx2.Scx2Output
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ButtonTapGesturesTest {
    private class Timer : ButtonAimPayloadScheduler {
        private data class Pending(val whenMs: Long, val fire: () -> Unit, var canceled: Boolean = false)
        private val events = mutableListOf<Pending>()
        var now = 0L
        override fun schedule(delayMs: Long, task: () -> Unit): ButtonAimScheduledTask {
            val event = Pending(now + delayMs, task)
            events += event
            return ButtonAimScheduledTask { event.canceled = true }
        }
        fun advance(ms: Long) {
            val until = now + ms
            while (true) {
                val first = events.minByOrNull { it.whenMs } ?: break
                if (first.whenMs > until) break
                events.remove(first)
                now = first.whenMs
                if (!first.canceled) first.fire()
            }
            now = until
        }
        fun stale() { events.filter { it.canceled }.forEach { it.fire() } }
    }
    private val timer = Timer()
    private val frames = mutableListOf<String>()
    private val output = Scx2CanonicalOutput()
    private val game get() = output.state.gamepad
    private val executor = ButtonAimPayloadExecutor(object : ButtonAimPayloadTransport {
        override fun sendCommand(command: String) { frames += command; check(output.accept(command)) }
        override fun sendKey(key: String, pressed: Boolean) { frames += "key/$key/$pressed" }
        override fun sendStickMacro(stickName: String, x: Float, y: Float) = error("Unexpected stick")
        override fun onCameraFollow(command: String) = error("Unexpected camera")
        override fun onScrollToggle() = error("Unexpected scroll")
        override fun onReleaseAll() = error("Unexpected stop")
    }, timer)
    private fun button(payload: String = "X360A") =
        Control("button", ControlType.BUTTON, 0f, 0f, 100f, 100f, payload)
    private fun aim(payload: String) = button(payload).apply {
        buttonAimEnabled = true
        buttonAimOutput = ButtonAimOutput.RIGHT_STICK
        buttonAimStickDeadzonePx = 2f
        holdDurationMs = 1000
        holdToLatchAimEnabled = true
    }
    private fun Control.lock() = AimHoldGesture(this, timer, executor, 1f, {})
    private fun Control.taps() = ButtonTapGestures(this, timer, executor, {})
    private fun AimHoldGesture.touch(ms: Long = 50, dx: Float = 0f) {
        assertTrue(down(40f, 40f, timer.now, true))
        observe(40f + dx, 40f, 100f, 100f)
        observe(40f, 40f, 100f, 100f)
        timer.advance(ms)
        up(timer.now)
    }
    private fun ButtonTapGestures.tap(ms: Long = 40L, direct: Boolean = true) {
        down(timer.now, direct)
        timer.advance(ms)
        up(timer.now, direct)
        timer.advance(20)
    }

    @Test fun ordinaryToggleRemainsHeldUntilAnotherDown() {
        val tap = button("LT:0.5,X360A").apply { tapToHoldEnabled = true }.taps()
        tap.tap()
        assertTrue(tap.latched)
        assertEquals(Scx2Output.pressure(0.5), game.leftTrigger)
        assertEquals(1, game.buttons)
        tap.down(timer.now, true)
        assertFalse(tap.latched)
        assertEquals(Scx2Output.NEUTRAL, game)
        tap.up(timer.now, true)
        timer.advance(5000)
        assertFalse(tap.busy)
    }

    @Test fun tripleTapRepeatNeedsThreeCompletedTapsAndStartsAfterARealRelease() {
        val tap = button("X360Y").apply { holdToggle = true; tripleTapRepeatEnabled = true }.taps()
        repeat(2) { tap.tap() }
        assertFalse(tap.latched)
        tap.down(timer.now, true)
        assertEquals(8, game.buttons)
        assertFalse(tap.latched)
        tap.up(timer.now, true)
        assertEquals(0, game.buttons)
        assertTrue(tap.repeating)
        timer.advance(49)
        assertEquals(0, game.buttons)
        timer.advance(1)
        assertEquals(8, game.buttons)
        timer.advance(250)
        assertEquals(6, frames.count { it == "X360Y_HOLD" })
        tap.tap()
        assertFalse(tap.repeating)
        timer.stale()
        timer.advance(5000)
        assertEquals(6, frames.count { it == "X360Y_HOLD" })
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun holdOnSecondTapWinsAndDoesNotRepeat() {
        val tap = button().apply { holdToggle = true; doubleTapRepeatEnabled = true }.taps()
        tap.tap()
        tap.tap(500)
        assertTrue(tap.latched)
        assertFalse(tap.repeating)
        timer.advance(3000)
        assertEquals(1, game.buttons)
        tap.tap()
        assertEquals(0, game.buttons)
        assertEquals(2, frames.count { it == "X360A_HOLD" })
    }

    @Test fun immediateHoldEnablesNormalShortPressAndSteadyLock() {
        val tap = button().apply { holdToggle = true; holdFiresImmediately = true }.taps()
        tap.down(timer.now, true)
        assertEquals(1, game.buttons)
        timer.advance(499)
        tap.up(timer.now, true)
        assertFalse(tap.latched)
        assertEquals(0, game.buttons)
        tap.tap(500)
        assertTrue(tap.latched)
        assertEquals(1, game.buttons)
        tap.reset()
        assertEquals(0, game.buttons)
    }

    @Test fun handoffsTimeoutAndInterleavingNeverPrimeRepeat() {
        val tap = button().apply { doubleTapRepeatEnabled = true }.taps()
        tap.tap()
        tap.tap(direct = false)
        tap.tap()
        timer.advance(301)
        tap.tap()
        tap.interruptTaps()
        tap.tap()
        tap.tap(251)
        assertFalse(tap.latched)
        tap.tap()
        tap.tap()
        assertTrue(tap.latched)
        tap.reset()
        timer.stale()
        timer.advance(1000)
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun focusSendsFreshChordsForOnAndOffAndLeavesYUsable() {
        val focus = button("X360RS,X360LS").apply { tapToHoldEnabled = true; name = " Focus " }.taps()
        focus.tap()
        assertEquals(768, game.buttons)
        val interact = executor.activate(ButtonAimPayloadOwner.BASE, "X360Y") as ButtonAimPayloadActivationResult.Activated
        assertEquals(776, game.buttons)
        focus.tap()
        assertFalse(focus.latched)
        timer.advance(30)
        assertEquals(8, game.buttons)
        timer.advance(100)
        assertEquals(776, game.buttons)
        timer.advance(150)
        assertEquals(8, game.buttons)
        executor.release(interact.lease)
        assertEquals(Scx2Output.NEUTRAL, game)
        assertEquals(2, frames.count { it == "X360LS_HOLD" })
    }

    @Test fun focusSeparatesExistingClickWithoutChangingStickOrLosingItsOwner() {
        var seq = 0L
        val coordinator = PhoneOutputCoordinator("test", { seq++ }, { output.acceptFrame(it.command) {} })
        val other = coordinator.beginScope("run", "player1")
        val focus = coordinator.beginScope("focus", "player1")
        other.sendCommand("X360LS_HOLD")
        other.sendStick("R", 0.7f, 0f)
        val before = game.rightX
        assertTrue(focus.separateFocusClick())
        assertEquals(0, game.buttons)
        assertEquals(before, game.rightX)
        focus.restoreFocusOwners()
        assertEquals(256, game.buttons)
        assertTrue(focus.separateFocusClick())
        focus.sendCommand("X360LS_HOLD")
        focus.sendCommand("X360RS_HOLD")
        focus.restoreFocusOwners()
        assertEquals(768, game.buttons)
        focus.finish()
        assertEquals(256, game.buttons)
        assertEquals(before, game.rightX)
        other.finish()
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun renamedFocusRetainsOrdinaryDualClickToggle() {
        val custom = button("X360LS,X360RS").apply { tapToHoldEnabled = true; name = "Crouch" }.taps()
        custom.tap()
        timer.advance(1000)
        assertEquals(768, game.buttons)
        custom.tap()
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun immediateTriggerAimsBeforeTheThresholdAndReleasesOnEarlyLift() {
        val lock = aim("LT:0.5,X360LS,X360RS").lock()
        lock.down(20f, 20f, timer.now, true)
        assertTrue(lock.allowsMotion)
        assertEquals(Scx2Output.pressure(0.5), game.leftTrigger)
        timer.advance(999)
        assertEquals(0, game.buttons)
        lock.up(timer.now)
        timer.stale()
        timer.advance(5000)
        assertFalse(lock.latched)
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun focusSingleTapKeepsAimAndTogglesFocusDoubleTapEndsBoth() {
        val lock = aim("X360LS,LT:1.0,X360RS").lock()
        lock.touch(1000)
        assertTrue(lock.latched)
        assertFalse(lock.focusPaused)
        assertEquals(768, game.buttons)
        timer.advance(150)
        assertEquals(0, game.buttons)
        lock.touch()
        timer.advance(349)
        assertEquals(0, game.buttons)
        timer.advance(1)
        assertTrue(lock.focusPaused)
        assertEquals(768, game.buttons)
        assertEquals(65535, game.leftTrigger)
        timer.advance(250)
        lock.touch()
        timer.advance(350)
        assertFalse(lock.focusPaused)
        assertEquals(768, game.buttons)
        timer.advance(250)
        lock.touch()
        timer.advance(340)
        lock.touch(100)
        assertFalse(lock.latched)
        timer.stale()
        timer.advance(5000)
        assertEquals(3, frames.count { it == "X360LS_HOLD" })
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun scopeOneShotSurvivesLiftAndFocusWaitsForReleaseGap() {
        val lock = aim("LT:1.0,X360RS(D200)(U200)").lock()
        lock.touch(1000)
        assertTrue(lock.focusPaused)
        lock.touch()
        timer.advance(149)
        assertEquals(0, game.buttons)
        timer.advance(1)
        assertEquals(512, game.buttons)
        timer.advance(200)
        assertEquals(0, game.buttons)
        timer.advance(100)
        assertEquals(768, game.buttons)
        assertFalse(lock.focusPaused)
        timer.advance(150)
        assertEquals(0, game.buttons)
        assertEquals(65535, game.leftTrigger)
        lock.touch()
        lock.touch()
        timer.advance(1000)
        assertEquals(Scx2Output.NEUTRAL, game)
        assertEquals(2, frames.count { it == "X360RS_HOLD" })
    }

    @Test fun smallCorrectionsAndOutAndBackSamplesDoNotCountAsTaps() {
        val lock = aim("LT:1.0").lock()
        lock.touch(1000)
        repeat(4) { lock.touch(dx = 8f) }
        lock.touch()
        lock.interruptTaps()
        lock.touch()
        assertTrue(lock.latched)
        lock.touch()
        assertFalse(lock.latched)
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun nonTriggerHoldsActivateOnlyAtDeadlineAndCustomClickPlaysOnce() {
        val lock = aim("X360A,X360Y(D200)(U100)").lock()
        lock.down(50f, 50f, timer.now, true)
        assertFalse(lock.allowsMotion)
        timer.advance(999)
        assertEquals(0, game.buttons)
        timer.advance(1)
        assertEquals(1, game.buttons)
        lock.up(timer.now)
        lock.touch(dx = 30f)
        timer.advance(150)
        assertEquals(9, game.buttons)
        timer.advance(100)
        assertEquals(1, game.buttons)
        lock.touch(dx = 30f)
        timer.advance(1000)
        assertEquals(1, frames.count { it == "X360Y_HOLD" })
        lock.reset()
        assertEquals(Scx2Output.NEUTRAL, game)
    }

    @Test fun resetDuringScopeOrQueuedFocusCancelsAllTimers() {
        for (time in listOf(0L, 220L, 380L, 480L, 505L)) {
            val lock = aim("LT:0.7,X360RS(D200)(U200)").lock()
            lock.touch(1000)
            lock.touch()
            timer.advance(time)
            lock.reset()
            val previous = frames.size
            timer.stale()
            timer.advance(3000)
            assertEquals(previous, frames.size)
            assertEquals(Scx2Output.NEUTRAL, game)
        }
    }

    @Test fun incompatibleOptionsAreRejectedAndNewModesRoundTrip() {
        val control = button().apply { holdToggle = true; tripleTapRepeatEnabled = true }
        assertNull(control.gestureOptionsError())
        assertEquals(control, Json.decodeFromString(Control.serializer(), Json.encodeToString(Control.serializer(), control)))
        assertNotNull(control.copy(macroModeEnabled = true).gestureOptionsError())
        assertNotNull(control.copy(tapToHoldEnabled = true).gestureOptionsError())
        assertNotNull(control.copy(doubleTapRepeatEnabled = true).gestureOptionsError())
        assertNotNull(control.copy(payload = "X360A(U100)").gestureOptionsError())
        assertNotNull(aim("LT:1.0,RT:1.0(R90)").gestureOptionsError())
        assertNotNull(aim("X360A,X360A(U100)").gestureOptionsError())
        assertNotNull(aim("X360RS(U100)").gestureOptionsError())
        assertNull(aim("LT:1.0,X360RS(D200)(U200)").gestureOptionsError())
        assertNull(button("X360A(U100)").apply { macroModeEnabled = true; centerLeftStickBeforePress = true }.gestureOptionsError())
        assertNull(button().apply { holdToggle = true }.gestureOptionsError())
    }
}
