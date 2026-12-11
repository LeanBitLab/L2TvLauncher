package com.leanbitlab.ltvl.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import com.leanbitlab.ltvl.LtvApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private const val SHIFT_MS = 30_000L

/** Black screen with a dim clock that jumps to a new spot to avoid OLED burn-in. */
internal class DriftingClock(context: Context) : FrameLayout(context) {
    private val clock = TextView(context).apply {
        textSize = 48f
        setTextColor(0xFF808080.toInt())
    }
    private val format = (context.applicationContext as LtvApp).prefs.timeFormat
    private val shift = object : Runnable {
        override fun run() {
            clock.text = SimpleDateFormat(format, Locale.getDefault()).format(Date())
            clock.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
            // Stay inside the 5% overscan margin.
            clock.x = width * 0.05f + Random.nextFloat() * (width * 0.9f - clock.measuredWidth).coerceAtLeast(0f)
            clock.y = height * 0.05f + Random.nextFloat() * (height * 0.9f - clock.measuredHeight).coerceAtLeast(0f)
            postDelayed(this, SHIFT_MS)
        }
    }

    init {
        setBackgroundColor(0xFF000000.toInt())
        addView(clock, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(shift)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(shift)
        super.onDetachedFromWindow()
    }
}

class OledScreensaverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as LtvApp).evictBitmaps()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(DriftingClock(this))
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Close on release so the press does not reach the launcher.
        if (event.action == KeyEvent.ACTION_UP) finish()
        return true
    }
}
