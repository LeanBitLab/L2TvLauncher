package com.leanbitlab.ltvl.ui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class HomeLayoutManagerTest {
    private val context = RuntimeEnvironment.getApplication()
    private var heights = listOf<Int>()
    private var first = 1
    private val manager = HomeLayoutManager(context) { first }
    private val list = RecyclerView(context).apply {
        layoutManager = manager
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = heights.size
            override fun getItemViewType(position: Int) = position
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(FrameLayout(context).apply {
                addView(object : View(context) {
                    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(100, heights[viewType])
                }.apply { isFocusableInTouchMode = true })
            }) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                holder.itemView.layoutParams = RecyclerView.LayoutParams(100, ViewGroup.LayoutParams.WRAP_CONTENT)
                (holder.itemView as ViewGroup).getChildAt(0).requestLayout() // its height can be new
            }
        }
    }

    private fun show(vararg rows: Int, height: Int = 1000) {
        heights = rows.toList()
        list.adapter!!.notifyDataSetChanged()
        list.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 100, height)
    }

    private fun bottom(position: Int) = manager.findViewByPosition(position)!!.bottom

    @Test fun firstRowEndsAtTheBottom() {
        show(100, 200)
        assertEquals(1000, bottom(1))
        assertEquals(0, manager.findViewByPosition(0)!!.top)
        show(100, 200, 300, 300) // more rows wait below the screen
        assertEquals(1000, bottom(1))
        show(100, 400, 300) // a taller first row
        assertEquals(1000, bottom(1))
        show(100, 400, 300, height = 700) // less room, such as when the status bar appears
        assertEquals(700, bottom(1))
    }

    @Test fun spacersBeforeTheFirstRowCount() {
        first = 2
        show(100, 50, 200, 300)
        assertEquals(1000, bottom(2))
        assertEquals(0, manager.overflow)
    }

    @Test fun aRowTallerThanTheScreenStartsBelowTheClock() {
        show(100, 1500)
        assertEquals(100, bottom(0))
        assertEquals(600, manager.overflow)
    }

    @Test fun aTallRowThatChangedWhileScrolledAwayIsMeasuredAgain() {
        show(100, 1500)
        manager.onScrollStateChanged(RecyclerView.SCROLL_STATE_IDLE)
        assertFalse(list.isLayoutRequested)
        heights = listOf(100, 1700)
        val row = manager.findViewByPosition(1) as ViewGroup
        row.getChildAt(0).forceLayout() // unlike requestLayout, this does not reach the list
        row.forceLayout()
        manager.measureChildWithMargins(row, 0, 0)
        manager.onScrollStateChanged(RecyclerView.SCROLL_STATE_IDLE)
        assertTrue(list.isLayoutRequested)
    }

    @Test fun withoutTheClockRowsStartAtTheTop() {
        first = -1
        show(100, 200)
        assertEquals(100, bottom(0))
    }

    @Test fun aClockWithTooLittleRoomDoesNotCountAsFitting() {
        show(100, 950, 300) // 50 left, and the clock needs 100
        assertEquals(50, manager.overflow)
        show(100, 850, 300)
        assertEquals(0, manager.overflow)
    }

    /** The row is a title of 200 with a card of 100 below it. */
    @Test fun goingUpShowsTheTitleAboveTheCard() {
        first = -1
        show(300, 300, 300, 300, 300)
        list.scrollBy(0, 500)
        val row = manager.findViewByPosition(1)!!
        assertEquals(-200, row.top)
        manager.requestChildRectangleOnScreen(list, row, Rect(0, 200, 100, 300), true, false)
        assertEquals(0, manager.findViewByPosition(1)!!.top)
        // A card further down a very tall row wins over the title.
        show(1500, 300)
        list.scrollBy(0, -2000)
        list.scrollBy(0, 400)
        manager.requestChildRectangleOnScreen(list, manager.findViewByPosition(0)!!, Rect(0, 1100, 100, 1200), true, false)
        assertEquals(-400, manager.findViewByPosition(0)!!.top)
    }
}
