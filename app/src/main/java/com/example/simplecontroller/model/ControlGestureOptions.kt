package com.example.simplecontroller.model

val Control.tapRepeatCount: Int
    get() = when {
        tripleTapRepeatEnabled -> 3
        doubleTapRepeatEnabled -> 2
        else -> 0
    }

val Control.usesButtonTapGestures: Boolean
    get() = tapToHoldEnabled || tapRepeatCount != 0 || holdFiresImmediately

fun Control.clearGestureOptions() {
    tapToHoldEnabled = false
    doubleTapRepeatEnabled = false
    tripleTapRepeatEnabled = false
    centerLeftStickBeforePress = false
    holdToLatchAimEnabled = false
    holdFiresImmediately = false
}

/** Shared by the editor, import checks and runtime. Old controls take the fast path. */
fun Control.gestureOptionsError(): String? {
    if (!usesButtonTapGestures && !holdToLatchAimEnabled && !centerLeftStickBeforePress) return null
    if (type != ControlType.BUTTON || isLocalPageAction() || floatingLocalAction != FloatingLocalAction.NONE)
        return "These gestures need a controller, keyboard or mouse button."
    if (doubleTapRepeatEnabled && tripleTapRepeatEnabled) return "Choose either double or triple tap."
    if (centerLeftStickBeforePress && (buttonAimEnabled || buttonDirectional.enabled || payload.isBlank() ||
            payload.uppercase() in setOf("RELEASE_ALL", "SCROLL_MODE_TOGGLE") ||
            payload.startsWith("CAMERA_FOLLOW", true)))
        return "Center first needs a regular button or macro."
    if (!usesButtonTapGestures && !holdToLatchAimEnabled) return null
    if (autoTapEnabled || macroModeEnabled || buttonDirectional.enabled)
        return "Turn off Auto-tap, Macro Mode and Directional before using this gesture."
    if (holdFiresImmediately && !holdToggle) return "Turn on Hold Toggle to press before the hold threshold."
    if (tapToHoldEnabled && (holdToggle || tapRepeatCount != 0))
        return "Tap to toggle cannot also use Hold Toggle or tap repeat."
    if (holdToLatchAimEnabled) {
        if (!buttonAimEnabled || buttonAimPayloadTiming != ButtonAimPayloadTiming.IMMEDIATE ||
            buttonAimOneShotAlternateEnabled || holdToggle || usesButtonTapGestures ||
            buttonAimStickInputMapping == ButtonAimStickInputMapping.DRIVE_AND_BRAKE)
            return "Hold to keep aiming needs immediate Button Aim without Alternate, combined driving or other toggles."
    } else if (buttonAimEnabled) return "Tap gestures need an ordinary button without Button Aim."
    if ((holdToLatchAimEnabled || holdToggle) && holdDurationMs !in 0L..60000L)
        return "Choose a hold time between 0 and 60000 ms."
    if (tapRepeatCount != 0 && autoTapIntervalMs !in 16L..60000L)
        return "Choose a repeat interval between 16 and 60000 ms."
    ButtonAimPayloadPolicy.stateValidationError(payload)?.let { return it }
    val held = mutableSetOf<String>()
    val clicked = mutableSetOf<String>()
    for (command in PayloadModifiers.parse(payload).commands) {
        val key = command.command.uppercase().removeSuffix("_HOLD")
        if (command.hasModifiers) {
            if (!holdToLatchAimEnabled || !key.startsWith("X360") || command.pressDurationMs == null ||
                command.repeatIntervalMs != null || command.timing != null || command.hasHoldReleaseDelay)
                return "Use plain held actions. Locked aim can also click an Xbox button once with U and optional D."
            clicked += key
        } else {
            if (key.startsWith("WAIT_") || key.startsWith("LS:") || key.startsWith("RS:") ||
                ((key.startsWith("LT:") || key.startsWith("RT:")) && 'P' in key))
                return "Use a plain button, key, mouse press or positive trigger pressure without pulses."
            held += key
        }
    }
    if (held.isEmpty()) return "Enter at least one held action."
    if (held.any { it in clicked }) return "A button cannot be clicked and held at the same time."
    return null
}

internal fun Control.isStandaloneFocus(): Boolean =
    tapToHoldEnabled && name.trim().equals("focus", true) && PayloadModifiers.parse(payload).commands.let {
        it.size == 2 && it.all { cmd -> !cmd.hasModifiers } &&
            it.map { cmd -> cmd.command.uppercase().removeSuffix("_HOLD") }.toSet() == setOf("X360LS", "X360RS")
    }
