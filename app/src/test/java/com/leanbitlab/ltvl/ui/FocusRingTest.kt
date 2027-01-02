package com.leanbitlab.ltvl.ui

import android.animation.ValueAnimator
import android.os.Looper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import org.robolectric.annotation.GraphicsMode
import android.graphics.Outline
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.ColorUtils
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.databinding.ItemCardBinding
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
        for ((theme, shadow, corner) in listOf(Triple("premium", 24f, 16f), Triple("classic", 8f, 0f), Triple("capsule", 16f, 45f))) {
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun nothingIsDrawnBehindASeeThroughPicture() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        for (theme in THEMES.keys) for (hideRing in listOf(false, true)) for (focused in listOf(false, true)) {
            prefs.theme = theme
            prefs.hideHighlightOutline = hideRing
            val b = ItemCardBinding.inflate(LayoutInflater.from(app))
            b.name.visibility = View.GONE
            fun pixels(seeThrough: Boolean): Pair<Int, Int> {
                decorate(b, cardStyle(prefs), seeThrough)
                if (focused) b.ring.background.state = intArrayOf(android.R.attr.state_focused)
                b.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                b.root.layout(0, 0, b.root.measuredWidth, b.root.measuredHeight)
                val card = Bitmap.createBitmap(b.root.width, b.root.height, Bitmap.Config.ARGB_8888)
                b.root.draw(Canvas(card))
                val row = (0 until card.width).map { Color.alpha(card.getPixel(it, card.height / 2)) }
                return row.subList(b.frame.left, b.frame.right).max() to row.max()
            }
            val case = "$theme, outline hidden: $hideRing, focused: $focused"
            assertTrue(case, pixels(false).first > 0)
            val (picture, all) = pixels(true)
            assertEquals(case, 0, picture)
            assertEquals(case, focused && !hideRing, all > 0) // only the outline is left
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aSeeThroughPictureCastsAShadowOfItsOwnShape() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app).apply { hideHighlightOutline = true }
        for (theme in THEMES.keys) {
            prefs.theme = theme
            val style = cardStyle(prefs)
            val b = ItemCardBinding.inflate(LayoutInflater.from(app))
            b.name.visibility = View.GONE
            b.image.setImageBitmap(Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888).also { // a box of 20 x 20 in the middle
                Canvas(it).drawRect(70f, 35f, 90f, 55f, Paint().apply { color = PICTURE })
            })
            lift(b.root, true, style)
            decorate(b, style, seeThrough = true) // the picture comes after the focus
            b.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            b.root.layout(0, 0, b.root.measuredWidth, b.root.measuredHeight)
            fun alpha(x: Int, y: Int): Int {
                val card = Bitmap.createBitmap(b.root.width, b.root.height, Bitmap.Config.ARGB_8888)
                b.root.draw(Canvas(card))
                return Color.alpha(card.getPixel(b.frame.left + x, b.frame.top + y))
            }
            assertTrue(theme, Outline().also { it.alpha = 1f; b.root.outlineProvider.getOutline(b.root, it) }.isEmpty) // not Android's
            assertTrue(theme, alpha(80, 57) > 0) // under the box
            assertEquals(theme, 0, alpha(10, 45)) // but not where the card would end
            lift(b.root, false, style)
            assertEquals(theme, 0, alpha(80, 57))
            lift(b.root, true, style)
            decorate(b, style.copy(shadowColor = Color.TRANSPARENT), seeThrough = true)
            assertEquals(theme, 0, alpha(80, 57))
        }
    }

    @Test
    fun textStaysReadableOnAFocusedRowWithAnyAccent() {
        for (accent in listOf(Color.WHITE, Color.YELLOW, Color.CYAN, Color.GREEN, Color.RED, 0xFF7C4DFF.toInt())) {
            val fill = focusedBox(accent, 1f).color!!.defaultColor
            val grey = ColorUtils.compositeColors(0xB3FFFFFF.toInt(), fill) // the value under a label
            val contrast = ColorUtils.calculateContrast(grey, fill)
            assertTrue("%08X on %08X: %.1f".format(accent, fill, contrast), contrast >= 4.5)
        }
    }

    @Test
    fun theShadowDoesNotShowThroughAFocusedCard() {
        val app = RuntimeEnvironment.getApplication()
        val b = ItemCardBinding.inflate(LayoutInflater.from(app))
        decorate(b, cardStyle(PrefsStore(app)))
        fun alpha() = Color.alpha((b.frame.background as GradientDrawable).color!!.getColorForState(b.frame.drawableState, 0))
        assertEquals(0xCC, alpha())
        FrameLayout(app).addView(b.root)
        b.root.isFocusableInTouchMode = true // the test runs in touch mode, a TV does not
        b.root.requestFocus()
        assertTrue(b.root.isFocused)
        assertEquals(0xFF, alpha())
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
        prefs.theme = "modern" // grows to 1.1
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
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aBlackBannerHasAVisibleEdge() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        for (theme in THEMES.keys) for (hideRing in listOf(false, true)) {
            prefs.theme = theme
            prefs.hideHighlightOutline = hideRing
            val b = ItemCardBinding.inflate(LayoutInflater.from(app))
            b.name.visibility = View.GONE
            decorate(b, cardStyle(prefs))
            (b.frame.background as GradientDrawable).setColor(Color.BLACK)
            b.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            b.root.layout(0, 0, b.root.measuredWidth, b.root.measuredHeight)
            val card = Bitmap.createBitmap(b.root.width, b.root.height, Bitmap.Config.ARGB_8888)
            Canvas(card).run { drawColor(Color.BLACK); b.root.draw(this) }
            val lit = (0 until card.width).filter { card.getPixel(it, card.height / 2) != Color.BLACK }
            // On the picture, at both sides and thin: the round tip of a capsule blends over two pixels.
            assertEquals(theme, listOf(b.frame.left, b.frame.right - 1), listOf(lit.first(), lit.last()))
            assertTrue("$theme $lit", lit.all { it < b.frame.left + 2 || it >= b.frame.right - 2 })
        }
    }

    @Test
    @Config(qualifiers = "tvdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // draws real pixels
    fun theOutlineIsApartFromThePictureAllAround() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PrefsStore(app)
        for ((theme, width) in listOf("modern" to 4, "premium" to 4, "glow" to 5, "squircle" to 4, "classic" to 5, "capsule" to 4)) {
            prefs.theme = theme
            val b = ItemCardBinding.inflate(LayoutInflater.from(app))
            b.name.visibility = View.GONE
            decorate(b, cardStyle(prefs))
            (b.frame.background as GradientDrawable).setColor(PICTURE)
            b.ring.background.state = intArrayOf(android.R.attr.state_focused)
            b.root.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            b.root.layout(0, 0, b.root.measuredWidth, b.root.measuredHeight)
            val card = Bitmap.createBitmap(b.root.width, b.root.height, Bitmap.Config.ARGB_8888)
            b.ring.background.let { it.setBounds(0, 0, b.ring.width, b.ring.height) }
            b.root.draw(Canvas(card))
            /** From outside to the middle: the lengths of the outline, the gap and the start of the picture. */
            fun walk(x: Int, y: Int, dx: Int, dy: Int): Pair<Int, Int> {
                val pixels = (0 until card.height / 2).map { card.getPixel(x + it * dx, y + it * dy) }
                val line = pixels.indexOfFirst { Color.alpha(it) == 255 }
                assertTrue("$theme has an outline", line >= 0 && pixels[line] != PICTURE)
                val gap = line + pixels.drop(line).indexOfFirst { Color.alpha(it) == 0 }
                val picture = pixels.indexOfFirst { it == PICTURE }
                assertTrue("$theme: outline from $line, gap from $gap, picture from $picture", gap in (line + 1) until picture)
                return gap - line to picture - gap
            }
            for ((line, gap) in listOf(walk(0, card.height / 2, 1, 0), walk(card.width - 1, card.height / 2, -1, 0),
                walk(card.width / 2, 0, 0, 1), walk(card.width / 2, card.height - 1, 0, -1))) {
                assertEquals(theme, width, line)
                assertTrue("$theme gap $gap", gap >= 3)
            }
            walk(0, 0, 1, 1) // a corner
            walk(card.width - 1, card.height - 1, -1, -1)
        }
    }
}

private const val PICTURE = Color.RED
