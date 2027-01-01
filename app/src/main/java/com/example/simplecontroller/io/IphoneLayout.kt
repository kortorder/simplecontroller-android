package com.example.simplecontroller.io

import com.example.simplecontroller.model.*
import kotlinx.serialization.json.*

/**
 * Convert a native iPhone layout into a new Android profile in memory.
 * Nothing is written until Android's normal, non-overwriting import confirmation.
 * Camera/bridge identifiers, calibration data and source archives are never imported.
 */
internal object IphoneLayout {
    private val serializer = Json { ignoreUnknownKeys = false }
    private val directions = listOf("up", "down", "left", "right")
    private val gamepad = mapOf(
        "a" to "X360A", "b" to "X360B", "x" to "X360X", "y" to "X360Y",
        "leftBumper" to "X360LB", "rightBumper" to "X360RB",
        "leftTrigger" to "LT:1.0", "rightTrigger" to "RT:1.0",
        "leftStickClick" to "X360LS", "rightStickClick" to "X360RS",
        "view" to "X360BACK", "menu" to "X360START",
        "dpadUp" to "X360UP", "dpadDown" to "X360DOWN", "dpadLeft" to "X360LEFT", "dpadRight" to "X360RIGHT"
    )

    private fun JsonObject.text(key: String) = get(key)?.jsonPrimitive?.contentOrNull
    private fun JsonObject.required(key: String) = requireNotNull(text(key)) { "The iPhone layout is missing $key." }
    private fun JsonObject.num(key: String) = getValue(key).jsonPrimitive.float.also { require(it.isFinite()) }
    private fun JsonObject.on(key: String) = get(key)?.jsonPrimitive?.boolean ?: false
    private fun JsonObject.obj(key: String) = getValue(key).jsonObject
    private fun JsonObject.array(key: String) = getValue(key).jsonArray
    private fun JsonObject.list(key: String) = array(key).map { it.jsonObject }
    private fun JsonObjectBuilder.copyFrom(source: JsonObject, vararg keys: String) {
        keys.forEach { k -> source[k]?.let { put(k,it) } }
    }
    private fun String.enumKey() = replace(Regex("([a-z])([A-Z])"),"$1_$2").uppercase()
    private fun JsonObject.actions(key: String) = array(key).joinToString(",") {
        gamepad[it.jsonPrimitive.content] ?: error("An iPhone control needs an unsupported gamepad button.")
    }
    private val aliases = mapOf("LSC" to "LS", "LSTICK" to "LS", "RSC" to "RS", "RSTICK" to "RS",
        "VIEW" to "BACK", "MENU" to "START", "DPADUP" to "UP", "DPADDOWN" to "DOWN",
        "DPADRIGHT" to "RIGHT", "DPADLEFT" to "LEFT")
    private val xboxToken = Regex("""\bX360([A-Z0-9]+)\b""", RegexOption.IGNORE_CASE)
    internal fun payload(raw: String) = xboxToken.replace(raw) {
        val action = it.groupValues[1].uppercase()
        require(action !in listOf("XBOX","GUIDE","SHARE")) {
            "The Xbox logo and Share have no bridge output. Remove them from a copy before importing."
        }
        "X360" + (aliases[action] ?: action)
    }

