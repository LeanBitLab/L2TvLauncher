package com.leanbitlab.ltvl.ui

import android.graphics.Bitmap
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.data.WatchProgram
import com.leanbitlab.ltvl.databinding.ItemCardBinding
import kotlinx.coroutines.launch

class WatchCardAdapter(private val host: HomeHost) : RecyclerView.Adapter<CardViewHolder>() {
    private var programs: List<WatchProgram> = emptyList()
    private var width = 0
    private var height = 0
    private var twoLines = false

    init {
        setHasStableIds(true)
    }

    fun submit(programs: List<WatchProgram>, width: Int, height: Int) {
        this.programs = programs
        this.width = width
        this.height = height
        twoLines = programs.any { details(it).isNotEmpty() } // for all, so that the cards are equally tall
        notifyDataSetChanged()
    }

    private fun details(program: WatchProgram) = listOfNotNull(
        "${(program.progress * 100).toInt()}%".takeIf { host.showPercentage && program.progress > 0 },
        program.description.replace('\n', ' ').takeIf { host.showDescription && it.isNotBlank() },
    ).joinToString(" • ")

    fun positionOf(id: String) = programs.indexOfFirst { it.id.toString() == id }

    override fun getItemCount() = programs.size

    override fun getItemId(position: Int) = programs[position].id

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        CardViewHolder(ItemCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: CardViewHolder, position: Int) {
        val program = programs[position]
        val b = holder.binding
        b.frame.layoutParams = b.frame.layoutParams.also { it.width = width; it.height = height }
        b.name.layoutParams = b.name.layoutParams.also { it.width = width }
        host.style.cardPadding(width, b.root.resources.displayMetrics.density).let { b.root.setPadding(it, it, it, it) }
        val details = details(program)
        val title = program.title.replace('\n', ' ')
        b.name.isSingleLine = !twoLines // before setLines, which it resets
        b.name.setLines(if (twoLines) 2 else 1)
        // The title is cut to one line, or it would take the place of the details.
        b.name.text = if (details.isEmpty()) title else
            "${TextUtils.ellipsize(title, b.name.paint, width.toFloat(), TextUtils.TruncateAt.END)}\n$details"
        b.root.contentDescription = if (details.isEmpty()) title else "$title, $details"
        decorate(b, host.style)
        // Inside the focus ring, and clear of the clipped corners of very round cards.
        val inset = (maxOf(8f, host.style.cornerDp * 0.4f) * b.root.resources.displayMetrics.density).toInt()
        val track = (width - 2 * inset).coerceAtLeast(1)
        val watched = (track * program.progress).toInt().coerceIn(1, track)
        for ((bar, size) in listOf(b.track to track, b.progress to watched)) {
            bar.visibility = if (host.showProgress && program.progress > 0) View.VISIBLE else View.GONE
            bar.layoutParams = (bar.layoutParams as ViewGroup.MarginLayoutParams).also { it.width = size; it.marginStart = inset }
        }
        b.progress.setBackgroundColor(host.style.accent)
        val style = host.style
        b.root.setOnFocusChangeListener { v, focused -> lift(v, focused, style) }
        b.root.setOnKeyListener { v, code, e -> stepFocus(v, code, e) }
        b.root.setOnClickListener { press(b.frame); host.open(program) }
        b.root.setOnLongClickListener { host.showActions(program); true }

        holder.job?.cancel()
        val ready = host.cachedPoster(program, width, height)
        show(b.image, ready) // at once, so that a redraw does not blink
        if (ready == null) holder.job = host.scope.launch { show(b.image, host.loadPoster(program, width, height)) }
    }

    override fun onViewRecycled(holder: CardViewHolder) {
        holder.job?.cancel()
        reset(holder.binding.root)
    }

    private fun show(view: ImageView, poster: Bitmap?) {
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.setImageBitmap(poster)
    }
}
