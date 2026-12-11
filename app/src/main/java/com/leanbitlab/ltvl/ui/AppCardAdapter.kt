package com.leanbitlab.ltvl.ui

import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.databinding.ItemCardBinding
import com.leanbitlab.ltvl.media.CardImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class CardViewHolder(val binding: ItemCardBinding) : RecyclerView.ViewHolder(binding.root) {
    var job: Job? = null
}

/** Cards of one category. [width] and [height] are the image size in pixels. */
class AppCardAdapter(private val host: HomeHost) : RecyclerView.Adapter<CardViewHolder>() {
    private var apps: List<AppEntry> = emptyList()
    lateinit var category: Category
        private set
    private var width = 0
    private var height = 0

    init {
        setHasStableIds(true)
    }

    fun submit(category: Category, apps: List<AppEntry>, width: Int, height: Int) {
        this.category = category
        this.apps = apps
        this.width = width
        this.height = height
        notifyDataSetChanged()
    }

    fun positionOf(packageName: String) = apps.indexOfFirst { it.packageName == packageName }

    override fun getItemCount() = apps.size

    override fun getItemId(position: Int) = apps[position].packageName.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        CardViewHolder(ItemCardBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: CardViewHolder, position: Int) {
        val app = apps[position]
        val b = holder.binding
        b.frame.layoutParams = b.frame.layoutParams.also { it.width = width; it.height = height }
        b.name.layoutParams = b.name.layoutParams.also { it.width = width }
        b.name.text = app.displayName
        b.name.visibility = if (host.style.showNames) View.VISIBLE else View.GONE
        b.root.contentDescription = app.displayName
        decorate(b.frame, b.ring, host.style)
        val style = host.style
        b.root.setOnFocusChangeListener { v, focused -> lift(v, focused, style) }
        b.root.setOnClickListener { host.open(app) }
        b.root.setOnLongClickListener { host.showActions(app, category); true }

        holder.job?.cancel()
        val cached = host.icons.cached(app)
        show(b.image, cached)
        if (cached == null) {
            holder.job = host.scope.launch { show(b.image, host.loadIcon(app)) }
        }
    }

    override fun onViewRecycled(holder: CardViewHolder) {
        holder.job?.cancel()
        reset(holder.binding.root)
    }

    private fun show(view: ImageView, image: CardImage?) {
        val padding = if (image?.isBanner == false) height / 8 else 0
        view.setPadding(padding, padding, padding, padding)
        view.scaleType = if (image?.isBanner == true) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        view.setImageBitmap(image?.bitmap)
    }
}

internal fun decorate(frame: View, overlay: View, style: CardStyle) {
    val density = frame.resources.displayMetrics.density
    fun shape(color: Int, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        cornerRadius = style.cornerDp * density
        setColor(color)
        if (stroke > 0) setStroke((stroke * density).toInt(), strokeColor)
    }
    frame.background = shape(Color.parseColor("#CC1E1E1E"))
    frame.clipToOutline = true
    // Accent outside, white inside: visible on any accent, including white.
    val ring = LayerDrawable(
        arrayOf(shape(Color.TRANSPARENT, 4, style.accent), shape(Color.TRANSPARENT, 1, Color.WHITE))
    )
    val inset = (3 * density).toInt()
    ring.setLayerInset(1, inset, inset, inset, inset)
    overlay.background =
        StateListDrawable().apply { if (!style.hideRing) addState(intArrayOf(android.R.attr.state_focused), ring) }
}

internal fun lift(view: View, focused: Boolean, style: CardStyle) {
    val scale = if (focused) 1.08f else 1f
    view.animate().scaleX(scale).scaleY(scale).setDuration(if (style.animateFocus) 120 else 0).start()
    val ring = view.findViewById<View>(R.id.ring) ?: return
    (ring.getTag(R.id.ring) as? ValueAnimator)?.cancel()
    ring.alpha = 1f
    if (focused && style.pulse && !style.hideRing) {
        // The ring breathes between 40% and full opacity while the card has focus.
        ring.setTag(R.id.ring, ValueAnimator.ofFloat(1f, 0.4f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { ring.alpha = it.animatedValue as Float }
            start()
        })
    }
}

/** For a recycled card: stop its animations and restore its size. */
internal fun reset(view: View) {
    view.animate().cancel()
    view.scaleX = 1f
    view.scaleY = 1f
    view.findViewById<View>(R.id.ring)?.let { ring ->
        (ring.getTag(R.id.ring) as? ValueAnimator)?.cancel()
        ring.alpha = 1f
    }
}
