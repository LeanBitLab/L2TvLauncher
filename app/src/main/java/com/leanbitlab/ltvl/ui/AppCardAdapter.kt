package com.leanbitlab.ltvl.ui

import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.CycleInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import androidx.core.graphics.ColorUtils
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.databinding.ItemCardBinding
import com.leanbitlab.ltvl.media.CardImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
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
        host.style.cardPadding(width, b.root.resources.displayMetrics.density).let { b.root.setPadding(it, it, it, it) }
        b.name.text = app.displayName
        b.name.visibility = if (host.style.showNames) View.VISIBLE else View.GONE
        b.root.contentDescription = app.displayName
        b.image.alpha = host.style.iconAlpha
        val style = host.style
        b.root.setOnFocusChangeListener { v, focused -> lift(v, focused && host.categoryMoves == null, style) }
        b.root.setOnKeyListener { v, code, e -> stepFocus(v, code, e) }
        b.root.setOnClickListener { press(b.frame); host.open(app) }
        b.root.setOnLongClickListener { host.showActions(app, category); true }
        showArrows(holder, position)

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

    /** The card that is being moved shows where it can go. With its whole category, the frame around that does ([MoveFrame]). */
    fun showArrows(holder: CardViewHolder, position: Int) {
        val moving = host.moving == category.id to apps[position].packageName
        val columns = if (category.layoutMode == LayoutMode.GRID) category.gridColumns else apps.size
        val rtl = holder.itemView.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val alone = host.categoryMoves == null
        holder.binding.ring.visibility = if (moving && !alone) View.INVISIBLE else View.VISIBLE
        holder.binding.frame.overlay.run {
            clear()
            if (moving && alone) add(MoveArrows(movesFrom(position, apps.size, columns, rtl), holder.itemView.resources.displayMetrics.density)
                .apply { setBounds(0, 0, width, height) })
        }
    }

    private fun show(b: ItemCardBinding, app: AppEntry, image: CardImage?) {
        decorate(b, host.style, image?.seeThrough == true)
        val view = b.image
        // Many plain icons are dark discs, which vanish on the dark card. Until the picture is here, go by the kind of app.
        val isBanner = image?.isBanner ?: !app.isSideloaded
        (b.frame.background as? GradientDrawable)?.color = cardColor(if (isBanner) CARD_COLOR else ICON_CARD_COLOR)
        val padding = if (image?.isBanner == false) height / 8 else 0
        view.setPadding(padding, padding, padding, padding)
        view.scaleType = if (image?.isBanner == true) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        view.setImageBitmap(image?.bitmap)
    }
}

private const val CARD_COLOR = 0xCC1E1E1E.toInt()
private const val ICON_CARD_COLOR = 0xCC505358.toInt()

/** Solid when focused: the card's own shadow, which is empty in the middle, would show through as a lighter box. */
private fun cardColor(color: Int) =
    ColorStateList(arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()), intArrayOf(color or Color.BLACK, color))

/** The focused look of settings rows and status bar buttons: filled with the accent colour, with a white border. */
internal fun focusedBox(accent: Int, density: Float, cornerDp: Int = 8) = GradientDrawable().apply {
    cornerRadius = cornerDp * density
    // A darkened accent: at half strength a light one (white is the default) is too bright for the white and grey text on it.
    fun dark(by: Int) = Color.rgb(Color.red(accent) / by, Color.green(accent) / by, Color.blue(accent) / by)
    setColor(dark(if (ColorUtils.calculateLuminance(dark(2)) > 0.1) 3 else 2))
    setStroke((2 * density).roundToInt(), Color.WHITE)
}

