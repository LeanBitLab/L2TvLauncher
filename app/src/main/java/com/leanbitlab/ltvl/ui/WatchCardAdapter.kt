package com.leanbitlab.ltvl.ui

import android.graphics.Bitmap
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

    init {
        setHasStableIds(true)
    }

    fun submit(programs: List<WatchProgram>, width: Int, height: Int) {
        this.programs = programs
        this.width = width
        this.height = height
        notifyDataSetChanged()
    }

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
        b.name.text = program.title
        b.root.contentDescription = program.title
        decorate(b.frame, b.ring, host.style)
        val track = width - (16 * b.root.resources.displayMetrics.density).toInt() // inside the focus ring
        val watched = if (host.showProgress) (track * program.progress).toInt() else 0
        b.progress.visibility = if (watched > 0) View.VISIBLE else View.GONE
        b.progress.layoutParams = b.progress.layoutParams.also { it.width = watched }
        b.progress.setBackgroundColor(host.style.accent)
        b.root.setOnFocusChangeListener(::lift)
        b.root.setOnClickListener { host.open(program) }
        b.root.setOnLongClickListener { host.showActions(program); true }

        holder.job?.cancel()
        show(b.image, null)
        holder.job = host.scope.launch { show(b.image, host.loadPoster(program, width, height)) }
    }

    override fun onViewRecycled(holder: CardViewHolder) {
        holder.job?.cancel()
    }

    private fun show(view: ImageView, poster: Bitmap?) {
        view.scaleType = ImageView.ScaleType.CENTER_CROP
        view.setImageBitmap(poster)
    }
}
