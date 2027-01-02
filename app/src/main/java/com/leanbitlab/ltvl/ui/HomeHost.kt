package com.leanbitlab.ltvl.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.data.WatchProgram
import com.leanbitlab.ltvl.media.CardImage
import com.leanbitlab.ltvl.media.IconLoader
import kotlinx.coroutines.CoroutineScope
import kotlin.math.ceil

/** Corner radius per theme name stored by the Flutter app. */
val THEMES = linkedMapOf(
    "modern" to 8, "premium" to 16, "glow" to 12, "squircle" to 24, "classic" to 0, "capsule" to 48,
)

/** How far a focused card grows, per theme, as in the Flutter app (other themes: 1.1). */
private val FOCUS_SCALE = mapOf("premium" to 1.15f, "classic" to 1f, "glow" to 1.12f, "squircle" to 1.12f)

/** The shadow behind a focused card in dp (other themes: 16). */
private val FOCUS_SHADOW = mapOf("classic" to 8, "premium" to 24, "glow" to 24)

/** The outline of a focused card in dp. The gap keeps it apart from the picture, which may have the same colour. */
data class Ring(val width: Int, val gap: Int, val color: Int)

private fun ringOf(theme: String, accent: Int) = when (theme) {
    "premium" -> Ring(3, 3, Color.WHITE)
    "glow", "classic" -> Ring(4, 2, accent)
    else -> Ring(3, 3, accent)
}

data class CardStyle(val accent: Int, val cornerDp: Int, val focusScale: Float, val showNames: Boolean, val showTitles: Boolean,
    val showCount: Boolean, val pulse: Boolean, val animateFocus: Boolean, val hideRing: Boolean, val iconAlpha: Float = 1f,
    val shadowDp: Int, val shadowColor: Int, val ring: Ring) {
    /** Status bar boxes follow the cards. They are half as high, so more than 12 would turn them into circles. */
    val boxCornerDp get() = cornerDp.coerceAtMost(12)

    /** The padding around a picture [width] px wide. Two of them hold what a focused card grows by, so that it never covers the next one. */
    fun cardPadding(width: Int, density: Float): Int {
        val grown = width * (focusScale - 1) / 2 + CARD_PADDING * density * focusScale // the outline is as wide as the smallest padding
        return ceil(maxOf(CARD_PADDING * density, grown / 2)).toInt()
    }
}

/** The smallest padding of a card in dp, as in item_card.xml. */
internal const val CARD_PADDING = 6

fun cardStyle(prefs: PrefsStore) = CardStyle(
    accent = accentOf(prefs),
    cornerDp = THEMES[prefs.theme] ?: 8,
    focusScale = FOCUS_SCALE[prefs.theme] ?: 1.1f,
    showNames = prefs.showAppNames,
    showTitles = prefs.showCategoryTitles,
    showCount = prefs.showCategoryCount,
    pulse = prefs.highlightAnimation,
    animateFocus = prefs.selectorAnimation,
    hideRing = prefs.hideHighlightOutline,
    iconAlpha = prefs.iconOpacity / 100f,
    shadowDp = FOCUS_SHADOW[prefs.theme] ?: 16,
    shadowColor = if (prefs.hideFocusShadow) Color.TRANSPARENT else if (prefs.theme == "glow") accentOf(prefs) else Color.BLACK,
    ring = ringOf(prefs.theme, accentOf(prefs)),
)

private fun accentOf(prefs: PrefsStore) = runCatching { Color.parseColor("#" + prefs.accentColor) }.getOrDefault(Color.WHITE)

/** The categories of a fresh install keep their English names in the layout, where new apps and backups look for them. */
fun Category.shownName(context: Context): String = when (name) {
    "TV Apps" -> context.getString(R.string.tv_apps)
    "Non-TV Apps" -> context.getString(R.string.non_tv_apps)
    "Favorites" -> context.getString(R.string.favorites)
    else -> name
}

interface HomeHost {
    val style: CardStyle
    val icons: IconLoader
    val scope: CoroutineScope
    suspend fun loadIcon(app: AppEntry): CardImage?
    fun open(app: AppEntry)
    fun showActions(app: AppEntry, category: Category)

    /** The category and package of the app that is being moved. */
    val moving: Pair<Long, String>?

    /** Set while [moving] moves the whole category: the turns (as in [movesFrom]) in which it can go. */
    val categoryMoves: List<Float>?

    /** The formatted time and date, empty when turned off. */
    val clock: Pair<String, String>
    val showProgress: Boolean
    val showPercentage: Boolean
    val watchCardHeight: Int
    val showDescription: Boolean
    fun cachedPoster(program: WatchProgram, width: Int, height: Int): Bitmap?
    suspend fun loadPoster(program: WatchProgram, width: Int, height: Int): Bitmap?
    fun open(program: WatchProgram)
    fun showActions(program: WatchProgram)
}
