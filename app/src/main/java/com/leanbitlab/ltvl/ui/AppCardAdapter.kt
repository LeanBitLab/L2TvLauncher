package com.leanbitlab.ltvl.ui

import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.databinding.ItemCardBinding
import com.leanbitlab.ltvl.media.CardImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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

    fun shows(categoryId: Long) = ::category.isInitialized && category.id == categoryId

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
        b.image.alpha = host.style.iconAlpha
        val style = host.style
        b.root.setOnFocusChangeListener { v, focused -> lift(v, focused, style) }
        b.root.setOnKeyListener { v, code, e -> stepFocus(v, code, e) }
        b.root.setOnClickListener { host.open(app) }
        b.root.setOnLongClickListener { host.showActions(app, category); true }

        holder.job?.cancel()
        val cached = host.icons.cached(app)
        show(b, app, cached)
        if (cached == null) {
            holder.job = host.scope.launch { show(b, app, host.loadIcon(app)) }
        }
    }

    override fun onViewRecycled(holder: CardViewHolder) {
        holder.job?.cancel()
        reset(holder.binding.root)
    }

    private fun show(b: ItemCardBinding, app: AppEntry, image: CardImage?) {
        val view = b.image
        // Many plain icons are dark discs, which vanish on the dark card. Until the picture is here, go by the kind of app.
        val isBanner = image?.isBanner ?: !app.isSideloaded
        (b.frame.background as GradientDrawable).setColor(if (isBanner) CARD_COLOR else ICON_CARD_COLOR)
        val padding = if (image?.isBanner == false) height / 8 else 0
        view.setPadding(padding, padding, padding, padding)
        view.scaleType = if (image?.isBanner == true) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        view.setImageBitmap(image?.bitmap)
    }
}

private const val CARD_COLOR = 0xCC1E1E1E.toInt()
private const val ICON_CARD_COLOR = 0xCC505358.toInt()

/** The focused look of settings rows and status bar buttons: filled with the accent colour, with a white border. */
internal fun focusedBox(accent: Int, density: Float, cornerDp: Int = 8) = GradientDrawable().apply {
    cornerRadius = cornerDp * density
    // Half-strength accent keeps white text readable on light accents.
    setColor(Color.rgb(Color.red(accent) / 2, Color.green(accent) / 2, Color.blue(accent) / 2))
    setStroke((2 * density).roundToInt(), Color.WHITE)
}

internal fun decorate(frame: View, overlay: View, style: CardStyle) {
    val density = frame.resources.displayMetrics.density
    fun shape(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0) = GradientDrawable().apply {
        cornerRadius = radius
        setColor(color)
        if (stroke > 0) setStroke(stroke, strokeColor)
    }
    val corner = style.cornerDp * density
    frame.background = shape(CARD_COLOR, corner)
    frame.clipToOutline = true
    // Two lines, concentric with the card. A radius counts for the middle of a line, so the edge line has its middle on the
    // card edge and the card cuts off the outer half: with the line inside, the picture showed outside its rounder corners.
    val inset = (style.ring.edge * density).roundToInt() // rounded down, the lines look thin on a TV with 213 dpi
    val inner = (style.ring.inner * density).roundToInt()
    val ring = LayerDrawable(
        arrayOf(
            shape(Color.TRANSPARENT, corner, 2 * inset, style.ring.edgeColor),
            shape(Color.TRANSPARENT, (corner - inset - inner / 2f).coerceAtLeast(0f), inner, style.ring.innerColor),
        )
    )
    ring.setLayerInset(0, -inset, -inset, -inset, -inset)
    ring.setLayerInset(1, inset, inset, inset, inset)
    overlay.background =
        StateListDrawable().apply { if (!style.hideRing) addState(intArrayOf(android.R.attr.state_focused), ring) }
}

/**
 * Arrow keys step through the row or grid by adapter position. The default focus search picks the
 * geometrically nearest card, which skips cards or jumps rows (the "maze"). Returns false at the
 * ends so the default search can leave the list (Up and Down only).
 */
