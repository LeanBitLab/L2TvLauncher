package com.leanbitlab.ltvl.ui

import android.animation.ValueAnimator
import android.os.Looper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import org.robolectric.annotation.GraphicsMode
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.PrefsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class FocusRingTest {
    @Test
    @Config(qualifiers = "tvdpi")
    fun theRingIsNotThinnerThanPlannedOnATv() {
        val app = RuntimeEnvironment.getApplication()
        val overlay = View(app)
        decorate(View(app), overlay, cardStyle(PrefsStore(app)))
        val states = overlay.background as StateListDrawable
        states.state = intArrayOf(android.R.attr.state_focused)
        assertEquals(4, (states.current as LayerDrawable).getLayerInsetLeft(1)) // 3dp at 213 dpi is 3.99 pixels
    }

    @Test
    fun theRingStopsBreathingAtFullOpacity() {
        val app = RuntimeEnvironment.getApplication()
        val ring = View(app).apply { id = R.id.ring }
        val card = FrameLayout(app).apply { addView(ring) }
        val prefs = PrefsStore(app)
        lift(card, true, cardStyle(prefs))
        assertNull(ring.getTag(R.id.ring)) // off by default
        prefs.highlightAnimation = true
        lift(card, true, cardStyle(prefs))
        val breathing = ring.getTag(R.id.ring) as ValueAnimator
        assertTrue(breathing.isRunning)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        assertFalse(breathing.isRunning)
        assertEquals(1f, ring.alpha, 0.001f)
    }

    @Test
    fun aFocusedCardCastsAShadowTheShapeOfItsPicture() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        val card = LayoutInflater.from(app).inflate(R.layout.item_card, FrameLayout(app), false)
        fun outline() = Outline().also { it.alpha = 1f; card.outlineProvider.getOutline(card, it) } // View sets the alpha first too
        for ((theme, shadow, corner) in listOf(Triple("premium", 24f, 16f), Triple("classic", 8f, 0f), Triple("minimal", 6f, 4f), Triple("capsule", 16f, 45f))) {
            prefs.theme = theme
            lift(card, true, cardStyle(prefs))
            assertEquals(theme, shadow, card.translationZ, 0.001f)
            val bounds = Rect()
            assertTrue(theme, outline().getRect(bounds))
            assertEquals(theme, Rect(6, 6, 166, 96), bounds) // the 160 x 90 picture inside the 6dp padding
            assertEquals(theme, corner, outline().radius, 0.001f)
            assertEquals(theme, 1f, outline().alpha, 0.001f) // a see-through outline casts no shadow
        }
        lift(card, false, cardStyle(prefs))
        assertEquals(0f, card.translationZ, 0.001f)
    }

    @Test
    fun aCardBouncesWhenItGrowsButNotWhenItShrinks() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        val card = FrameLayout(app)
        fun sizes(focused: Boolean): List<Float> {
            val sizes = mutableListOf<Float>()
            card.animate().setUpdateListener { sizes += card.scaleX } // every frame
            lift(card, focused, cardStyle(prefs))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            return sizes + card.scaleX
        }
        prefs.selectorAnimation = true
        val growing = sizes(true)
        assertTrue("${growing.max()}", growing.max() in 1.105f..1.12f)
        assertEquals(1.1f, growing.last(), 0.001f)
        val shrinking = sizes(false)
        assertTrue("${shrinking.min()}", shrinking.min() >= 1f)
        assertEquals(1f, shrinking.last(), 0.001f)
        prefs.selectorAnimation = false
        assertEquals(1.1f, sizes(true).max(), 0.001f) // at once, without the bounce
    }

    @Test
    @Config(qualifiers = "tvdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // draws real pixels
    fun noPictureShowsOutsideTheRing() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        fun draw(drawable: Drawable) = Bitmap.createBitmap(176, 99, Bitmap.Config.ARGB_8888).also {
            drawable.setBounds(0, 0, it.width, it.height)
            drawable.draw(Canvas(it))
        }
        for (theme in THEMES.keys) {
            prefs.theme = theme
            val frame = View(app)
            val overlay = View(app)
            decorate(frame, overlay, cardStyle(prefs))
            val card = draw((frame.background as GradientDrawable).apply { setColor(Color.RED) })
            val ring = draw(overlay.background.apply { state = intArrayOf(android.R.attr.state_focused) })
            for (y in 0 until card.height) {
                val x = (0 until card.width).first { Color.alpha(card.getPixel(it, y)) == 255 }
                assertEquals("$theme, row $y", 255, Color.alpha(ring.getPixel(x, y)))
            }
            assertEquals(theme, 0, Color.alpha(ring.getPixel(card.width / 2, card.height / 2)))
        }
    }
}