    fun decode(doc: JsonObject): ProfileTransferDocument {
        require(doc.getValue("version").jsonPrimitive.int in 20..29) { "Supported iPhone layout versions are 20 through 29." }
        val entries = doc.list("profiles")
        require(entries.size in 1..128 && entries.distinctBy { it.required("id") }.size == entries.size)
        val warnings = mutableListOf("iPhone layout copy. Check sizes and movement in Practice. Saved presets, sensor recordings and connection details stay on the original phone.")
        val names = mutableListOf<String>()
        fun convert(profile: JsonObject): NamedControllerProfile {
            val name = uniqueImportedProfileName(sanitizeSuggestedProfileName(profile.required("name")),names)
            names.add(name)
            val controls = profile.list("controls")
            require(controls.size <= 128) { "This iPhone layout has more than 128 controls." }
            val byId = controls.associateBy { it.required("id") }
            require(byId.size == controls.size)
            val references = mutableSetOf<String>()
            val positions = listOf("portrait","landscape").associateWith { key ->
                profile.list(key).associate { it.required("id") to it.obj("position") }
            }
            if (profile.on("globalHoldEnabled") || profile.on("turboEnabled"))
                warnings.add("Set global Hold and Turbo in All controls on Android.")
            val pages = profile.list("pages").map { pg ->
                val ids = pg.array("controlIDs").map { it.jsonPrimitive.content }
                require(ids.all { it in byId && references.add(it) }) { "The iPhone layout has an invalid control reference." }
                fun fit(axis: String, width: Float, height: Float): PageOrientationGeometry {
                    return PageOrientationGeometry(width,height,ids.associateWith { id ->
                        val entry = byId.getValue(id)
                        val dims = entry.obj("orientationDimensions")[axis] as? JsonObject
                        val pt = positions.getValue(axis).getValue(id)
                        // A null orientation size uses the shared dimensions, not a missing control.
                        fun size(dimension: String, touchDefault: Float): Float {
                            if (dims != null) return dims.num(dimension)
                            if (entry.required("kind") == "touchpad") return entry.num("touchpad"+dimension.replaceFirstChar { it.uppercase() })
                            return entry.text("control"+dimension.replaceFirstChar { it.uppercase() })?.toFloat()
                                ?: if (entry.required("kind") == "touchAim") touchDefault else entry.num("diameter")
                        }
                        val w = size("width",220f)
                        val h = size("height",160f)
                        require(w in 1f..1200f && h in 1f..1200f)
                        val x = pt.num("x")
                        val y = pt.num("y")
                        require(x in 0f..1f && y in 0f..1f)
                        ControlGeometry(x*width-w/2, y*height-h/2, w,h)
                    })
                }
                // Native libraries store centers in unit coordinates and sizes in points.
                // Prefer the reference planes included with ring geometry.
                val ref = pg.list("floatingRingZones").firstOrNull()
                val portrait = ref?.get("portraitGeometry") as? JsonObject
                val landscape = ref?.get("landscapeGeometry") as? JsonObject
                val p = fit("portrait",portrait?.num("canvasWidth")?.takeIf { it > 0f } ?: 337f,portrait?.num("canvasHeight")?.takeIf { it > 0f } ?: 428f)
                val l = fit("landscape",landscape?.num("canvasWidth")?.takeIf { it > 0f } ?: 494f,landscape?.num("canvasHeight")?.takeIf { it > 0f } ?: 208f)
                val converted = ids.map { control(byId.getValue(it),p.controls.getValue(it),warnings) }
                ControllerPage(pg.required("id"),pg.required("name"),converted,p,l,iphoneZones(pg,p.canvasWidth,p.canvasHeight))
            }
            require(references == byId.keys && pages.isNotEmpty()) { "Some iPhone controls have no page." }
            val converted = ControllerProfile(homePageId = profile.required("homePageID"),pages = pages,
                swipeMode = ProfileSwipeMode.valueOf(profile.required("swipeMode").uppercase()),safeControlArea = true)
            validateControllerProfileForSave(converted)?.let { error(it) }
            return NamedControllerProfile(name,converted.copy(formatVersion = converted.requiredFormatVersion()))
        }
        val mapped = entries.map(::convert)
        if (mapped.size == 1) {
            val named = mapped.single()
            val result = validateControllerProfile(named.profile, named.name)
            return ProfileTransferDocument.Single(ImportedControllerProfile(named.name,
                result.copy(warnings = (warnings + result.warnings).distinct())))
        }
        val index = entries.indexOfFirst { it.required("id") == doc.required("activeProfileID") }
        require(index >= 0) { "The active iPhone profile is missing." }
        val result = validateControllerProfilesBackup(ControllerProfilesBackup(
            activeControllerProfileName = mapped[index].name,controllerProfiles = mapped))
        return ProfileTransferDocument.AllProfiles(result.copy(warnings = (warnings + result.warnings).distinct()))
    }

