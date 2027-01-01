package com.example.simplecontroller.ui

import com.example.simplecontroller.model.Control
import com.example.simplecontroller.model.isStandaloneFocus
import com.example.simplecontroller.model.tapRepeatCount

/**
 * One tap sequence belongs to one visible button. Manual taps always go down immediately,
 * including when Hold Toggle is enabled. The final lift must create a real off interval
 * before the first repeated press. A hold on any tap wins over repeat.
 */
internal class ButtonTapGestures(
    private val model: Control,
    private val scheduler: ButtonAimPayloadScheduler,
    private val executor: ButtonAimPayloadExecutor,
    private val changed: () -> Unit,
    prepareFocusClick: () -> Boolean = { false },
    restoreFocusClicks: () -> Unit = {}
) {
    private var lease: ButtonAimPayloadLease? = null
    private var hold: ButtonAimScheduledTask? = null
    private var repeatStart: ButtonAimScheduledTask? = null
    private var downAt: Long? = null
    private var lastLift: Long? = null
    private var preceding = 0
    private var eligible = false
    private var generation = 0L
    private val focus = FocusClicks(scheduler, executor, changed, prepareFocusClick, restoreFocusClicks)
    var latched = false
        private set
    var repeating = false
        private set
    val pressed get() = lease != null && !latched
    val busy get() = latched || focus.busy || lease != null || hold != null || repeatStart != null

    private fun press(): Boolean {
        val result = executor.activate(ButtonAimPayloadOwner.BASE, model.payload)
        lease = (result as? ButtonAimPayloadActivationResult.Activated)?.lease
        return lease != null
    }
    private fun release() {
        val old = lease
        lease = null
        executor.release(old)
    }
    private val loop = ButtonAutoTapController(scheduler, ::press, ::release)

    fun interruptTaps() {
        preceding = 0
        lastLift = null
        eligible = false
    }

    fun down(time: Long, direct: Boolean) {
        if (downAt != null) return
        downAt = time
        if (model.tapToHoldEnabled && model.isStandaloneFocus()) {
            latched = !latched
            focus.request()
            changed()
            return
        }
        if (latched) {
            reset()
            return
        }
        if (!press()) {
            reset()
            return
        }
        eligible = direct && model.tapRepeatCount != 0
        if (!eligible || lastLift?.let { time - it in 0L..300L } != true) preceding = 0
        lastLift = null
        if (model.tapToHoldEnabled) {
            latched = true
        } else if (model.holdToggle) {
            val ticket = ++generation
            hold = scheduler.schedule(model.holdDurationMs) {
                if (generation == ticket && downAt != null && lease != null) {
                    hold = null
                    latched = true
                    interruptTaps()
                    changed()
                }
            }
        }
        changed()
    }

    fun up(time: Long, direct: Boolean) {
        val start = downAt ?: return
        downAt = null
        generation++
        hold?.cancel()
        hold = null
        if (model.holdToggle && time - start >= model.holdDurationMs && lease != null) latched = true
        if (!latched) release()
        if (eligible && direct && !latched && time - start in 0L..250L) {
            preceding++
            lastLift = time
            if (preceding == model.tapRepeatCount) {
                interruptTaps()
                repeating = true
                latched = true
                val interval = model.autoTapIntervalMs
                val ticket = generation
                repeatStart = scheduler.schedule(interval - (interval / 2L).coerceAtMost(50L)) {
                    if (ticket == generation && repeating) {
                        repeatStart = null
                        if (!loop.toggle(interval)) reset()
                    }
                }
            }
        } else interruptTaps()
        changed()
    }

    fun reset() {
        generation++
        interruptTaps()
        downAt = null
        latched = false
        repeating = false
        hold?.cancel()
        hold = null
        repeatStart?.cancel()
        repeatStart = null
        loop.stop()
        release()
        focus.reset()
        changed()
    }
}

/** A toggle in either direction is one fresh LS+RS click. Keep an off gap even for rapid taps. */
internal class FocusClicks(
    private val scheduler: ButtonAimPayloadScheduler,
    private val executor: ButtonAimPayloadExecutor,
    private val changed: () -> Unit,
    private val prepare: () -> Boolean = { false },
    private val restore: () -> Unit = {}
) {
    private var waiting = 0
    private var generation = 0L
    private var pending: ButtonAimScheduledTask? = null
    private var pulse: ButtonAimPayloadLease? = null
    val busy get() = pending != null || pulse != null

    fun request() {
        if (busy) {
            waiting = if (waiting == 2) 1 else waiting + 1
        } else start()
    }

    private fun start() {
        if (prepare()) delay(100L, ::press) else press()
    }

    private fun press() {
        val result = executor.activate(ButtonAimPayloadOwner.BASE, "X360LS,X360RS")
        pulse = (result as? ButtonAimPayloadActivationResult.Activated)?.lease
        restore()
        delay(150L) {
            executor.release(pulse)
            pulse = null
            delay(100L) {
                if (waiting > 0) {
                    waiting--
                    start()
                }
                changed()
            }
            changed()
        }
    }

    private fun delay(ms: Long, action: () -> Unit) {
        val ticket = ++generation
        pending = scheduler.schedule(ms) {
            if (ticket == generation) {
                pending = null
                action()
            }
        }
    }

    fun reset() {
        generation++
        pending?.cancel()
        pending = null
        executor.release(pulse)
        pulse = null
        waiting = 0
        restore()
    }
}