/** A [seeThrough] picture goes straight on the wallpaper: no card or hairline, which would draw a box around it, and a shadow of its own shape. */
internal fun decorate(b: ItemCardBinding, style: CardStyle, seeThrough: Boolean = false) {
    val density = b.root.resources.displayMetrics.density
    val corner = style.cornerDp * density
    b.frame.background = if (seeThrough) PictureShadow(b.image, style).apply { isOn = b.root.translationZ > 0f }
    else GradientDrawable().apply { cornerRadius = corner; color = cardColor(CARD_COLOR) }
    b.root.invalidateOutline() // the picture can come after the focus
    // Only the picture is cut to the round shape: the outline is outside it.
    b.image.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) =
            outline.setRoundRect(0, 0, view.width, view.height, minOf(corner, view.width / 2f, view.height / 2f))
    }
    b.image.clipToOutline = true
    val width = (style.ring.width * density).roundToInt() // rounded down, the line looks thin on a TV with 213 dpi
    val gap = (style.ring.gap * density).roundToInt()
    val line = GradientDrawable().apply {
        // The radius counts for the middle of the line. Square cards keep a square outline.
        cornerRadius = if (corner == 0f) 0f else corner + gap + width / 2f
        setStroke(width, style.ring.color)
    }
    // The view reaches past the picture by its negative margin.
    val room = -(b.ring.layoutParams as ViewGroup.MarginLayoutParams).topMargin
    val inset = (room - gap - width).coerceAtLeast(0)
    b.ring.background = StateListDrawable().apply {
        if (!style.hideRing) addState(intArrayOf(android.R.attr.state_focused), InsetDrawable(line, inset))
        // A hairline on the picture, as on the status bar buttons: a black banner has no visible shape on a black background.
        val hair = density.toInt().coerceAtLeast(1)
        if (!seeThrough) addState(intArrayOf(), InsetDrawable(GradientDrawable().apply {
            cornerRadius = (corner - hair / 2f).coerceAtLeast(0f)
            setStroke(hair, 0x33FFFFFF)
        }, room))
    }
}

/**
 * Arrow keys step through the row or grid by adapter position. The default focus search picks the
 * geometrically nearest card, which skips cards or jumps rows (the "maze"). In a grid, Right at the end
 * of a line goes on to the next line, and Left at its start to the one above. Returns false at the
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
        manager is GridLayoutManager -> {
            val next = position + delta * manager.spanCount
            // A short last row: Down lands on its last card instead of leaving the grid.
            if (forward && next >= count && position / manager.spanCount < (count - 1) / manager.spanCount) count - 1 else next
        }
        else -> return false
    }
    if (target !in 0 until count) {
        if (horizontal && event.action == android.view.KeyEvent.ACTION_DOWN) nudge(card, keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
        return horizontal // the first and last card keep focus; vertical leaves the list
    }
    if (event.action == android.view.KeyEvent.ACTION_DOWN) {
        val holder = list.findViewHolderForAdapterPosition(target)
        if (holder != null) holder.itemView.requestFocus() else {
            list.scrollToPosition(target)
            list.post { list.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
        }
    }
    return true
}

/** There is no card further on: this one moves 8dp that way and back, as in the Flutter app. */
private fun nudge(card: View, right: Boolean) {
    if (abs(card.translationX) >= 1f) return // a held key repeats faster than this ends
    val way = (if (right) 8f else -8f) * card.resources.displayMetrics.density
    // Not card.animate(): that would stop the card from growing.
    ObjectAnimator.ofFloat(card, View.TRANSLATION_X, 0f, way).setDuration(200).apply { interpolator = CycleInterpolator(0.5f) }.start()
}

/**
 * The picture of a card, without the padding and the name. It is on the whole card, so that the shadow stays under the name.
 * From the layout parameters: the outline is asked for before the picture has its place.
 */
private class CardOutline(private val corner: Float) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        val frame = view.findViewById<View>(R.id.frame) ?: return
        if (frame.background is PictureShadow) return
        val size = frame.layoutParams
        val left = view.paddingLeft
        val top = view.paddingTop
        outline.setRoundRect(left, top, left + size.width, top + size.height, minOf(corner, size.width / 2f, size.height / 2f))
    }
}

/**
 * The shadow of a see-through [picture], in the shape of what can be seen of it. Android's own has the shape of the card,
 * and its patches show through. Made when it is first drawn, at one pixel per dp: it is blurred anyway.
 */