    private fun control(c: JsonObject, rect: ControlGeometry, warnings: MutableList<String>): Control {
        val kind = c.required("kind")
        val stick = c.obj("stickBehavior")
        val response = c.obj("stickResponse")
        val aim = c.obj("buttonAim")
        val type = when(kind) {
            "button","pageButton" -> "BUTTON"
            "recenter" -> "RECENTER"
            "touchpad" -> "TOUCHPAD"
            "touchAim" -> "TOUCH_AIM"
            "leftStick","rightStick" -> when(response.required("mode")) {
                "linear" -> "STICK"
                "radial" -> "RADIAL_CURVED_STICK"
                "perAxis" -> "CURVED_STICK"
                else -> error("Unknown iPhone stick response.")
            }
            else -> error("This layout contains an unsupported iPhone control.")
        }
        val result = buildJsonObject {
            copyFrom(c,"id","name","autoTapEnabled","tapToHoldEnabled","macroModeEnabled","doubleTapRepeatEnabled",
                "tripleTapRepeatEnabled","centerLeftStickBeforePress","holdToLatchAimEnabled","stickPlusRepeatIntervalMilliseconds",
                "stickPlusEdgeRearmHysteresis","excludeFromCameraFollow","cameraFollowStrengthPercent","mouseSuppressCameraFollow")
            put("x",rect.x);put("y",rect.y);put("w",rect.w);put("h",rect.h)
            put("type",type)
            put("payload",when(kind) {
                "leftStick" -> "STICK_L"
                "rightStick" -> "STICK_R"
                "button" -> payload(c.text("payload") ?: c.actions("actions"))
                "pageButton" -> ""
                else -> type
            })
            put("swipeActivate",c.on("swipeActivationEnabled"))
            put("autoTapIntervalMs",c.getValue("autoTapIntervalMilliseconds"))
            if (kind == "pageButton") {
                val nav = c.obj("pageNavigation")
                put("pageAction",when(nav.required("action")) {
                    "goTo" -> "GO_TO"
                    "back" -> "RETURN"
                    "home" -> "HOME"
                    "toggle" -> "TOGGLE"
                    else -> error("Unknown iPhone page action.")
                })
                put("pageTargetId",nav.text("targetPageID").orEmpty())
            }
            (c["floatingAction"] as? JsonObject)?.let {
                put("floatingLocalAction",it.required("action").replace("ADS","Ads").enumKey())
                put("floatingActionTargetId",it.obj("target").text("id").orEmpty())
            }
            if (type=="BUTTON") {
                put("circularButton",kotlin.math.abs(rect.w-rect.h)<1)
                val behavior = c.obj("buttonBehavior")
                put("holdToggle",behavior.on("holdToggle"))
                put("holdDurationMs",behavior.getValue("holdMilliseconds"))
                put("holdFiresImmediately",behavior.on("holdToggle") && !aim.on("enabled") && !c.on("doubleTapRepeatEnabled") && !c.on("tripleTapRepeatEnabled"))
                val d = c.obj("buttonDirectional")
                if (d.on("enabled")) put("buttonDirectional",buildJsonObject {
                    put("enabled",true)
                    for (dir in directions) put(dir,buildJsonObject {
                        val a = d.obj("directions").obj(dir)
                        for (stage in listOf("first","second")) {
                            put(stage+"DistancePx",a.num(stage+"Distance"))
                            put(stage+"Payload",payload(a.required(stage+"Payload")))
                        }
                    })
                })
                if (aim.on("enabled")) buttonAim(aim)
            }
            if (type.endsWith("STICK")) {
                put("sensitivity",response.num("sensitivity"))
                copyFrom(stick,"autoCenter","boostThreshold","superBoostThreshold")
                put("directionalMode",c.on("directionalEnabled"))
                put("stickPlusMode",stick.on("stickPlusEnabled"))
                for (dir in directions) for ((stage,suffix) in listOf("normal" to "Command","boost" to "BoostCommand","superBoost" to "SuperBoostCommand")) {
                    val raw = c.obj("directionPayloads").obj(dir).text(stage+"Payload")
                        ?: stick.obj("directions").obj(dir).actions(stage+"Controls")
                    put(dir+suffix,payload(raw))
                }
                val ext = c.obj("extendedBoost")
                if (ext.on("enabled")) put("extendedBoost",buildJsonObject {
                    put("enabled",true);put("mode",ext.required("mode").enumKey())
                    for ((k,src) in mapOf("regular" to "regularThreshold","superBoost" to "superThreshold","outer" to "outerThreshold","outerCommands" to "outerPayload")) {
                        put(k,buildJsonObject {
                            for (dir in directions) {
                                val v=ext.obj("directions").obj(dir)
                                if (k=="outerCommands") put(dir,payload(v.text(src).orEmpty())) else put(dir,v.num(src))
                            }
                        })
                    }
                })
            }
            if (kind=="touchpad") {
                val pad=c.obj("touchpadBehavior")
                val mode=pad.required("clickMode")
                require(mode in setOf("toggle","hold","doubleTapLock","none"))
                put("sensitivity",pad.num("sensitivity"))
                put("holdLeftWhileTouch",mode=="hold")
                put("toggleLeftClick",mode=="toggle")
                put("doubleTapClickLock",mode=="doubleTapLock")
            }
            if (kind=="touchAim") {
                warnings.add("Set up Touch Aim again before connecting. Contact readings vary by phone.")
                touchAim(c.obj("touchAim"))
            }
        }
        return serializer.decodeFromJsonElement<Control>(result)
    }

