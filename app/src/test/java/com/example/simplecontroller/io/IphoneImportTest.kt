package com.example.simplecontroller.io

import com.example.simplecontroller.model.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class IphoneImportTest {
    private val source = listOf(File("../profiles"),File("profiles")).first { it.isDirectory }
        .resolve("GTA-6-Prep.native20-source.json").readText()

    @Test fun currentImporterReadsAllReferenceControlsAndRoundTrips() {
        val imported = decodeProfileTransferDocument(source, "Example") as ProfileTransferDocument.Single
        val profile = imported.imported.result.profile
        assertEquals(4, profile.pages.size)
        assertEquals(50, profile.pages.sumOf { it.controls.size })
        assertEquals(1, profile.pages.flatMap { it.floatingZones }.size)
        assertTrue(profile.pages.flatMap { it.controls }.any { it.buttonAimEnabled })
        assertTrue(profile.pages.flatMap { it.controls }.any { it.stickPlusMode })
        assertEquals(profile, decodeControllerProfile(encodeControllerProfile(profile), "Copy").profile)
    }

    @Test fun rejectUnknownVersionsBeforeImport() {
        val future = source.replace("\"version\":20", "\"version\":99")
        assertNotEquals(source, future)
        assertTrue(runCatching { decodeProfileTransferDocument(future, "Future") }.isFailure)
    }

    @Test fun singleAndBulkExportIncludeNewSettingsButNeverRuntimeState() {
        val c = Control("toggle",ControlType.BUTTON,1f,2f,44f,44f,"AUTO_CENTER_TOGGLE")
        val profile = ControllerProfile(homePageId = "p",pages = listOf(ControllerPage("p","Walk",listOf(c))))
        val encoded = encodeControllerProfile(profile)
        assertEquals(18, decodeControllerProfile(encoded,"Walk").profile.formatVersion)
        assertFalse(encoded.contains("centerOverride"))
        val library = ControllerProfilesBackup(activeControllerProfileName = "Play",
            controllerProfiles = listOf(NamedControllerProfile("Play",profile)))
        val backup = encodeControllerProfilesBackup(library)
        assertEquals(18,decodeControllerProfilesBackup(backup).backup.controllerProfiles.first().profile.formatVersion)
        assertTrue(runCatching { decodeControllerProfilesBackup(backup.replace("\"formatVersion\": 18","\"formatVersion\": 17")) }.isFailure)
        assertTrue(isPageTransportCommand("AUTO_CENTER_TOGGLE"))
        assertNotNull(c.copy(macroModeEnabled=true).liveCenterError())
        assertNotNull(c.copy(payload="AUTO_CENTER_ON,X360A").liveCenterError())
        assertNull(c.liveCenterError())
    }
}
