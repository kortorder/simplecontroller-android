package com.example.simplecontroller.io

import com.example.simplecontroller.model.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class IphoneFloatingZonesTest {
    private fun fixture(name: String) = listOf(File("profiles", name), File("../profiles", name))
        .first { it.isFile }.readText()
    private fun nativePages() = Json.parseToJsonElement(fixture("GTA-6-Prep.native20-source.json"))
        .jsonObject.getValue("profiles").jsonArray.single().jsonObject.getValue("pages").jsonArray

    @Test fun publicIphoneRingMatchesTheReferenceAndroidConversion() {
        val reference = decodeControllerProfileTransfer(
            fixture("GTA-6-Prep.simplecontroller-profile.json"), "GTA 6 Prep").result.profile
        val converted = nativePages().map { iphoneZones(it.jsonObject, 337f, 428f) }
        assertEquals(reference.pages.map { it.floatingZones }, converted)
        assertEquals("LT:0.5", converted.flatten().single().ring!!.knobs.single().fire.adsPayload)
    }

    @Test fun ringBindingsUseTheSameAliasesAsRegularButtons() {
        val page = nativePages().map { it.jsonObject }.single { it.getValue("floatingRingZones").jsonArray.isNotEmpty() }
        val replaced = Json.parseToJsonElement(page.toString().replace("RT:0.7", "X360RSC")).jsonObject
        val ring = iphoneZones(replaced, 337f, 428f).single().ring!!
        assertEquals("X360RS", ring.knobs.single().fire.firePayload)
    }

    private val group = """{"floatingButtonZones":[{"id":"group","name":"Menu","kind":"buttonGroup",
        "memberIDs":["a"],"startMemberID":null,"groupSwipe":true,"finishIgnoresSwipes":true,
        "portraitGeometry":{"canvasWidth":200,"canvasHeight":400,"zone":{"x":0,"y":0,"width":90,"height":100}},
        "portraitMembers":[{"id":"a","frame":{"x":1,"y":2,"width":20,"height":24}}],
        "portraitRestoration":[{"id":"a","frame":{"x":10,"y":20,"width":30,"height":40}}]}]}"""

    @Test fun floatingGroupsKeepAbsoluteFramesAndRevealOnlyStart() {
        val zone = iphoneZones(Json.parseToJsonElement(group).jsonObject, 337f, 428f).single()
        assertEquals(FloatingZoneKind.BUTTON_GROUP, zone.kind)
        assertEquals("", zone.startMemberId)
        assertTrue(zone.groupSwipe && zone.finishIgnoresSwipes)
        assertEquals(200f, zone.portraitGeometry!!.canvasWidth, 0f)
        assertEquals(ControlGeometry(1f, 2f, 20f, 24f), zone.portraitMemberGeometry["a"])
        assertEquals(ControlGeometry(10f, 20f, 30f, 40f), zone.portraitRestorationGeometry["a"])
        assertNull(ControllerPage(controls = listOf(Control("a", ControlType.BUTTON, 0f, 0f, 20f, 24f, "X360A")),
            floatingZones = listOf(zone)).floatingValidationError())
    }

    @Test fun unknownSettingsFailRatherThanDroppingAnAction() {
        val invalid = group.replace("\"groupSwipe\"", "\"unsupportedAction\":true,\"groupSwipe\"")
        val failure = runCatching { iphoneZones(Json.parseToJsonElement(invalid).jsonObject, 337f, 428f) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message?.contains("unsupported settings") == true)
    }
}
