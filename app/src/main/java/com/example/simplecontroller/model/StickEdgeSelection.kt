package com.example.simplecontroller.model

internal fun StickDirection.travel(x: Float, y: Float): Float = when (this) {
    StickDirection.UP -> -y
    StickDirection.RIGHT -> x
    StickDirection.DOWN -> y
    StickDirection.LEFT -> -x
}

internal fun Control.stageThreshold(direction: StickDirection, stage: DirectionalStickStage): Float {
    val custom = extendedBoost.enabled && extendedBoost.mode == ExtendedBoostMode.REPLACE_THRESHOLDS
    return when (stage) {
        DirectionalStickStage.NORMAL -> 0.1f
        DirectionalStickStage.BOOST -> if (custom) extendedBoost.regular.forDirection(direction) else boostThreshold
        DirectionalStickStage.SUPER -> if (custom) extendedBoost.superBoost.forDirection(direction) else superBoostThreshold
        DirectionalStickStage.OUTER -> extendedBoost.outer.forDirection(direction)
    }
}

/**
 * Retain the identity of a finite U stage while the finger wavers at its inner boundary.
 * Do not extend the actual timed press or defer an outward crossing of a higher stage.
 */
internal class StickEdgeSelection {
    private val latched = mutableMapOf<StickDirection, DirectionalStickStage>()
    fun reset() = latched.clear()

    fun select(c: Control, x: Float, y: Float): Map<StickDirection, DirectionalStickStage> {
        val result = linkedMapOf<StickDirection, DirectionalStickStage>()
        val gap = c.stickPlusEdgeRearmHysteresis ?: 0f
        for (direction in StickDirection.entries) {
            val travel = direction.travel(x, y)
            val stage = if (travel > 0.1f) c.directionalStage(direction, travel) else null
            val previous = latched[direction]
            if (previous != null && gap > 0f && (stage == null || stage <= previous) &&
                travel > (c.stageThreshold(direction, previous) - gap).coerceAtLeast(0f)) {
                result[direction] = previous
                continue
            }
            latched.remove(direction)
            if (stage == null) continue
            result[direction] = stage
            if (gap > 0f) {
                val payload = c.directionalPayloadAt(direction, stage)
                if (PayloadModifiers.hasReleaseModifiers(payload) &&
                    PayloadModifiers.parse(payload).commands.any { it.pressDurationMs != null && it.repeatIntervalMs == null })
                    latched[direction] = stage
            }
        }
        return result
    }
}
