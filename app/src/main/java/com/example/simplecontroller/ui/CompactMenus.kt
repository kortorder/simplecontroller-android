package com.example.simplecontroller.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.simplecontroller.R

/**
 * Sibling of the control plane. Empty space never receives touches. Moving or
 * folding either menu never changes the controller's coordinate system.
 */
internal class CompactMenus(
    context: Context,
    bridge: () -> Unit, camera: () -> Unit, tools: () -> Unit, page: () -> Unit,
    edit: () -> Unit, add: () -> Unit, save: () -> Unit, stop: () -> Unit
) : FrameLayout(context) {
    private val prefs = context.getSharedPreferences("compact_menus", Context.MODE_PRIVATE)
    private var topFolded = prefs.getBoolean("topFolded", false)
    private var bottomFolded = prefs.getBoolean("bottomFolded", false)
    private var vertical = prefs.getBoolean("vertical", false)
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val top = LinearLayout(context)
    private val bottom = LinearLayout(context)
    var onDrag: () -> Unit = {}
    private var movingMenu: View? = null
    private var editing = false
    private fun dp(size: Int) = AppUiStyle.dp(context, size)
    private fun key(view: View) = (if (maxW > maxH) "wide." else "tall.") + when (view) {
        top -> "topDot"
        else -> if (bottomFolded) "bottomDot" else "bottom"
    }
    private fun item(label: String, description: String, primary: Boolean = false,
        circle: Boolean = false, action: () -> Unit) = Button(context).apply {
        text = label
        contentDescription = description
        AppUiStyle.button(this, primary)
        if (circle) background = AppUiStyle.ripple(context, if (primary) R.color.ui_accent else R.color.ui_surface_raised, 28)
        minWidth = 0
        minHeight = 0
        minimumWidth = 0
        minimumHeight = 0
        setPadding(dp(2),0,dp(2),0)
        maxLines = 2
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(this, 9,
            if (circle) 21 else 14, 1, TypedValue.COMPLEX_UNIT_DIP)
        setOnClickListener { action() }
    }

    private val bridgeKey = item("Bridge", "Bridge menu", action = bridge)
    private val cameraKey = item("Camera", "Camera Follow", action = camera)
    private val toolsKey = item("All controls", "All controls", action = tools)
    private val pageKey = item("Page", "Choose page", action = page)
    private val editKey = item("Edit", "Edit layout", true, action = edit)
    private val stopKey = item("Stop", "Release all controller input", action = stop).apply {
        setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.ui_danger))
    }
    private val addKey = item("Add", "Add control", action = add)
    private val saveKey = item("Save", "Save profile", action = save)
    private val foldTop = item("−", "Minimize top menu") { fold(true, true) }
    private val foldBottom = item("−", "Minimize bottom menu") { fold(false, true) }
    private val axis = item("↕", "Turn menu vertical") {
        vertical = !vertical
        prefs.edit().putBoolean("vertical",vertical).apply()
        arrange()
    }
    private val handle = item("⠿", "Drag bottom menu. Tap to return it to its default position.") {
        resetPosition(bottom)
    }
    private val topDot = item("☰", "Expand top menu. Drag to move.", true, true) { fold(true, false) }
    private val bottomDot = item("✎", "Expand bottom menu. Drag to move. Hold to release all.", false, true) { fold(false, false) }
    private val line = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(androidx.core.content.ContextCompat.getColor(context,R.color.ui_text))
        textSize = 11f
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.END
        background = AppUiStyle.surface(context, R.color.ui_surface, 8)
        contentDescription = "Live input. Tap for full details."
        setOnClickListener { tools() }
    }
    private val topRow = LinearLayout(context)
    private var maxW = 0
    private var maxH = 0

    init {
        addView(top)
        addView(bottom)
        top.orientation = LinearLayout.VERTICAL
        attachDrag(handle,bottom)
        attachDrag(topDot,top)
        attachDrag(bottomDot,bottom)
        bottomDot.setOnLongClickListener { stop(); true }
        arrange()
    }

    private fun fold(upper: Boolean, folded: Boolean) {
        if (upper) topFolded = folded else bottomFolded = folded
        prefs.edit().putBoolean(if (upper) "topFolded" else "bottomFolded",folded).apply()
        arrange()
    }

    private fun arrange() {
        topRow.removeAllViews()
        top.removeAllViews()
        bottom.removeAllViews()
        if (topFolded) top.addView(topDot,dp(44),dp(44)) else {
            listOf(bridgeKey,cameraKey,toolsKey,pageKey).forEach {
                topRow.addView(it,LinearLayout.LayoutParams(0,-1,1f))
            }
            topRow.addView(foldTop,dp(38),-1)
            top.addView(topRow,-1,dp(42))
            top.addView(line,-1,dp(18))
        }
        bottom.orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        if (bottomFolded) bottom.addView(bottomDot,dp(44),dp(44)) else {
            axis.text = if (vertical) "↔" else "↕"
            axis.contentDescription = if (vertical) "Turn menu horizontal" else "Turn menu vertical"
            val items = if (editing) listOf(handle,editKey,saveKey,addKey,stopKey,axis,foldBottom)
                        else listOf(handle,editKey,stopKey,axis,foldBottom)
            for (view in items) {
                bottom.addView(view, if (vertical) LinearLayout.LayoutParams(-1,0,1f)
                    else LinearLayout.LayoutParams(0,-1,1f))
            }
        }
        requestLayout()
    }

    fun update(mode: String, follow: String, available: Boolean, readout: String, edit: Boolean, page: String) {
        val bridgeLabel = "Bridge menu\n$mode"
        val cameraLabel = "Camera Follow\n$follow"
        if (bridgeKey.text != bridgeLabel) { bridgeKey.text = bridgeLabel; bridgeKey.contentDescription = bridgeLabel }
        if (cameraKey.text != cameraLabel) { cameraKey.text = cameraLabel; cameraKey.contentDescription = cameraLabel }
        cameraKey.isEnabled = available
        val pageLabel = if (page.isEmpty()) "Page" else "Page\n$page"
        if (pageKey.text != pageLabel) { pageKey.text = pageLabel; pageKey.contentDescription = "Choose page, $page" }
        val summary = readout.lineSequence().filter { it.isNotBlank() }.take(3).joinToString("  ")
        if (line.text != summary) line.text = summary
        if (edit != editing) {
            editing = edit
            editKey.text = if (editing) "Done" else "Edit"
            editKey.contentDescription = if (editing) "Done editing" else "Edit layout"
            arrange()
        }
    }

    fun restorePositions() {
        val edit = prefs.edit()
        prefs.all.keys.filter { it.startsWith("wide.") || it.startsWith("tall.") }.forEach { edit.remove(it) }
        edit.putBoolean("bottomFolded",false).putBoolean("topFolded",false).apply()
        topFolded = false
        bottomFolded = false
        arrange()
    }

    private fun resetPosition(view: View) {
        prefs.edit().remove(key(view)+"X").remove(key(view)+"Y").apply()
        requestLayout()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDrag(target: View, menu: View) {
        var dx = 0f; var dy = 0f; var downX = 0f; var downY = 0f
        var dragging = false
        target.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = false
                    downX = e.rawX; downY = e.rawY
                    dx = menu.x - downX; dy = menu.y - downY
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && (abs(e.rawX-downX) > slop || abs(e.rawY-downY) > slop)) {
                        dragging = true
                        movingMenu = menu
                        onDrag()
                        v.cancelLongPress()
                        v.isPressed = false
                    }
                    if (dragging) {
                        menu.x = (e.rawX + dx).coerceIn(0f, (width-menu.width).coerceAtLeast(0).toFloat())
                        menu.y = (e.rawY + dy).coerceIn(0f, (height-menu.height).coerceAtLeast(0).toFloat())
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    if (e.actionMasked == MotionEvent.ACTION_UP) {
                        prefs.edit().putFloat(key(menu)+"X",menu.x/(width-menu.width).coerceAtLeast(1))
                            .putFloat(key(menu)+"Y",menu.y/(height-menu.height).coerceAtLeast(1)).apply()
                    }
                    dragging = false
                    movingMenu = null
                    requestLayout()
                    return@setOnTouchListener true
                }
            }
            dragging
        }
    }

    override fun onMeasure(w: Int, h: Int) {
        maxW = MeasureSpec.getSize(w)
        maxH = MeasureSpec.getSize(h)
        fun exact(s: Int) = MeasureSpec.makeMeasureSpec(s, MeasureSpec.EXACTLY)
        top.measure(exact(if (topFolded) dp(44) else maxW), exact(dp(if (topFolded) 44 else 60)))
        val count = bottom.childCount
        val bw = when { bottomFolded -> 44; vertical -> 54; else -> 48 * count }
        val bh = when { bottomFolded -> 44; vertical -> 44 * count; else -> 44 }
        bottom.measure(exact(dp(bw).coerceAtMost(maxW)), exact(dp(bh).coerceAtMost(maxH)))
        setMeasuredDimension(maxW,maxH)
    }

    override fun onLayout(changed: Boolean, left: Int, topY: Int, right: Int, bottomY: Int) {
        fun place(row: LinearLayout, defaultX: Float, defaultY: Float) {
            if (row === movingMenu) return
            val fixed = row === top && !topFolded
            val x = if (fixed) 0f else prefs.getFloat(key(row)+"X",defaultX).coerceIn(0f,1f)
            val y = if (fixed) 0f else prefs.getFloat(key(row)+"Y",defaultY).coerceIn(0f,1f)
            val l = ((maxW-row.measuredWidth).coerceAtLeast(0)*x).roundToInt()
            val t = ((maxH-row.measuredHeight).coerceAtLeast(0)*y).roundToInt()
            row.translationX = 0f
            row.translationY = 0f
            row.layout(l,t,l+row.measuredWidth,t+row.measuredHeight)
        }
        place(top,1f,0f)
        place(bottom,if (bottomFolded || vertical) 1f else 0.5f,1f)
    }

    fun hit(x: Float,y: Float): Boolean {
        val pos = IntArray(2)
        return listOf(top,bottom).any { v ->
            v.getLocationOnScreen(pos)
            x >= pos[0] && x < pos[0]+v.width && y >= pos[1] && y < pos[1]+v.height
        }
    }
}
