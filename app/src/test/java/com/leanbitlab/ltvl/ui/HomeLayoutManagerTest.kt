package com.leanbitlab.ltvl.ui

import android.view.View
import android.view.ViewGroup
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
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = object : RecyclerView.ViewHolder(object : View(context) {
                override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(100, maxOf(heights[viewType], suggestedMinimumHeight))
            }) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                holder.itemView.layoutParams = RecyclerView.LayoutParams(100, ViewGroup.LayoutParams.WRAP_CONTENT)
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
        assertTrue(manager.fits)
    }

    @Test fun aRowTallerThanTheScreenStartsBelowTheClock() {
        show(100, 1500)
        assertEquals(100, bottom(0))
        assertFalse(manager.fits)
    }

    @Test fun withoutTheClockRowsStartAtTheTop() {
        first = -1
        show(100, 200)
        assertEquals(100, bottom(0))
    }
}