internal class PictureShadow(private val picture: View, private val look: CardStyle) : Drawable() {
    private val dp = picture.resources.displayMetrics.density
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        color = look.shadowColor
        alpha = (alpha * 0.6f * look.iconAlpha).roundToInt() // as spotShadowAlpha
    }
    private val offset = IntArray(2)
    private var shadow: Bitmap? = null
    var isOn = false
        set(value) { field = value; invalidateSelf() }

    override fun draw(canvas: Canvas) {
        if (!isOn || paint.alpha == 0 || bounds.isEmpty) return
        val shadow = shadow ?: blur().also { shadow = it }
        canvas.save()
        canvas.scale(dp, dp)
        canvas.drawBitmap(shadow, offset[0].toFloat(), offset[1] + look.shadowDp / 4f, paint)
        canvas.restore()
    }

    private fun blur(): Bitmap {
        val sharp = Bitmap.createBitmap((bounds.width() / dp).roundToInt(), (bounds.height() / dp).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(sharp).run {
            val corner = minOf(look.cornerDp.toFloat(), sharp.width / 2f, sharp.height / 2f)
            clipPath(Path().apply { addRoundRect(RectF(0f, 0f, sharp.width.toFloat(), sharp.height.toFloat()), corner, corner, Path.Direction.CW) })
            scale(1 / dp, 1 / dp)
            picture.draw(this)
        }
        return sharp.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(look.shadowDp / 2f, BlurMaskFilter.Blur.NORMAL) }, offset)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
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
    (view.findViewById<View>(R.id.frame)?.background as? PictureShadow)?.isOn = focused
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

/** OK was pressed: the picture shrinks and dims, and is back to normal when the user returns, as in the Flutter app. */
internal fun press(frame: View) {
    frame.animate().scaleX(0.9f).scaleY(0.9f).alpha(0.5f).setStartDelay(0).setDuration(150).withEndAction {
        frame.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(500).setDuration(150).start()
    }.start()
}

/** The turns (clockwise from right, in degrees) in which a card at [position] of [count] can move. */
internal fun movesFrom(position: Int, count: Int, columns: Int, rtl: Boolean): List<Float> = listOfNotNull(
    (if (rtl) 180f else 0f).takeIf { position < count - 1 },
    (if (rtl) 0f else 180f).takeIf { position > 0 },
    90f.takeIf { position / columns < (count - 1) / columns },
    270f.takeIf { position >= columns },
)

/** A round arrow at each edge of the card that it can move across. */
internal class MoveArrows(private val turns: List<Float>, density: Float, discColor: Int = 0xCC000000.toInt(), arrowColor: Int = Color.WHITE) : Drawable() {
    private val radius = 12 * density
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = discColor }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = arrowColor
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val arrow = Path().apply {
        moveTo(-2 * density, -4 * density)
        lineTo(2 * density, 0f)
        lineTo(-2 * density, 4 * density)
    }

    override fun draw(canvas: Canvas) {
        for (turn in turns) {
            val reach = (if (turn % 180 == 0f) bounds.width() else bounds.height()) / 2f - radius * EDGE
            canvas.save()
            canvas.translate(bounds.exactCenterX(), bounds.exactCenterY())
            canvas.rotate(turn)
            canvas.translate(reach, 0f)
            canvas.drawCircle(0f, 0f, radius, disc)
            canvas.drawPath(arrow, line)
            canvas.restore()
        }
    }

    companion object {
        /** From the edge of the bounds to the middle of an arrow, in radii. */
        private const val EDGE = 1.25f

        /** The same in dp. */
        const val INSET = 12 * EDGE
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** For a recycled card: stop its animations and restore its size. */
internal fun reset(view: View) {
    view.animate().cancel()
    view.scaleX = 1f
    view.scaleY = 1f
    view.translationZ = 0f
    view.findViewById<View>(R.id.frame)?.run {
        animate().cancel()
        scaleX = 1f
        scaleY = 1f
        alpha = 1f
    }
    view.findViewById<View>(R.id.ring)?.let { ring ->
        (ring.getTag(R.id.ring) as? ValueAnimator)?.cancel()
        ring.alpha = 1f
    }
}
