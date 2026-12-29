package com.leanbitlab.ltvl.ui

import android.animation.Keyframe
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.TimeInterpolator
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.util.Property
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.graphics.Color
import android.graphics.Typeface
import android.view.Choreographer
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.leanbitlab.ltvl.LtvApp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

private const val SHIFT_MS = 30_000L
private const val DIM = 0xFF808080.toInt()
private const val STAGGER_MS = 100L
private const val FLIGHT_MS = 800L

private fun typefaceFor(style: String) = when (style) {
    "bold" -> Typeface.create("sans-serif", Typeface.BOLD)
    "retro" -> Typeface.create("monospace", Typeface.NORMAL)
    "elegant" -> Typeface.create("serif", Typeface.NORMAL)
    else -> Typeface.create("sans-serif-light", Typeface.NORMAL)
}

/** Whether something at [at] with speed [v] turns around. Not while it is already on its way back in. */
internal fun turns(at: Float, v: Float, min: Float, max: Float) = at <= min && v < 0 || at >= max && v > 0

/**
 * Black screen with a dim clock that keeps moving to avoid OLED burn-in: it bounces like a DVD logo,
 * fades out and back in at a new spot, or flies there character by character.
 */
internal class DriftingClock(context: Context) : FrameLayout(context) {
    private val prefs = (context.applicationContext as LtvApp).prefs
    private val density = resources.displayMetrics.density
    private val animation = prefs.screensaverAnimation
    private val face = typefaceFor(prefs.screensaverClockStyle)
    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        clipChildren = false // scattered characters leave their line too
    }

    /** What moves on its own in the scatter style: the characters of the time, then the date. */
    internal val parts = mutableListOf<TextView>()
    /** Readable from the sofa. Smaller on a phone held upright, where a wide "12:00 AM" must fit and still have room to move. */
    private val clockDp = resources.configuration.screenWidthDp.let { (it / 7f).coerceAtMost(88f) } * prefs.screensaverClockSize / 100
    private var color = DIM
    private var shown = ""
    private var vx = 60f * density
    private var vy = 45f * density
    private var lastFrame = 0L
    private var lastSecond = 0L

    private val locale = prefs.appLanguage.let { if (it.isEmpty()) Locale.getDefault() else Locale.forLanguageTag(it) }

    private fun now() = SimpleDateFormat("${prefs.timeFormat}\n${prefs.dateFormat}", locale).format(Date())

    /**
     * One view per digit or colon, so the scatter style can move them apart. AM and PM stay whole: right-to-left
     * words would come out reversed. So does the date, unless it scatters and its letters do not join or run to the left.
     */
    private fun setText(text: String) {
        if (text == shown) return
        shown = text
        build(text, clockDp)
        val room = width * 0.9f
        if (row.measuredWidth > room) build(text, clockDp * room / row.measuredWidth) // a long date in a large size
    }

    private fun build(text: String, dp: Float) {
        row.removeAllViews()
        parts.clear()
        val (time, date) = text.split('\n', limit = 2)
        addLine(Regex("[^\\p{Nd}:]+|.").findAll(time).map { it.value }, dp)
        val apart = animation == "scatter" && !Regex("[\\p{InHebrew}\\p{InArabic}\\p{InDevanagari}]").containsMatchIn(date)
        addLine(if (apart) date.map(Char::toString).asSequence() else sequenceOf(date), dp * 0.4f)
        row.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
    }

    private fun addLine(texts: Sequence<String>, dp: Float) {
        val line = LinearLayout(context).apply { clipChildren = false }
        texts.forEach {
            val part = TextView(context).apply {
                text = it
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, dp)
                typeface = face
                textDirection = TEXT_DIRECTION_FIRST_STRONG // an Arabic date reads from the right
                setTextColor(color)
                setShadowLayer(15f, 0f, 0f, 0x60FFFFFF)
            }
            parts += part
            line.addView(part)
        }
        row.addView(line, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    private fun tint(newColor: Int) {
        color = newColor
        parts.forEach { it.setTextColor(color) }
    }

    // The 5% overscan margin. The measured size is right at once, the laid out one a frame later.
    private val minX get() = width * 0.05f
    private val minY get() = height * 0.05f
    private val maxX get() = (width * 0.95f - row.measuredWidth).coerceAtLeast(minX)
    private val maxY get() = (height * 0.95f - row.measuredHeight).coerceAtLeast(minY)

    private fun moveTo(x: Float, y: Float) {
        row.x = x.coerceIn(minX, maxX)
        row.y = y.coerceIn(minY, maxY)
    }

    private fun moveToRandomSpot() = moveTo(minX + Random.nextFloat() * (maxX - minX), minY + Random.nextFloat() * (maxY - minY))

    private val bounce = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val second = System.currentTimeMillis() / 1000
            if (second != lastSecond) { lastSecond = second; setText(now()) }
            if (lastFrame != 0L) {
                val dt = (frameTimeNanos - lastFrame) / 1e9f
                val turnX = turns(row.x + vx * dt, vx, minX, maxX)
                val turnY = turns(row.y + vy * dt, vy, minY, maxY)
                moveTo(row.x + vx * dt, row.y + vy * dt)
                if (turnX) vx = -vx
                if (turnY) vy = -vy
                if (turnX || turnY) tint(Color.HSVToColor(floatArrayOf(Random.nextFloat() * 360f, 0.6f, 0.75f)))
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

    private fun untilNextMinute() = 60_000 - System.currentTimeMillis() % 60_000

    /** Fade and scatter only redraw every [SHIFT_MS]: keep the minute right in between. Still draws nothing else. */
    private val minute = object : Runnable {
        override fun run() {
            val wait = scattered - SystemClock.uptimeMillis()
            if (wait > 0) { // new characters would snap together in the middle of a scatter
                postDelayed(this, wait)
                return
            }
            setText(now())
            postDelayed(this, untilNextMinute())
        }
    }

    /** When the running scatter is over. */
    private var scattered = 0L

    /** Quickly down to [low] in the first third, then [back] to full, as in LTvLauncher. */
    private fun dip(property: Property<View, Float>, low: Float, back: TimeInterpolator) = PropertyValuesHolder.ofKeyframe(
        property,
        Keyframe.ofFloat(0f, 1f),
        Keyframe.ofFloat(1 / 3f, low).apply { interpolator = AccelerateDecelerateInterpolator() },
        Keyframe.ofFloat(1f, 1f).apply { interpolator = back },
    )

    /** Every character flies to the new spot on its own, in a random order, and shrinks a little on the way. */
    private val scatter = object : Runnable {
        override fun run() {
            setText(now())
            val fromX = row.x
            val fromY = row.y
            moveToRandomSpot()
            val count = parts.size
            scattered = SystemClock.uptimeMillis() + count * STAGGER_MS + FLIGHT_MS
            (0 until count).shuffled().forEachIndexed { turn, i ->
                val part = parts[i]
                part.translationX = fromX - row.x
                part.translationY = fromY - row.y
                part.animate().translationX(0f).translationY(0f).setInterpolator(OvershootInterpolator(0.8f))
                    .setStartDelay(turn * STAGGER_MS).setDuration(FLIGHT_MS).start()
                ObjectAnimator.ofPropertyValuesHolder(
                    part,
                    dip(SCALE_X, 0.5f, OvershootInterpolator(1.5f)),
                    dip(SCALE_Y, 0.5f, OvershootInterpolator(1.5f)),
                    dip(ALPHA, 0.6f, AccelerateDecelerateInterpolator()),
                ).setDuration(FLIGHT_MS).apply {
                    interpolator = null // each part of the way has its own
                    startDelay = turn * STAGGER_MS
                }.start()
            }
            postDelayed(this, SHIFT_MS)
        }
    }

    init {
        setBackgroundColor(0xFF000000.toInt())
        // A time reads left to right everywhere, and the position is counted from the left.
        layoutDirection = LAYOUT_DIRECTION_LTR
        textDirection = TEXT_DIRECTION_LTR
        clipChildren = false // scattered characters leave the row
        // The glow is drawn once and then moved or faded as a picture.
        if (animation != "scatter") row.setLayerType(LAYER_TYPE_HARDWARE, null)
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post {
            if (!isAttachedToWindow) return@post // closed at once: the bounce would never stop
            setText(now())
            moveToRandomSpot()
            if (animation in setOf("fade", "scatter")) post(minute)
            when (animation) {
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

/** From then on the sleep timer of the TV counts again: a forgotten clock must not keep it on all night. */
private const val AWAKE_MS = 4 * 60 * 60_000L

class OledScreensaverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as LtvApp).evictBitmaps()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.postDelayed(letSleep, AWAKE_MS)
        window.setBackgroundDrawable(null) // the clock's own black covers it
        setContentView(DriftingClock(this))
    }

    private val handler = Handler(Looper.getMainLooper())
    private val letSleep = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    override fun onDestroy() {
        handler.removeCallbacks(letSleep)
        super.onDestroy()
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
