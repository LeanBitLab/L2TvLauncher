package com.leanbitlab.ltvl.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Stretches the big clock at the top of the list so that the first row of cards ends at the bottom of the screen.
 * [firstRow] is the position of that row, or -1 when the list has no big clock.
 */
class HomeLayoutManager(context: Context, private val firstRow: () -> Int) : LinearLayoutManager(context) {
    private var clockHeight = 0

    /** What the text of the clock needs, and the height above the first row (negative for a row taller than the screen). */
    private var clockContent = 0
    private var spare = 0

    /** How much of the first row is below the screen while the whole clock shows. */
    val overflow get() = (clockContent - spare).coerceAtLeast(0)

    /** The height that is left above the first row, or null while either end of it is off screen. */
    private fun freeHeight(): Int? {
        val first = firstRow()
        if (first < 1 || findViewByPosition(0) == null) return null
        var free = height - paddingTop - paddingBottom
        for (i in 1..first) free -= getDecoratedMeasuredHeight(findViewByPosition(i) ?: return null)
        return free
    }

    override fun measureChildWithMargins(child: View, widthUsed: Int, heightUsed: Int) {
        val clock = firstRow() > 0 && getPosition(child) == 0
        if (clock) child.minimumHeight = clockHeight
        super.measureChildWithMargins(child, widthUsed, heightUsed)
        if (clock) clockContent = child.paddingTop + child.paddingBottom +
            (child as ViewGroup).run { (0 until childCount).map(::getChildAt).filter { it.visibility != View.GONE }.sumOf { it.measuredHeight } }
    }

    override fun onLayoutChildren(recycler: RecyclerView.Recycler, state: RecyclerView.State) {
        super.onLayoutChildren(recycler, state)
        val first = firstRow()
        if (first < 1 || findViewByPosition(0) == null) return
        if (freeHeight() == null && clockHeight > 0) { // the old height pushed the row off screen
            clockHeight = 0
            super.onLayoutChildren(recycler, state)
        }
        spare = freeHeight() ?: return
        val free = spare.coerceAtLeast(0)
        if (free == clockHeight) return
        clockHeight = free
        // In the same pass, so the rows are never drawn in the wrong place.
        if (overflow == 0 && (focusedChild?.let(::getPosition) ?: 0) <= first) scrollToPositionWithOffset(0, 0)
        super.onLayoutChildren(recycler, state)
    }

    override fun onScrollStateChanged(state: Int) {
        super.onScrollStateChanged(state)
        // The first row can change its height while the clock is scrolled away.
        if (state == RecyclerView.SCROLL_STATE_IDLE && freeHeight().let { it != null && it.coerceAtLeast(0) != clockHeight }) requestLayout()
    }

    /** [rect] is the focused card inside its row [child]: the title above the cards comes into view with it when both fit. */
    override fun requestChildRectangleOnScreen(parent: RecyclerView, child: View, rect: Rect, immediate: Boolean, focusedChildVisible: Boolean): Boolean {
        val withTitle = if (rect.bottom <= height - paddingTop - paddingBottom) Rect(rect).apply { top = 0 } else rect
        return super.requestChildRectangleOnScreen(parent, child, withTitle, immediate, focusedChildVisible)
    }
}
