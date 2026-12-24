package com.leanbitlab.ltvl.ui

import android.animation.ValueAnimator
import android.os.Looper
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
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
}
