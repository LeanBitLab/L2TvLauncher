package com.leanbitlab.ltvl.ui

import android.content.Context
import android.view.View
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Stretches the big clock at the top of the list so that the first row of cards ends at the bottom of the screen.
 * [firstRow] is the position of that row, or -1 when the list has no big clock.
 */
class HomeLayoutManager(context: Context, private val firstRow: () -> Int) : LinearLayoutManager(context) {
    private var clockHeight = 0

    /** The clock and the whole first row are on screen together. */
    val fits get() = clockHeight > 0

    /** The height that is left above the first row, or null while either end of it is off screen. */
    private fun freeHeight(): Int? {
        val first = firstRow()
        if (first < 1 || findViewByPosition(0) == null) return null
        var free = height - paddingTop - paddingBottom
        for (i in 1..first) free -= getDecoratedMeasuredHeight(findViewByPosition(i) ?: return null)
        return free.coerceAtLeast(0)
    }

    override fun measureChildWithMargins(child: View, widthUsed: Int, heightUsed: Int) {
        if (firstRow() > 0 && getPosition(child) == 0) child.minimumHeight = clockHeight
        super.measureChildWithMargins(child, widthUsed, heightUsed)
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        super.onLayoutChildren(recycler, state)
        val first = firstRow()
        if (first < 1 || findViewByPosition(0) == null) return
        if (freeHeight() == null && clockHeight > 0) { // the old height pushed the row off screen
            clockHeight = 0
            super.onLayoutChildren(recycler, state)
        }
        val free = freeHeight() ?: return
        if (free == clockHeight) return
        clockHeight = free
        // In the same pass, so the rows are never drawn in the wrong place.
        if (fits && (focusedChild?.let(::getPosition) ?: 0) <= first) scrollToPositionWithOffset(0, 0)
        super.onLayoutChildren(recycler, state)
    }

    override fun onScrollStateChanged(state: Int) {
        super.onScrollStateChanged(state)
        // The first row can change its height while the clock is scrolled away.
        if (state == RecyclerView.SCROLL_STATE_IDLE && freeHeight().let { it != null && it != clockHeight }) requestLayout()
    }
}
