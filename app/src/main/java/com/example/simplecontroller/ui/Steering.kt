package com.example.simplecontroller.ui

import com.example.simplecontroller.model.*
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Small, direction-preserving movement lift. No timer or filtering on the first sample. */
internal fun boostAimStart(x: Float, y: Float, percent: Int): Pair<Float, Float> {
    val magnitude = hypot(x, y)
    if (percent <= 0 || magnitude <= 0f || magnitude >= 0.4f) return x to y
    val rise = min(1f, magnitude / 0.025f)
    val fade = 1f - magnitude / 0.4f
    val gain = 1f + min(20, percent) / 100f * (rise / magnitude) * (2f - rise) * fade * fade
    return x * gain to y * gain
}

internal fun Control.isDirectTriggerAim(): Boolean {
    if (type != ControlType.BUTTON || !buttonAimEnabled || buttonAimOutput != ButtonAimOutput.RIGHT_STICK ||
        buttonAimStickInputMapping != ButtonAimStickInputMapping.STANDARD ||
        buttonAimPayloadTiming != ButtonAimPayloadTiming.IMMEDIATE ||
        buttonAimOneShotAlternateEnabled || buttonDirectional.enabled || holdToggle) return false
    val parsed = PayloadModifiers.parse(payload)
    if (parsed.error != null) return false
    var found = false
    for (token in parsed.commands) {
        val command = token.command.uppercase()
        if (command.startsWith("WAIT_") || (command.startsWith("RT:") && 'P' in command)) return false
        if (!command.startsWith("LT:")) continue
        val pressure = command.substring(3).toFloatOrNull() ?: return false
        if (token.hasModifiers || !pressure.isFinite() || pressure <= 0f || pressure > 1f) return false
        found = true
    }
    return found
}

internal enum class Pedal(val payload: String) { ACCELERATE("RT:1.0"), BRAKE("LT:1.0") }

/** Keep the pedal through center and near diagonals. Braking gets one extra dp of drift. */
internal fun selectPedal(current: Pedal, dx: Float, dy: Float, full: Float, deadzone: Float, dp: Float): Pedal {
    val x = abs(dx)
    val y = abs(dy)
    val travel = max(x, y)
    if (travel <= deadzone) return current
    val margin = max(min(4 * dp, full * 0.20f), travel * 0.12f)
    return when {
        y - x > margin + dp -> Pedal.BRAKE
        x - y > margin -> Pedal.ACCELERATE
        else -> current
    }
}

/** One finite digital press, even when the second contact becomes a long steering drag. */
internal class DriveSession(
    private val executor: ButtonAimPayloadExecutor,
    private val scheduler: ButtonAimPayloadScheduler,
    private val dp: Float,
    private val onIdle: () -> Unit = {}
) {
    private var current: Pedal? = null
    private var pedalLease: ButtonAimPayloadLease? = null
    private var nitroLease: ButtonAimPayloadLease? = null
    private var finishNitro: ButtonAimScheduledTask? = null
    private var downX = 0f
    private var downY = 0f
    private var began = 0L
    private var eligible = false
    private var firstEnded: Long? = null
    private var expireTap: ButtonAimScheduledTask? = null
    private var pendingPedal: Pedal? = null
    val active get() = current != null
    val hasState get() = active || nitroLease != null || firstEnded != null

    fun interruptTaps() {
        expireTap?.cancel()
        expireTap = null
        firstEnded = null
        eligible = false
    }

    fun begin(x: Float, y: Float, now: Long, nitro: String, inside: Boolean) {
        val second = firstEnded?.let { now - it in 0..350 && hypot(x - downX, y - downY) <= 24f * dp } == true
        interruptTaps()
        pendingPedal = null
        downX = x
        downY = y
        began = now
        eligible = inside && nitro.isNotEmpty() && nitro in DriveButtons.choices && nitroLease == null
        switchTo(Pedal.ACCELERATE)
        if (eligible && second) {
            eligible = false
            val lease = activate(nitro) ?: return
            nitroLease = lease
            finishNitro = scheduler.schedule(200L) {
                if (nitroLease === lease) {
                    executor.release(lease)
                    nitroLease = null
                    finishNitro = null
                    onIdle()
                }
            }
        }
    }

    fun observe(x: Float, y: Float, inside: Boolean, full: Float, deadzone: Float) {
        val dx = x - downX
        val dy = y - downY
        if (!inside || hypot(dx, dy) > 12f * dp || max(abs(dx), abs(dy)) > deadzone) eligible = false
        // Preserve the pedal decision across coalesced samples without transmitting a burst of changes.
        pendingPedal = selectPedal(pendingPedal ?: current ?: return, dx, dy, full, deadzone, dp)
    }

    fun steer(x: Float, y: Float, full: Float, deadzone: Float): Float {
        val dx = x - downX
        val dy = y - downY
        val pedal = selectPedal(pendingPedal ?: current ?: return 0f, dx, dy, full, deadzone, dp)
        pendingPedal = null
        switchTo(pedal)
        return if (pedal == Pedal.BRAKE) -dy else dx
    }

    private fun activate(action: String): ButtonAimPayloadLease? =
        (executor.activate(ButtonAimPayloadOwner.BASE, action) as? ButtonAimPayloadActivationResult.Activated)?.lease

    private fun switchTo(next: Pedal) {
        if (next == current) return
        executor.release(pedalLease)
        pedalLease = activate(next.payload)
        current = next
    }

    fun lift(now: Long) {
        firstEnded = now.takeIf { eligible && now - began in 0..250 }
        if (firstEnded != null) expireTap = scheduler.schedule(351L) {
            if (firstEnded == now) {
                firstEnded = null
                expireTap = null
                onIdle()
            }
        }
        pendingPedal = null
        eligible = false
        executor.release(pedalLease)
        pedalLease = null
        current = null
    }

    fun cancel() {
        interruptTaps()
        pendingPedal = null
        finishNitro?.cancel()
        finishNitro = null
        executor.releaseTogether(pedalLease, nitroLease)
        pedalLease = null
        nitroLease = null
        current = null
    }
}
