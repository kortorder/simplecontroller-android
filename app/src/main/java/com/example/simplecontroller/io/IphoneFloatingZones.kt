package com.example.simplecontroller.io

import com.example.simplecontroller.model.FloatingZone
import com.example.simplecontroller.model.FloatingZoneKind
import kotlinx.serialization.json.*

/**
 * A native floating zone has its own canvas per orientation, independent of the
 * page's normalized control positions. Keep it in that coordinate space.
 * Decode the converted object strictly, so unknown actions cannot disappear.
 */
internal fun iphoneZones(page: JsonObject, width: Float, height: Float): List<FloatingZone> {
    require(width.isFinite() && height.isFinite() && width > 0 && height > 0) { "Invalid iPhone page size." }
    fun read(key: String, ring: Boolean): List<FloatingZone> {
        val items = page[key] ?: return emptyList()
        require(items is JsonArray && items.size <= 64) { "Invalid or oversized iPhone floating zone list." }
        return items.mapIndexed { index, item ->
            val description = "iPhone floating " + (if (ring) "ring " else "button group ") + (index + 1)
            try {
                val raw = item.jsonObject
                require(if (ring) "config" in raw && "kind" !in raw else "memberIDs" in raw && "config" !in raw)
                val converted = convertZoneField("", raw, 0).jsonObject
                val value = if (ring) JsonObject(converted + ("kind" to JsonPrimitive("RING"))) else converted
                val zone = Json.decodeFromJsonElement<FloatingZone>(value)
                require((zone.kind == FloatingZoneKind.RING) == ring)
                require(zone.portraitGeometry != null || zone.landscapeGeometry != null)
                if (ring) {
                    val config = requireNotNull(zone.ring)
                    config.validationError()?.let { throw IllegalArgumentException("$description — $it") }
                }
                zone
            } catch (e: RuntimeException) {
                if (e is IllegalArgumentException && e.message?.startsWith(description) == true) throw e
                throw IllegalArgumentException("$description has unsupported settings or invalid placement. " +
                    "Check its actions and geometry on iPhone before exporting again.", e)
            }
        }
    }
    return read("floatingButtonZones", false) + read("floatingRingZones", true)
}

private val zoneFieldNames = mapOf(
    "config" to "ring", "memberIDs" to "memberIds", "startMemberID" to "startMemberId",
    "portraitMembers" to "portraitMemberGeometry", "landscapeMembers" to "landscapeMemberGeometry",
    "portraitRestoration" to "portraitRestorationGeometry", "landscapeRestoration" to "landscapeRestorationGeometry",
    "width" to "w", "height" to "h", "startKnobID" to "startKnobId",
    "directBoostAimKnobID" to "directBoostAimKnobId", "response" to "profile",
    "stickResponse" to "stickProfile", "mouseResponse" to "mouseProfile",
    "origin" to "stickUsesTouchPosition", "fullDisplacement" to "stickFullDisplacementPx",
    "deadzone" to "stickDeadzonePx", "dpadActivationDistance" to "dpadActivationDistancePx",
    "hapticsEnabled" to "haptics", "continueADSOutside" to "continueAdsOutside",
    "retainADSOnLift" to "retainAdsOnLift"
)
private val dpKeys = setOf("innerRadius", "movementRadius", "targetDiameter", "distance", "hysteresis",
    "directInnerDistance", "directOuterDistance", "boost1Distance", "boost1Thickness", "boost2Thickness",
    "directStartDistance")
private val enumKeys = setOf("kind", "output", "mouseResponse", "dpadMode", "dpadOrigin", "qualifyingStages",
    "mode", "action", "startRole", "directStartBank")
private val enumWord = Regex("([a-z])([A-Z])")

private fun convertZoneField(key: String, value: JsonElement, depth: Int): JsonElement {
    require(depth <= 12)
    if (value is JsonObject) {
        val result = mutableMapOf<String, JsonElement>()
        for ((name, child) in value) {
            val target = zoneFieldNames[name] ?: when {
                name in dpKeys -> name + "Dp"
                name.endsWith("Milliseconds") -> name.removeSuffix("Milliseconds") + "Ms"
                else -> name
            }
            require(target !in result)
            result[target] = convertZoneField(name, child, depth + 1)
        }
        return JsonObject(result)
    }
    if (value is JsonArray) {
        if (key == "portraitMembers" || key == "landscapeMembers" ||
            key == "portraitRestoration" || key == "landscapeRestoration") {
            val frames = mutableMapOf<String, JsonElement>()
            for (item in value) {
                val record = item.jsonObject
                require(record.size == 2)
                val id = record.getValue("id").jsonPrimitive.content
                require(id !in frames)
                frames[id] = convertZoneField("frame", record.getValue("frame"), depth + 1)
            }
            return JsonObject(frames)
        }
        return JsonArray(value.map { convertZoneField(key, it, depth + 1) })
    }
    val text = value.jsonPrimitive.content
    return when (key) {
        "adsPayload", "firePayload", "payload", "up", "down", "left", "right" -> {
            require(value.jsonPrimitive.isString)
            JsonPrimitive(IphoneLayout.payload(text))
        }
        "startMemberID" -> if (value === JsonNull) JsonPrimitive("") else value
        "response", "stickResponse" -> JsonPrimitive(when (text) {
            "linear" -> "LINEAR"
            "perAxis" -> "RESPONSE_CURVE"
            "radial" -> "RADIAL_RESPONSE_CURVE"
            else -> throw IllegalArgumentException("Unknown stick response.")
        })
        "origin" -> {
            require(text == "initialTouch" || text == "controlCenter")
            JsonPrimitive(text == "controlCenter")
        }
        in enumKeys -> JsonPrimitive(text.replace(enumWord, "$1_$2").uppercase())
        else -> value
    }
}
