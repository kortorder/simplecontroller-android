package com.example.simplecontroller.ui

import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.simplecontroller.model.Control
import com.example.simplecontroller.model.ControlType
import com.example.simplecontroller.net.NetworkClient
import com.example.simplecontroller.net.scx2.Scx2Output
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises Android MotionEvents, real main-loop timers and resolved Practice output together. */
@RunWith(AndroidJUnit4::class)
class GestureParityInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val views = mutableListOf<ControlView>()
    private fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    private fun output() = NetworkClient.localOutput.value

    @Before fun prepare() = main {
        GlobalSettings.editMode = false
        GlobalSettings.globalHold = false
        GlobalSettings.globalTurbo = false
        GlobalSettings.globalSwipe = false
        GlobalSettings.scrollMode = false
        NetworkClient.setOutputMode(NetworkClient.OutputMode.WINDOWS)
        NetworkClient.setOutputMode(NetworkClient.OutputMode.PRACTICE)
        NetworkClient.start()
    }

    @After fun cleanUp() = main {
        views.forEach { it.releaseEverythingLocally(); SwipeManager.unregisterControl(it) }
        views.clear()
        GlobalSettings.globalHold = false
        GlobalSettings.globalTurbo = false
        NetworkClient.close()
    }

    private fun control(payload: String, type: ControlType = ControlType.BUTTON,
                        configure: Control.() -> Unit = {}): ControlView {
        val model = Control("test-${views.size}", type, 0f, 0f, 200f, 200f, payload).apply(configure)
        val context = ContextThemeWrapper(instrumentation.targetContext, androidx.appcompat.R.style.Theme_AppCompat)
        return ControlView(context, model).also { it.layout(0, 0, 200, 200); views += it }
    }

    private fun touch(view: ControlView, action: Int, x: Float = 100f, y: Float = 100f): Boolean {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, x, y, 0)
        return try { view.onTouchEvent(event) } finally { event.recycle() }
    }

    private fun tap(view: ControlView) {
        assertTrue(touch(view, MotionEvent.ACTION_DOWN))
        assertTrue(touch(view, MotionEvent.ACTION_UP))
    }

    @Test fun longPressToggleAndTripleTapRepeatAreIndependentOfGlobalModes() {
        lateinit var y: ControlView
        main {
            GlobalSettings.globalHold = true
            GlobalSettings.globalTurbo = true
            y = control("X360Y") {
                holdToggle = true
                holdDurationMs = 400
                tripleTapRepeatEnabled = true
            }
            touch(y, MotionEvent.ACTION_DOWN)
            assertEquals(8, output().gamepad.buttons)
            touch(y, MotionEvent.ACTION_UP)
            assertEquals(0, output().gamepad.buttons)
            assertFalse(y.isLatched)
            tap(y)
            assertFalse(y.isLatched)
            tap(y)
            assertTrue(y.isLatched)
            tap(y)
            assertFalse(y.isLatched)
            assertEquals(0, output().gamepad.buttons)
            touch(y, MotionEvent.ACTION_DOWN)
        }
        SystemClock.sleep(500)
        main {
            touch(y, MotionEvent.ACTION_UP)
            assertTrue(y.isLatched)
            assertEquals(8, output().gamepad.buttons)
            tap(y)
            assertEquals(0, output().gamepad.buttons)
        }
    }

    @Test fun standaloneFocusAllowsInteractYAndSendsNewClickOnExit() {
        lateinit var focus: ControlView
        main {
            focus = control("X360LS,X360RS") { name = "Focus"; tapToHoldEnabled = true }
            tap(focus)
            assertTrue(focus.isLatched)
            assertEquals(768, output().gamepad.buttons)
        }
        SystemClock.sleep(320)
        main {
            val y = control("X360Y") { tripleTapRepeatEnabled = true; holdToggle = true }
            assertEquals(0, output().gamepad.buttons)
            touch(y, MotionEvent.ACTION_DOWN)
            assertEquals(8, output().gamepad.buttons)
            touch(y, MotionEvent.ACTION_UP)
            assertEquals(0, output().gamepad.buttons)
            assertTrue(focus.isLatched)
            tap(focus)
            assertFalse(focus.isLatched)
            assertEquals(768, output().gamepad.buttons)
        }
        SystemClock.sleep(230)
        main { assertEquals(0, output().gamepad.buttons) }
    }

    @Test fun focusLockStartsAimingBeforeHoldAndAllowsRightStickOnRetouch() {
        lateinit var aim: ControlView
        main {
            aim = control("LT:0.5,X360LS,X360RS") {
                buttonAimEnabled = true
                buttonAimOutput = com.example.simplecontroller.model.ButtonAimOutput.RIGHT_STICK
                holdToLatchAimEnabled = true
                holdDurationMs = 350
                buttonAimStickDeadzonePx = 2f
            }
            touch(aim, MotionEvent.ACTION_DOWN)
            assertEquals(Scx2Output.pressure(0.5), output().gamepad.leftTrigger)
            assertEquals(0, output().gamepad.buttons)
            touch(aim, MotionEvent.ACTION_MOVE, x = 108f)
            assertTrue(output().gamepad.rightX > 0)
        }
        SystemClock.sleep(620)
        main {
            touch(aim, MotionEvent.ACTION_UP, x = 108f)
            assertTrue(aim.isLatched)
            assertEquals(0, output().gamepad.rightX)
            touch(aim, MotionEvent.ACTION_DOWN)
            touch(aim, MotionEvent.ACTION_MOVE, x = 40f)
            assertTrue(output().gamepad.rightX < 0)
            touch(aim, MotionEvent.ACTION_UP)
            assertEquals(Scx2Output.pressure(0.5), output().gamepad.leftTrigger)
            tap(aim)
            tap(aim)
            assertFalse(aim.isLatched)
            assertEquals(Scx2Output.NEUTRAL, output().gamepad)
        }
    }

    @Test fun interleavedControlsBreakRepeatAndCancelClearsTimers() {
        main {
            val a = control("X360A") { doubleTapRepeatEnabled = true }
            val b = control("X360B") { tapToHoldEnabled = true }
            tap(a)
            tap(b)
            tap(a)
            assertFalse(a.isLatched)
            assertTrue(b.isLatched)
            assertEquals(2, output().gamepad.buttons)
            tap(a)
            assertTrue(a.isLatched)
            a.releaseEverythingLocally()
            b.releaseEverythingLocally()
            assertFalse(a.isLatched)
            assertFalse(b.isLatched)
            assertEquals(Scx2Output.NEUTRAL, output().gamepad)
        }
        SystemClock.sleep(250)
        main { assertEquals(Scx2Output.NEUTRAL, output().gamepad) }
    }
}
