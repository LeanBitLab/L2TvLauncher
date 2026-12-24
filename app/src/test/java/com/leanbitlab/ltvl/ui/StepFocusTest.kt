package com.leanbitlab.ltvl.ui

import android.app.Activity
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

@RunWith(RobolectricTestRunner::class)
class StepFocusTest {
    private class Card(view: View) : RecyclerView.ViewHolder(view)

    /** A 3-column grid of [count] cards laid out in a real RecyclerView. */
    private fun grid(count: Int, rtl: Boolean = false): RecyclerView {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val list = RecyclerView(activity)
        list.layoutManager = GridLayoutManager(activity, 3)
        list.adapter = object : RecyclerView.Adapter<Card>() {
            override fun getItemCount() = count
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                Card(View(activity).apply { isFocusable = true; layoutParams = ViewGroup.LayoutParams(100, 100) })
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
    fun rightAtTheEndOfAGridRowGoesToTheNextCardAndStaysAtTheLastOne() {
        val list = grid(7)
        assertTrue(press(list, 2, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(3, focused(list))
        assertTrue(press(list, 6, KeyEvent.KEYCODE_DPAD_RIGHT)) // end: consumed, no jump to another row
        assertEquals(6, focused(list))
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