    private fun JsonObjectBuilder.buttonAim(aim: JsonObject) {
        put("buttonAimEnabled",true)
        put("buttonAimCancelOnBoundaryExit",aim.on("cancelOnBoundaryExit"))
        put("buttonAimRearmOnBoundaryReturn",aim.on("rearmOnBoundaryReturn"))
        put("buttonAimReleaseDelayMs",aim.getValue("releaseDelayMilliseconds"))
        put("buttonAimStickInputMapping",(aim.text("stickInputMapping") ?: "standard").enumKey())
        put("buttonAimInvertX",aim.on("invertX"))
        put("buttonAimNitroPayload",payload(aim.text("nitroPayload").orEmpty()))
        val alt=aim.obj("alternate")
        put("buttonAimOneShotAlternateEnabled",alt.on("enabled"))
        if (alt.on("enabled")) {
            put("buttonAimAlternatePayload",payload(alt.required("payload")))
            put("buttonAimAlternateDisplayName",alt.required("displayName"))
            put("buttonAimAlternateResetHoldDurationMs",alt.getValue("resetHoldMilliseconds"))
            put("buttonAimAlternateBaseUnlatchDelayMs",alt.getValue("baseUnlatchDelayMilliseconds"))
        }
        for ((prefix,v) in listOf("buttonAim" to aim,"buttonAimAlternate" to alt)) {
            val t=v.obj("tuning")
            put(prefix+"PayloadTiming",v.required("payloadTiming").enumKey())
            for (k in listOf("output","dpadMode","dpadOrigin"))
                put(prefix+k.replaceFirstChar { it.uppercase() },t.required(k).enumKey())
            put(prefix+"StickProfile",when(t.required("stickResponse")){
                "linear" -> "LINEAR"
                "perAxis" -> "RESPONSE_CURVE"
                "radial" -> "RADIAL_RESPONSE_CURVE"
                else -> error("Unknown iPhone aim response.")
            })
            put(prefix+"MouseProfile",t.required("mouseResponse").enumKey())
            put(prefix+"StickUsesTouchPosition",t.required("origin")=="controlCenter")
            for ((dst,src) in mapOf("Haptics" to "hapticsEnabled","Sensitivity" to "sensitivity","InvertY" to "invertY",
                "AutoCenter" to "autoCenter","StickFullDisplacementPx" to "fullDisplacement",
                "StickDeadzonePx" to "deadzone","DpadActivationDistancePx" to "dpadActivationDistance"))
                put(prefix+dst,t.getValue(src))
        }
    }

