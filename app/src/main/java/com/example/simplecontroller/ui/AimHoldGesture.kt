package com.example.simplecontroller.ui

import com.example.simplecontroller.model.Control
import com.example.simplecontroller.model.PayloadModifiers
import kotlin.math.hypot

/**
 * A held aim is a single activation. Its LT, timed clicks and Focus state survive
 * lifting and further aiming contacts, but never a cancellation or page change.
 */
internal class AimHoldGesture(
    private val model: Control,
    private val scheduler: ButtonAimPayloadScheduler,
    private val executor: ButtonAimPayloadExecutor,
    private val density: Float,
    private val changed: () -> Unit,
    prepareFocusClick: () -> Boolean = { false },
    restoreFocusClicks: () -> Unit = {}
) {
    private var direct: ButtonAimPayloadLease? = null
    private var held: ButtonAimPayloadLease? = null
    private var scopePress: ButtonAimPayloadLease? = null
    private var holdTimer: ButtonAimScheduledTask? = null
    private var focusTimer: ButtonAimScheduledTask? = null
    private var scopeTimer: ButtonAimScheduledTask? = null
    private var focusPending = false
    private var focusGeneration = 0L
    private var generation = 0L
    private var eligible = false
    private var second = false
    private var downAt: Long? = null
    private var lastLift: Long? = null
    private var downX = 0f
    private var downY = 0f
    private var focusMode = false
    private var scopeMode = false
    private var remaining = ""
    private val focus = FocusClicks(scheduler, executor, changed, prepareFocusClick, restoreFocusClicks)
    var latched = false
        private set
    var focusPaused = false
        private set
    val hasFocus get() = (scopeMode || focusMode) && latched
    val allowsMotion get() = latched || direct != null
    val active get() = downAt != null || latched || focus.busy

    private fun activate(payload: String): ButtonAimPayloadLease? =
        (executor.activate(ButtonAimPayloadOwner.BASE, payload) as? ButtonAimPayloadActivationResult.Activated)?.lease

    fun interruptTaps() {
        lastLift = null
        eligible = false
        second = false
    }

    fun down(x: Float, y: Float, time: Long, inside: Boolean): Boolean {
        eligible = latched && inside
        second = eligible && lastLift?.let { time - it in 0L..350L } == true &&
            hypot(x - downX, y - downY) <= 24f * density
        if (second) cancelFocusToggle()
        lastLift = null
        downX = x
        downY = y
        downAt = time
        if (latched) return true

        val commands = PayloadModifiers.parse(model.payload).commands
        val trigger = if (model.isDirectTriggerAim()) commands.lastOrNull {
            it.command.startsWith("LT:", true)
        }?.command else null
        if (trigger != null) {
            direct = activate(trigger) ?: return false
            val extra = commands.filterNot { it.command.startsWith("LT:", true) }
            focusMode = commands.size == 3 && extra.all { !it.hasModifiers } &&
                extra.map { it.command.uppercase().removeSuffix("_HOLD") }.toSet() == setOf("X360LS", "X360RS")
            scopeMode = commands.size == 2 && extra.singleOrNull()?.let {
                it.command.uppercase().removeSuffix("_HOLD") == "X360RS" && it.activationDelayMs == 200L &&
                    it.pressDurationMs == 200L && it.timing == null && it.repeatIntervalMs == null && !it.hasHoldReleaseDelay
            } == true
        }
        remaining = if (trigger == null) model.payload else model.payload.split(Regex("[,\\s]+"))
            .filterNot { it.startsWith("LT:", true) }.joinToString(",")
        val ticket = ++generation
        if (model.holdDurationMs == 0L) lock()
        else holdTimer = scheduler.schedule(model.holdDurationMs) {
            if (generation == ticket && downAt != null && !latched) lock()
        }
        return true
    }

    private fun lock() {
        holdTimer?.cancel()
        holdTimer = null
        latched = true
        focusPaused = scopeMode
        when {
            focusMode -> focus.request()
            scopeMode -> scheduleScopeClick()
            remaining.isNotBlank() -> {
                held = activate(remaining)
                if (held == null) { reset(); changed(); return }
            }
        }
        changed()
    }

    /** Delay Focus until RS is actually released, including when the main thread was busy. */
    private fun scheduleScopeClick() {
        val ticket = generation
        scopeTimer = scheduler.schedule(200) {
            if (generation != ticket) return@schedule
            scopePress = activate("X360RS")
            scopeTimer = scheduler.schedule(200) release@{
                if (generation != ticket) return@release
                executor.release(scopePress)
                scopePress = null
                scopeTimer = scheduler.schedule(100) gap@{
                    if (generation != ticket) return@gap
                    scopeTimer = null
                    if (focusPending) toggleFocus()
                }
            }
        }
    }

    fun observe(x: Float, y: Float, width: Float, height: Float) {
        if (!eligible) return
        val tolerance = if (direct != null) model.buttonAimStickDeadzonePx.coerceIn(4f * density, 12f * density)
            else 12f * density
        if (!(x >= 0 && y >= 0 && x < width && y < height) || hypot(x - downX, y - downY) > tolerance)
            eligible = false
    }

    /** Return true when this lift exits the entire latched session. */
    fun up(time: Long): Boolean {
        val started = downAt ?: return false
        if (!latched && time - started >= model.holdDurationMs) lock()
        downAt = null
        holdTimer?.cancel()
        holdTimer = null
        if (!latched) {
            reset()
            return false
        }
        if (eligible && time - started in 0L..250L) {
            if (second) {
                reset()
                return true
            }
            lastLift = time
            if (hasFocus) {
                val ticket = ++focusGeneration
                focusTimer = scheduler.schedule(350) {
                    if (ticket == focusGeneration && latched) {
                        focusTimer = null
                        if (scopeTimer != null) focusPending = true else toggleFocus()
                    }
                }
            }
        } else lastLift = null
        eligible = false
        second = false
        return false
    }

    private fun cancelFocusToggle() {
        focusGeneration++
        focusTimer?.cancel()
        focusTimer = null
        focusPending = false
    }

    private fun toggleFocus() {
        focusPending = false
        focusPaused = !focusPaused
        focus.request()
        changed()
    }

    fun reset() {
        generation++
        holdTimer?.cancel()
        holdTimer = null
        cancelFocusToggle()
        scopeTimer?.cancel()
        scopeTimer = null
        interruptTaps()
        downAt = null
        focus.reset()
        executor.releaseTogether(held, scopePress, direct)
        held = null
        scopePress = null
        direct = null
        latched = false
        focusMode = false
        scopeMode = false
        focusPaused = false
    }
}
