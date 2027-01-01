package com.example.simplecontroller.model

/** Local action only. The current override never forms part of a saved profile. */
enum class LiveCenter {
    TOGGLE, ON, OFF;
    fun apply(current: Boolean): Boolean = when (this) {
        TOGGLE -> !current
        ON -> true
        OFF -> false
    }

    companion object {
        fun parse(raw: String): LiveCenter? = when (raw.trim().uppercase()) {
            "AUTO_CENTER", "AUTO_CENTER_TOGGLE" -> TOGGLE
            "AUTO_CENTER_ON" -> ON
            "AUTO_CENTER_OFF" -> OFF
            else -> null
        }
    }
}

fun Control.hasCenterAction() = actionPayloads().any { LiveCenter.parse(it) != null }

fun Control.liveCenterError(): String? {
    val slots = listOf(upCommand, downCommand, leftCommand, rightCommand, upBoostCommand, downBoostCommand,
        leftBoostCommand, rightBoostCommand, upSuperBoostCommand, downSuperBoostCommand,
        leftSuperBoostCommand, rightSuperBoostCommand) + extendedBoost.outerCommands.values()
    val reserved = actionPayloads().filter { it.contains("AUTO_CENTER", true) }
    if (reserved.isEmpty()) return null
    if (reserved.any { LiveCenter.parse(it) == null }) return "Use AUTO_CENTER_TOGGLE, AUTO_CENTER_ON or AUTO_CENTER_OFF on its own."
    if (type == ControlType.BUTTON && reserved.size == 1 && LiveCenter.parse(payload) != null &&
        !holdToggle && !autoTapEnabled && !macroModeEnabled && !buttonAimEnabled && !buttonDirectional.enabled &&
        !isLocalPageAction() && floatingLocalAction == FloatingLocalAction.NONE && !usesButtonTapGestures &&
        !holdToLatchAimEnabled && !centerLeftStickBeforePress) return null
    if (isMovementStick() && slots.count { LiveCenter.parse(it) != null } == reserved.size) return null
    return "Use auto-center on a plain button or a Stick+ direction."
}

fun Control.isMovementStick() = type == ControlType.STICK || type == ControlType.CURVED_STICK ||
    type == ControlType.RADIAL_CURVED_STICK

fun Iterable<Control>.allCenterByDefault(): Boolean = all {
    when {
        it.isMovementStick() -> it.autoCenter
        it.type != ControlType.BUTTON || !it.buttonAimEnabled -> true
        else -> (!it.buttonAimOutput.isStick() || it.buttonAimAutoCenter) &&
            (!it.buttonAimOneShotAlternateEnabled || !it.buttonAimAlternateOutput.isStick() || it.buttonAimAlternateAutoCenter)
    }
}

/** Once per crossing. A small dead band avoids flickering on a threshold. */
internal class CenterEdges {
    private val armedAt = mutableMapOf<Pair<StickDirection, DirectionalStickStage>, Float>()
    fun reset() = armedAt.clear()
    fun update(c: Control, x: Float, y: Float, perform: (LiveCenter) -> Unit) =
        update(c, x, y, StickEdgeSelection().select(c, x, y), perform)

    fun update(c: Control, x: Float, y: Float, selected: Map<StickDirection, DirectionalStickStage>,
               perform: (LiveCenter) -> Unit) {
        armedAt.entries.removeAll { (key, rearm) -> key.first.travel(x, y) <= rearm }
        for ((d, stage) in selected) {
            val key = d to stage
            if (key in armedAt) continue
            val action = LiveCenter.parse(c.directionalPayloadAt(d, stage)) ?: continue
            armedAt[key] = (c.stageThreshold(d, stage) - 0.04f).coerceAtLeast(0f)
            perform(action)
        }
    }
}
