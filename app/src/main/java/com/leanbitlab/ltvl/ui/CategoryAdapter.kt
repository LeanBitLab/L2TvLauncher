package com.leanbitlab.ltvl.ui

import android.view.animation.DecelerateInterpolator
import android.graphics.Rect
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Space
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.HomeRow
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.databinding.RowCategoryBinding
import com.leanbitlab.ltvl.databinding.RowClockBinding

private const val VIEW_APPS = 0
private const val VIEW_GAP = 1
private const val VIEW_WATCH = 2
private const val VIEW_CLOCK = 3
// -2 is the row with all apps, category -1.
private const val CLOCK_ROW_ID = -3L
const val WATCH_ROW_ID = -4L

class AppsViewHolder(val binding: RowCategoryBinding, val adapter: AppCardAdapter) :
    RecyclerView.ViewHolder(binding.root)

class WatchViewHolder(val binding: RowCategoryBinding, val adapter: WatchCardAdapter) :
    RecyclerView.ViewHolder(binding.root)

private class ClockViewHolder(val binding: RowClockBinding) : RecyclerView.ViewHolder(binding.root)

class CategoryAdapter(private val host: HomeHost) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private val cardPool = RecyclerView.RecycledViewPool()
    var rows: List<HomeRow> = emptyList()
        private set

    init {
        setHasStableIds(true)
    }

    /** The first row with cards when the big clock is above it, else -1. */
    fun firstRowBelowClock() = if (rows.firstOrNull() == HomeRow.Clock) rows.indexOfFirst { it is HomeRow.Apps || it is HomeRow.Watch } else -1

    fun submit(rows: List<HomeRow>) {
        this.rows = rows
        notifyDataSetChanged()
    }

    override fun getItemCount() = rows.size

    override fun getItemViewType(position: Int) = when (rows[position]) {
        is HomeRow.Apps -> VIEW_APPS
        is HomeRow.Gap -> VIEW_GAP
        is HomeRow.Watch -> VIEW_WATCH
        HomeRow.Clock -> VIEW_CLOCK
    }

    override fun getItemId(position: Int) = when (val row = rows[position]) {
        is HomeRow.Apps -> row.category.id * 2
        is HomeRow.Gap -> row.spacer.id * 2 + 1
        is HomeRow.Watch -> WATCH_ROW_ID
        HomeRow.Clock -> CLOCK_ROW_ID
    }

    /** The first row that has a card to focus, else -1. */
    fun firstCardRow() = rows.indexOfFirst { it is HomeRow.Watch || it is HomeRow.Apps && it.apps.isNotEmpty() }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        if (viewType == VIEW_GAP) {
            return object : RecyclerView.ViewHolder(Space(parent.context)) {}
        }
        if (viewType == VIEW_CLOCK) return ClockViewHolder(RowClockBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        val binding = RowCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.cards.itemAnimator = null
        binding.cards.isFocusable = false
        if (viewType == VIEW_WATCH) {
            val adapter = WatchCardAdapter(host)
            binding.cards.layoutManager = RowLayoutManager(parent.context)
            binding.cards.adapter = adapter
            return WatchViewHolder(binding, adapter)
        }
        val adapter = AppCardAdapter(host)
        binding.cards.setRecycledViewPool(cardPool)
        binding.cards.adapter = adapter
        return AppsViewHolder(binding, adapter)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val density = holder.itemView.resources.displayMetrics.density
        when (val row = rows[position]) {
            is HomeRow.Gap -> holder.itemView.layoutParams =
                RecyclerView.LayoutParams(1, (row.spacer.heightDp * density).toInt())
            is HomeRow.Apps -> bind(holder as AppsViewHolder, row, density)
            HomeRow.Clock -> with((holder as ClockViewHolder).binding) {
                val (time, date) = host.clock
                bigTime.text = time
                bigTime.visibility = if (time.isEmpty()) View.GONE else View.VISIBLE
                bigDate.text = date
                bigDate.visibility = if (date.isEmpty()) View.GONE else View.VISIBLE
            }
            is HomeRow.Watch -> {
                holder as WatchViewHolder
                holder.binding.title.setText(R.string.continue_watching)
                holder.binding.title.visibility = if (host.style.showTitles) View.VISIBLE else View.GONE
                val height = (host.watchCardHeight * density).toInt()
                holder.adapter.submit(row.programs, height * 16 / 9, height)
            }
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) = dropPictures(holder.itemView)

    private fun bind(holder: AppsViewHolder, row: HomeRow.Apps, density: Float) {
        val category = row.category
        holder.binding.title.text = if (host.style.showCount) "${category.name} (${row.apps.size})" else category.name
        holder.binding.title.visibility = if (host.style.showTitles) View.VISIBLE else View.GONE
        val grid = category.layoutMode == LayoutMode.GRID
        val columns = category.gridColumns
        val width: Int
        val height: Int
        val manager = holder.binding.cards.layoutManager
        if (grid) {
            // Screen minus list padding (40dp each side), then minus card padding (6dp each side).
            val screen = holder.itemView.resources.displayMetrics.widthPixels
            width = ((screen - 80 * density) / columns - 12 * density).toInt()
            height = width * 9 / 16
            if ((manager as? GridLayoutManager)?.spanCount != columns) {
                holder.binding.cards.layoutManager = GridLayoutManager(holder.itemView.context, columns)
            }
        } else {
            height = (category.rowHeightDp.coerceIn(60, 200) * density * 0.82f).toInt()
            width = height * 16 / 9
            if (manager == null || manager is GridLayoutManager) {
                holder.binding.cards.layoutManager =
                    RowLayoutManager(holder.itemView.context)
            }
        }
        val reused = !holder.adapter.shows(category.id)
        holder.adapter.submit(category, row.apps, width, height)
        if (reused) holder.binding.cards.scrollToPosition(0) // not where the previous category was
    }
}

/** A single row. It scrolls the focused card to the middle, so that the next ones show. */
internal class RowLayoutManager(context: Context) : LinearLayoutManager(context, HORIZONTAL, false) {
    override fun requestChildRectangleOnScreen(parent: RecyclerView, child: View, rect: Rect, immediate: Boolean, focusedChildVisible: Boolean): Boolean {
        val distance = (child.left + child.right - width) / 2
        if (!parent.canScrollHorizontally(distance)) return false
        if (immediate) parent.scrollBy(distance, 0) else parent.smoothScrollBy(distance, 0, DecelerateInterpolator(), 150)
        return true
    }
}

/** Lets go of the pictures that the cards inside [view] show. Binding the rows again brings them back. */
internal fun dropPictures(view: View) {
    if (view.id == R.id.image) (view as ImageView).setImageDrawable(null)
    else if (view is ViewGroup) for (i in 0 until view.childCount) dropPictures(view.getChildAt(i))
}
