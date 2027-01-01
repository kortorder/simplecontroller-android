package com.example.simplecontroller.model
import org.junit.Assert.*
import org.junit.Test

class LiveCenterTest {
    private val stick = Control("l",ControlType.STICK,1f,1f,100f,100f,"STICK_L", stickPlusMode = true,
        rightSuperBoostCommand = "AUTO_CENTER_TOGGLE", superBoostThreshold = 0.99f)
    @Test fun toggleOnlyOnceAcrossJitterAndRearmAfterMovingInward() {
        val calls = mutableListOf<LiveCenter>()
        val edges = CenterEdges()
        for (x in listOf(.5f,.99f,1f,.98f,1f, .9f,1f)) edges.update(stick,x,0f) { calls.add(it) }
        assertEquals(listOf(LiveCenter.TOGGLE,LiveCenter.TOGGLE),calls)
    }
    @Test fun mixedDefaultsThenEnableAllIncludingButtonAim() {
        val pad = stick.copy(type=ControlType.BUTTON,buttonAimEnabled=true,buttonAimOutput=ButtonAimOutput.RIGHT_STICK,buttonAimAutoCenter=false)
        assertFalse(listOf(stick,pad).allCenterByDefault())
        assertTrue(LiveCenter.TOGGLE.apply(listOf(stick,pad).allCenterByDefault()))
        assertFalse(LiveCenter.OFF.apply(true))
        assertTrue(LiveCenter.ON.apply(true))
        assertFalse(pad.buttonAimAutoCenter)
    }
}
