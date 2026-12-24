package com.leanbitlab.ltvl.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.graphics.Color
import android.graphics.Typeface
import android.view.Choreographer
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.leanbitlab.ltvl.LtvApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.random.Random

private const val SHIFT_MS = 30_000L
private const val DIM = 0xFF808080.toInt()
private const val STAGGER_MS = 100L

private fun typefaceFor(style: String) = when (style) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD)
    "retro", "digital" -> Typeface.create("monospace", Typeface.NORMAL)
    "elegant" -> Typeface.create("serif", Typeface.NORMAL)
    "neon" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
    "pixel" -> Typeface.create("monospace", Typeface.BOLD)
    else -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
}

/**
 * Black screen with a dim clock that keeps moving to avoid OLED burn-in: it bounces like a DVD logo,
 * fades out and back in at a new spot, or scatters character by character.
 */
internal class DriftingClock(context: Context) : FrameLayout(context) {
    private val prefs = (context.applicationContext as LtvApp).prefs
    private val density = resources.displayMetrics.density
    private val face = typefaceFor(prefs.screensaverClockStyle)
    private val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private var color = DIM
    private var shown = ""
    private var vx = 60f * density
    private var vy = 45f * density
    private var lastFrame = 0L
    private var lastSecond = 0L

    private val locale = prefs.appLanguage.let { if (it.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(it) }

    private fun now() = SimpleDateFormat(prefs.timeFormat, locale).format(Date())

    /** One view per digit or colon, so the scatter style can move them apart. AM and PM stay whole: right-to-left words would come out reversed. */
    private fun setText(text: String) {
        if (text == shown) return
        shown = text
        row.removeAllViews()
        Regex("[^\\p{Nd}:]+|.").findAll(text).forEach { part ->
            row.addView(TextView(context).apply {
                this.text = part.value
                textSize = 48f
                typeface = face
                setTextColor(color)
                setShadowLayer(15f, 0f, 0f, 0x60FFFFFF)
            })
        }
        row.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
    }

    private fun tint(newColor: Int) {
        color = newColor
        for (i in 0 until row.childCount) (row.getChildAt(i) as TextView).setTextColor(color)
    }

    /** Stays inside the 5% overscan margin. */
    private fun moveToRandomSpot() {
        row.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        row.x = width * 0.05f + Random.nextFloat() * (width * 0.9f - row.measuredWidth).coerceAtLeast(0f)
        row.y = height * 0.05f + Random.nextFloat() * (height * 0.9f - row.measuredHeight).coerceAtLeast(0f)
    }

    private val bounce = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val second = System.currentTimeMillis() / 1000
            if (second != lastSecond) { lastSecond = second; setText(now()) }
            if (lastFrame != 0L) {
                val dt = (frameTimeNanos - lastFrame) / 1e9f
                val maxX = width * 0.95f - row.width
                val maxY = height * 0.95f - row.height
                var bounced = false
                row.x += vx * dt
                row.y += vy * dt
                if (row.x <= width * 0.05f) { vx = abs(vx); bounced = true } else if (row.x >= maxX) { vx = -abs(vx); bounced = true }
                if (row.y <= height * 0.05f) { vy = abs(vy); bounced = true } else if (row.y >= maxY) { vy = -abs(vy); bounced = true }
                if (bounced) tint(Color.HSVToColor(floatArrayOf(Random.nextFloat() * 360f, 0.6f, 0.75f)))
            }
            lastFrame = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val fade = object : Runnable {
        override fun run() {
            row.animate().alpha(0f).setDuration(600).withEndAction {
                setText(now())
                moveToRandomSpot()
                row.animate().alpha(1f).setDuration(600).start()
            }.start()
            postDelayed(this, SHIFT_MS)
        }
    }

    /** Fade and scatter only redraw every [SHIFT_MS]: keep the minute right in between. */
    private val minute = object : Runnable {
        override fun run() {
            val wait = scattered - SystemClock.uptimeMillis()
            if (wait > 0) { // new characters would snap together in the middle of a scatter
                postDelayed(this, wait)
                return
            }
            setText(now())
            postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }

    /** When the running scatter is over. */
    private var scattered = 0L

    private fun jitter() = (Random.nextFloat() - 0.5f) * 60f * density

    private val scatter = object : Runnable {
        override fun run() {
            val count = row.childCount
            scattered = SystemClock.uptimeMillis() + 2 * (count * STAGGER_MS + 400) + STAGGER_MS // 9:59 comes back as 10:00
            for (i in 0 until count) {
                row.getChildAt(i).animate().alpha(0f).translationX(jitter()).translationY(jitter())
                    .setStartDelay(i * STAGGER_MS).setDuration(400).start()
            }
            postDelayed({
                shown = ""
                setText(now())
                moveToRandomSpot()
                for (i in 0 until row.childCount) {
                    row.getChildAt(i).apply {
                        alpha = 0f
                        translationX = jitter()
                        translationY = jitter()
                        animate().alpha(1f).translationX(0f).translationY(0f).setStartDelay(i * STAGGER_MS).setDuration(400).start()
                    }
                }
            }, count * STAGGER_MS + 400)
            postDelayed(this, SHIFT_MS)
        }
    }

    init {
        setBackgroundColor(0xFF000000.toInt())
        // A time reads left to right everywhere, and the position is counted from the left.
        layoutDirection = LAYOUT_DIRECTION_LTR
        textDirection = TEXT_DIRECTION_LTR
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post {
            setText(now())
            moveToRandomSpot()
            if (prefs.screensaverAnimation in setOf("fade", "scatter")) post(minute)
            when (prefs.screensaverAnimation) {
                "fade" -> postDelayed(fade, SHIFT_MS)
                "scatter" -> postDelayed(scatter, SHIFT_MS)
                else -> Choreographer.getInstance().postFrameCallback(bounce)
            }
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(fade)
        removeCallbacks(scatter)
        removeCallbacks(minute)
        Choreographer.getInstance().removeFrameCallback(bounce)
        row.animate().cancel()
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

    /** Another app opened on top: the clock would keep animating behind it. */
    override fun onStop() {
        super.onStop()
        finish()
    }

    private val pressed = HashSet<Int>()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode in setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)) return super.dispatchKeyEvent(event)
        // Close on release so the press does not reach the launcher. The release of the key that
        // started the screensaver (Enter on the Start item) arrives here too and must not close it.
        if (event.action == KeyEvent.ACTION_DOWN) pressed += event.keyCode
        else if (pressed.remove(event.keyCode)) finish()
        return true
    }
}