    private fun JsonObjectBuilder.touchAim(t: JsonObject) {
        val a=t.obj("aim")
        val output=a.required("output")
        put("touchAimGameMouse",output=="gameMouse")
        put("touchAimOutput",if(output=="gameMouse") "MOUSE" else output.enumKey())
        put("sensitivity",a.num("sensitivity"))
        put("touchInvertY",a.on("invertY"))
        put("touchAimStickUsesTouchPosition",a.required("origin")=="controlCenter")
        put("touchAimStickFullDisplacementPx",a.num("fullDisplacement"))
        put("touchAimStickDeadzonePx",a.num("deadzone"))
        put("touchUseResponseCurve",a.required("stickResponse")!="linear")
        val mode=t.required("mode")
        require(mode != "calibratedTwoState") { "A calibrated iPhone Touch Aim pad needs a manual copy before import. Calibrate it on the Android phone." }
        put("touchAimMode",mode.enumKey())
        val stages=t.obj("threeStage")
        put("touchScoreSmoothing",stages.num("smoothing"))
        put("touchHysteresis",stages.num("hysteresis"))
        put("touchKeepLowerHolds",stages.on("keepLowerHolds"))
        for (stage in listOf("low","medium","high","aimOnly")) {
            val key = if (stage=="aimOnly") "touchAimAimOnly" else "touch"+stage.replaceFirstChar { it.uppercase() }
            val tuning = if (stage=="aimOnly") stages["aimOnlyTuning"] else {
                val slot=stages.obj(stage)
                put(key+"Threshold",slot.num("threshold"))
                put(key+"Payload",payload(slot.required("payload")))
                put(key+"Action",slot.required("action").uppercase())
                slot["tuning"]
            }
            (tuning as? JsonObject)?.let {
                it["sensitivity"]?.let { s -> put(key+"Sensitivity",s) }
                it["confirmationMilliseconds"]?.let { n -> put(key+"EnterConfirmationMs",n) }
            }
        }
        val two=t.obj("twoState")
        put("touchAimManualThresholdsInitialized",true)
        put("touchAimManualShootOnThreshold",two.num("shootOn"))
        put("touchAimManualShootOffThreshold",two.num("shootOff"))
        put("touchAimAimPayload",payload(two.required("aimPayload")))
        put("touchAimShootPayload",payload(two.required("shootPayload")))
        put("touchAimKeepAimPayloadWhileShooting",two.on("keepAimWhileShooting"))
        put("touchAimShootSensitivity",two.num("shootSensitivity"))
        put("touchAimTwoStateSmoothing",two.num("smoothing"))
        put("touchAimEnterShootConfirmationMs",two.getValue("enterMilliseconds"))
        put("touchAimReturnToAimConfirmationMs",two.getValue("returnMilliseconds"))
        put("touchAimShootBehavior",when(two.required("shootBehavior")){
            "hold" -> "HOLD_WHILE_ABOVE"
            "pressOnEnter" -> "PRESS_ON_ENTER"
            "pressOnReturn" -> "PRESS_ON_RETURN_TO_AIM"
            else -> error("Unknown shoot behavior.")
        })
    }
}
