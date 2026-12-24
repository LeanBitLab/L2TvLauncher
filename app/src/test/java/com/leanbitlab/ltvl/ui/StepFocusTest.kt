package com.leanbitlab.ltvl.ui

import android.app.Activity
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
class StepFocusTest {
    private class Card(view: View) : RecyclerView.ViewHolder(view)

    /** Where any card was moved to, frame by frame. */
    private val shifts = mutableListOf<Float>()

    /** A 3-column grid of [count] cards laid out in a real RecyclerView. */
    private fun grid(count: Int, rtl: Boolean = false, row: Boolean = false): RecyclerView {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = RecyclerView(activity)
        list.layoutManager = if (row) RowLayoutManager(activity) else GridLayoutManager(activity, 3)
        list.adapter = object : RecyclerView.Adapter<Card>() {
            override fun getItemCount() = count
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                Card(object : View(activity) {
                    override fun setTranslationX(x: Float) {
                        super.setTranslationX(x)
                        shifts += x
                    }
                }.apply { isFocusable = true; layoutParams = ViewGroup.LayoutParams(100, 100) })
            override fun onBindViewHolder(holder: Card, position: Int) {
                holder.itemView.setOnKeyListener { v, code, e -> stepFocus(v, code, e) }
            }
        }
        if (rtl) list.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val root = FrameLayout(activity)
        root.addView(list, FrameLayout.LayoutParams(300, 600))
        activity.setContentView(root)
        list.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 300, 600)
        return list
    }

    private fun press(list: RecyclerView, from: Int, code: Int): Boolean {
        val card = list.findViewHolderForAdapterPosition(from)!!.itemView
        card.requestFocus()
        return card.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    }

    private fun focused(list: RecyclerView) = list.getChildAdapterPosition(list.focusedChild)

    @Test
    fun leftAndRightGoOnToTheNextLineOfAGrid() {
        for (rtl in listOf(false, true)) {
            val list = grid(7, rtl)
            val (back, on) = listOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT).let { if (rtl) it.reversed() else it }
            fun after(from: Int, code: Int) = focused(list.also { assertTrue(press(it, from, code)) })
            assertEquals(listOf(2, 3, 6), listOf(1, 2, 5).map { after(it, on) })
            assertEquals(listOf(5, 2, 0), listOf(6, 3, 1).map { after(it, back) })
            assertEquals(listOf(6, 0), listOf(after(6, on), after(0, back))) // nothing further on: the card keeps the focus
        }
    }

    @Test
    fun aCardWithNothingFurtherOnMovesThatWayAndBack() {
        fun furthest(list: RecyclerView, from: Int, code: Int): Float {
            shifts.clear()
            press(list, from, code)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
            assertEquals(0f, shifts.lastOrNull() ?: 0f, 0.01f) // back in its place
            return shifts.maxByOrNull { abs(it) } ?: 0f
        }
        val list = grid(7)
        assertEquals(8f, furthest(list, 6, KeyEvent.KEYCODE_DPAD_RIGHT), 0.5f)
        assertEquals(-8f, furthest(list, 0, KeyEvent.KEYCODE_DPAD_LEFT), 0.5f)
        assertEquals(0f, furthest(list, 2, KeyEvent.KEYCODE_DPAD_RIGHT), 0.01f) // goes on to the next line
        assertEquals(0f, furthest(list, 1, KeyEvent.KEYCODE_DPAD_RIGHT), 0.01f)
        assertEquals(0f, furthest(list, 6, KeyEvent.KEYCODE_DPAD_DOWN), 0.01f)
        assertEquals(-8f, furthest(grid(7, rtl = true), 6, KeyEvent.KEYCODE_DPAD_LEFT), 0.5f)
    }

    @Test
    fun aRowKeepsTheFocusedCardInTheMiddle() {
        val list = grid(9, row = true) // three cards fit
        fun left(position: Int): Int {
            list.findViewHolderForAdapterPosition(position)!!.itemView.requestFocus()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
            return list.findViewHolderForAdapterPosition(position)!!.itemView.left
        }
        assertEquals(listOf(0, 100, 100, 100), listOf(0, 1, 2, 3).map(::left)) // the first one has nothing before it
        assertEquals(listOf(100, 100, 100, 100, 200), (4..8).map(::left))
    }

    @Test
    fun arrowsPointOnlyWhereACardCanMove() {
        assertEquals(listOf(0f), movesFrom(0, 5, 5, rtl = false)) // a single row
        assertEquals(listOf(180f), movesFrom(0, 5, 5, rtl = true))
        assertEquals(listOf(0f, 180f, 90f, 270f), movesFrom(4, 9, 3, rtl = false))
        assertEquals(listOf(180f, 270f), movesFrom(6, 7, 3, rtl = false))
        assertEquals(emptyList<Float>(), movesFrom(0, 1, 1, rtl = false))
    }

    @Test
    fun aPressedCardShrinksAndComesBack() {
        val sizes = mutableListOf<Float>()
        val frame = View(RuntimeEnvironment.getApplication())
        frame.animate().setUpdateListener { sizes += frame.scaleX }
        press(frame)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(0.9f, sizes.min(), 0.001f)
        assertEquals(listOf(1f, 1f, 1f), listOf(frame.scaleX, frame.scaleY, frame.alpha))
    }

    @Test
    fun downMovesOneRowAndLandsOnTheLastCardOfAShortRow() {
        val list = grid(7)
        assertTrue(press(list, 1, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(4, focused(list))
        assertTrue(press(list, 4, KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(6, focused(list)) // row 3 has one card
        assertEquals(false, press(list, 6, KeyEvent.KEYCODE_DPAD_DOWN)) // last row: leaves the grid
    }

    @Test
    fun rightToLeftSwapsOnlyLeftAndRight() {
        val list = grid(7, rtl = true)
        press(list, 4, KeyEvent.KEYCODE_DPAD_UP)
        assertEquals(1, focused(list))
        press(list, 1, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(4, focused(list))
        press(list, 0, KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(1, focused(list))
        press(list, 1, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals(0, focused(list))
    }
}
