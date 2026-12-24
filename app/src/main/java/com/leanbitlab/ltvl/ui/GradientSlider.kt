package com.leanbitlab.ltvl.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.SeekBar

/** A pill-shaped slider whose track shows the colors it selects; D-pad and touch. [colors] is read on every draw. */
class GradientSlider(
    context: Context,
    private val max: Int,
    private val step: Int,
    var progress: Int,
    private val colors: () -> IntArray,
    private val onChange: (Int) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val track = RectF()
    private val inset = 16 * density

    init {
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        val half = 8 * density
        track.set(inset, height / 2f - half, width - inset, height / 2f + half)
        paint.alpha = 255
        paint.shader = LinearGradient(track.left, 0f, track.right, 0f, colors(), null, Shader.TileMode.CLAMP)
        canvas.drawRoundRect(track, half, half, paint)
        paint.shader = null
        val x = track.left + track.width() * progress / max
        val r = 11 * density
        paint.color = Color.WHITE
        canvas.drawCircle(x, height / 2f, r, paint)
        paint.color = Color.BLACK
        paint.alpha = 60
        canvas.drawCircle(x, height / 2f, r - 3 * density, paint)
    }

    private fun set(value: Int) {
        val v = value.coerceIn(0, max)
        if (v == progress) return
        progress = v
        invalidate()
        onChange(v)
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED) // TalkBack reads the new value
    }

    /** TalkBack treats it as the system's own slider: it reads the value and can change it. */
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = SeekBar::class.java.name
        @Suppress("DEPRECATION") // the constructor needs Android 11
        info.rangeInfo = AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0f, max.toFloat(), progress.toFloat())
        if (progress < max) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        if (progress > 0) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.className = SeekBar::class.java.name
        event.itemCount = max
        event.currentItemIndex = progress
    }

    override fun performAccessibilityAction(action: Int, arguments: Bundle?): Boolean {
        when (action) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> set(progress + step)
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> set(progress - step)
            else -> return super.performAccessibilityAction(action, arguments)
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        if (event.action == MotionEvent.ACTION_DOWN) requestFocusFromTouch()
        set(((event.x - inset) / (width - 2 * inset) * max).toInt())
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> { set(progress - step); true }
        KeyEvent.KEYCODE_DPAD_RIGHT -> { set(progress + step); true }
        else -> super.onKeyDown(keyCode, event)
    }
}