internal fun stepFocus(card: View, keyCode: Int, event: android.view.KeyEvent): Boolean {
    val horizontal = keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT || keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
    val vertical = keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP || keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN
    if (!horizontal && !vertical) return false
    val list = card.parent as? RecyclerView ?: return false
    val manager = list.layoutManager
    val position = list.getChildAdapterPosition(card)
    val count = list.adapter?.itemCount ?: 0
    if (position < 0) return false
    val rtl = list.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val endKey = if (rtl) android.view.KeyEvent.KEYCODE_DPAD_LEFT else android.view.KeyEvent.KEYCODE_DPAD_RIGHT
    val forward = keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN || keyCode == endKey
    val delta = if (forward) 1 else -1
    val target = when {
        horizontal -> position + delta
        manager is androidx.recyclerview.widget.GridLayoutManager -> {
            val next = position + delta * manager.spanCount
            // A short last row: Down lands on its last card instead of leaving the grid.
            if (forward && next >= count && position / manager.spanCount < (count - 1) / manager.spanCount) count - 1 else next
        }
        else -> return false
    }
    if (target !in 0 until count) return horizontal // a row end keeps focus; vertical leaves the list
    if (event.action == android.view.KeyEvent.ACTION_DOWN) {
        val holder = list.findViewHolderForAdapterPosition(target)
        if (holder != null) holder.itemView.requestFocus() else {
            list.scrollToPosition(target)
            list.post { list.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
        }
    }
    return true
}

/**
 * The picture of a card, without the padding and the name. It is on the whole card, so that the shadow stays under the name.
 * From the layout parameters: the outline is asked for before the picture has its place.
 */
private class CardOutline(private val corner: Float) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        val size = view.findViewById<View>(R.id.frame)?.layoutParams ?: return
        val left = view.paddingLeft
        val top = view.paddingTop
        outline.setRoundRect(left, top, left + size.width, top + size.height, minOf(corner, size.width / 2f, size.height / 2f))
    }
}

/** A focused card grows a little past its size and comes back, as in the Flutter app. */
private val BOUNCE: TimeInterpolator = OvershootInterpolator(1.7f)
private val SETTLE: TimeInterpolator = AccelerateDecelerateInterpolator()

internal fun lift(view: View, focused: Boolean, style: CardStyle) {
    val scale = if (focused) style.focusScale else 1f
    view.animate().scaleX(scale).scaleY(scale)
        .setDuration(if (!style.animateFocus) 0 else if (focused) 200 else 120)
        .setInterpolator(if (focused) BOUNCE else SETTLE).start()
    val density = view.resources.displayMetrics.density
    if (focused) {
        view.outlineProvider = CardOutline(style.cornerDp * density)
        if (Build.VERSION.SDK_INT >= 28) {
            view.outlineSpotShadowColor = style.shadowColor
            view.outlineAmbientShadowColor = style.shadowColor
        }
    }
    // Casts the shadow. Also, later cards draw over earlier ones: without this the enlarged card's right edge is cut off by its neighbour.
    view.translationZ = if (focused) style.shadowDp * density else 0f
    val ring = view.findViewById<View>(R.id.ring) ?: return
    (ring.getTag(R.id.ring) as? ValueAnimator)?.cancel()
    ring.alpha = 1f
    if (focused && style.pulse && !style.hideRing) {
        // The ring breathes between 40% and full opacity, then stays: an endless animation redraws the idle screen on every frame.
        ring.setTag(R.id.ring, ValueAnimator.ofFloat(1f, 0.4f).apply {
            duration = 700
            repeatMode = ValueAnimator.REVERSE
            repeatCount = 7 // four breaths, 5.6 seconds, ending at full opacity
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
    view.translationZ = 0f
    view.findViewById<View>(R.id.ring)?.let { ring ->
        (ring.getTag(R.id.ring) as? ValueAnimator)?.cancel()
        ring.alpha = 1f
    }
}
