package com.example.simplecontroller.model

import kotlinx.serialization.Serializable

@Serializable
enum class ButtonAimStickInputMapping { STANDARD, VERTICAL_TO_HORIZONTAL, DRIVE_AND_BRAKE }

object DriveButtons {
    val choices = linkedMapOf(
        "" to "Off", "X360LS" to "Left stick click (LS)", "X360RS" to "Right stick click (RS)",
        "X360A" to "A", "X360B" to "B", "X360X" to "X", "X360Y" to "Y",
        "X360LB" to "LB", "X360RB" to "RB", "X360UP" to "D-pad up", "X360DOWN" to "D-pad down",
        "X360LEFT" to "D-pad left", "X360RIGHT" to "D-pad right", "X360BACK" to "View", "X360START" to "Menu"
    )
}

internal fun ButtonAimOutput.isStick() = this == ButtonAimOutput.LEFT_STICK || this == ButtonAimOutput.RIGHT_STICK

fun Control.steeringError(): String? {
    val drive = buttonAimStickInputMapping == ButtonAimStickInputMapping.DRIVE_AND_BRAKE
    if (buttonAimNitroPayload !in DriveButtons.choices || (!drive && buttonAimNitroPayload.isNotEmpty()))
        return "Choose a controller button for Drive + Brake nitro, or turn it off."
    if (buttonAimStickInputMapping == ButtonAimStickInputMapping.STANDARD && !buttonAimInvertX) return null
    if (type != ControlType.BUTTON || !buttonAimEnabled || !buttonAimOutput.isStick() ||
        (buttonAimOneShotAlternateEnabled && !buttonAimAlternateOutput.isStick()))
        return "Steering needs a stick output for the button and any enabled alternate."
    if (drive && (buttonAimOutput != ButtonAimOutput.LEFT_STICK || buttonAimStickUsesTouchPosition ||
            buttonAimPayloadTiming != ButtonAimPayloadTiming.IMMEDIATE || buttonAimOneShotAlternateEnabled ||
            buttonAimInvertX || !payload.trim().equals("RT:1.0", true) || buttonDirectional.enabled ||
            holdToggle || autoTapEnabled || macroModeEnabled))
        return "Drive + Brake needs immediate full RT and left-stick movement from the first touch."
    return null
}
