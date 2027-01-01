package com.example.simplecontroller.ui

import android.content.Context
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.children
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.simplecontroller.MainActivity
import com.example.simplecontroller.R
import com.example.simplecontroller.model.*
import com.example.simplecontroller.net.NetworkClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompactMenusInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val base get() = instrumentation.targetContext
    private fun View.findByLabel(label: String): View? {
        if (contentDescription == label || (this is TextView && text == label)) return this
        return if (this is ViewGroup) children.firstNotNullOfOrNull { it.findByLabel(label) } else null
    }

    private fun fire(view: View, action: Int, x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(now,now,action,x,y,0)
        try { view.dispatchTouchEvent(e) } finally { e.recycle() }
    }

    @Test fun independentFoldingVerticalDragAndRestorePreserveThePlayPlane() = instrumentation.runOnMainSync {
        val prefs = base.getSharedPreferences("compact_menus",Context.MODE_PRIVATE)
        val saved = prefs.all
        try {
            prefs.edit().clear().commit()
            val ctx=ContextThemeWrapper(base,androidx.appcompat.R.style.Theme_AppCompat)
            val root = SafeControlAreaLayout(ctx)
            val plane = FrameLayout(ctx)
            val status = TextView(ctx)
            val classic = android.widget.Button(ctx)
            plane.addView(status)
            plane.addView(classic)
            root.addView(plane)
            root.configure(true,plane,status,listOf(classic)) {}
            root.applySystemInsets(0,40,0,60)
            var stops=0
            fun newMenus() = CompactMenus(ctx,{}, {}, {}, {}, {}, {}, {}, { stops++ })
            var menu = newMenus()
            fun layout(w: Int = 1080, h: Int = 2120) {
                root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
                root.layout(0,0,w,h)
                assertEquals(40,plane.top)
                assertEquals(h-60,plane.bottom)
                assertEquals(w,plane.width)
            }
            fun click(label: String) {
                assertTrue("Missing $label", menu.findByLabel(label)?.performClick() == true)
                layout()
            }
            root.compact(menu,status)
            layout()
            click("Stop")
            assertEquals(1,stops)
            click("Turn menu vertical")
            val dock = menu.getChildAt(1)
            assertTrue(dock.height > dock.width)
            val startY = dock.y
            val handle = (dock as ViewGroup).getChildAt(0)
            fire(handle,0,10f,10f); fire(handle,2,-210f,-380f); fire(handle,1,10f,10f)
            layout()
            assertTrue(dock.y < startY)
            val draggedY = dock.y
            click("Minimize top menu")
            click("Minimize bottom menu")
            assertEquals(1,dock.childCount)
            assertTrue(menu.getChildAt(0).width < 300)
            menu = newMenus()
            root.compact(menu,status)
            layout()
            click("✎")
            assertEquals(draggedY,menu.getChildAt(1).y,1f)
            click("☰")
            assertEquals(0,menu.getChildAt(0).top)
            menu.update("Connected","On",true,"Testing",true,"Walk")
            layout(1840,940)
            assertNotNull(menu.findByLabel("Save"))
            assertNotNull(menu.findByLabel("Add"))
            assertTrue(menu.getChildAt(1).bottom <= menu.height)
            layout()
            assertEquals(0,menu.getChildAt(0).top)
            menu.restorePositions()
            layout()
            root.compact(null,status)
            root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2120,View.MeasureSpec.EXACTLY))
            root.layout(0,0,1080,2120)
            assertTrue(plane.top>40)
            assertEquals(View.VISIBLE,classic.visibility)
        } finally {
            val restore = prefs.edit().clear()
            saved.forEach { (k,v) -> when(v) {
                is Boolean -> restore.putBoolean(k,v)
                is Float -> restore.putFloat(k,v)
            } }
            restore.commit()
        }
    }

    @Test fun liveToggleStopsRetainedStickWithoutChangingSettingsAndPickupCentersOnlyLeft() {
        val prefs = base.getSharedPreferences("layout",Context.MODE_PRIVATE)
        val name = prefs.getString("current",null)
        val file = base.getFileStreamPath("layout_livetoggle-instrumented.json")
        val original = if(file.isFile) file.readBytes() else null
        try {
            GlobalSettings.editMode = false
            base.getSharedPreferences("network",Context.MODE_PRIVATE).edit().putString("outputMode","PRACTICE").commit()
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val l = Control("l",ControlType.STICK,0f,0f,200f,200f,"STICK_L")
                val r = l.copy(id="r", x=250f, payload="STICK_R")
                val toggle=l.copy(id="toggle",type=ControlType.BUTTON,payload="AUTO_CENTER_TOGGLE",y=220f)
                val pickup=toggle.copy(id="pickup",payload="X360LB",x=250f,centerLeftStickBeforePress=true)
                val p=ControllerProfile(homePageId="p",pages=listOf(ControllerPage("p","Walk",listOf(l,r,toggle,pickup))))
                scenario.onActivity { a ->
                    val install=a.javaClass.getDeclaredMethod("installProfile",String::class.java,ControllerProfile::class.java)
                    install.isAccessible=true
                    install.invoke(a,"livetoggle-instrumented",p)
                }
                instrumentation.waitForIdleSync()
                fun views(a:MainActivity) = a.findViewById<FrameLayout>(R.id.canvas).children
                    .filterIsInstance<ControlView>().associateBy { it.model.id }
                fun tap(v:ControlView) { fire(v,0,50f,50f); fire(v,1,50f,50f) }
                scenario.onActivity { a ->
                    val vs=views(a)
                    assertTrue(a.centersOnLift())
                    tap(vs.getValue("toggle"))
                    assertFalse(a.centersOnLift())
                    for(id in listOf("l","r")) {
                        val v=vs.getValue(id)
                        fire(v,0,100f,100f);fire(v,2,160f,100f);fire(v,1,160f,100f)
                    }
                }
                SystemClock.sleep(250)
                scenario.onActivity { a ->
                    val vs=views(a)
                    val held = NetworkClient.localOutput.value.gamepad
                    assertTrue(held.leftX > 15000 && held.rightX > 15000)
                    tap(vs.getValue("pickup"))
                    assertEquals(0,NetworkClient.localOutput.value.gamepad.leftX)
                    assertEquals(held.rightX,NetworkClient.localOutput.value.gamepad.rightX)
                    tap(vs.getValue("toggle"))
                    assertTrue(a.centersOnLift())
                    assertEquals(0,NetworkClient.localOutput.value.gamepad.rightX)
                    assertTrue(a.controllerProfileForSave().pages.single().controls.all { it.autoCenter })
                }
            }
        } finally {
            prefs.edit().putString("current",name).commit()
            if(original==null) file.delete() else file.writeBytes(original)
        }
    }
}
