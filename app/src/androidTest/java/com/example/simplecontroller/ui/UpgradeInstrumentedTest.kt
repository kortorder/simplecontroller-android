package com.example.simplecontroller.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.simplecontroller.MainActivity
import com.example.simplecontroller.io.decodeControllerProfile
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class UpgradeInstrumentedTest {
    @Test fun savedProfileStillOpensAfterAnUpdate() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val file = ctx.getFileStreamPath("layout_default.json")
        val expected = InstrumentationRegistry.getArguments().getString("previousDefaultSha256")
        fun checkPreviousFile() {
            if (expected != null) {
                val actual = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    .joinToString("") { "%02x".format(it) }
                assertEquals(expected, actual)
                val profile = decodeControllerProfile(file.readText(), "default").profile
                assertTrue(profile.pages.isNotEmpty())
            }
        }
        checkPreviousFile()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { assertTrue(it.controllerProfileForSave().pages.isNotEmpty()) }
        }
        checkPreviousFile()
    }
}
