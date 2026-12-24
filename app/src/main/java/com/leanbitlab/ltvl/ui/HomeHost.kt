package com.leanbitlab.ltvl.ui

import android.graphics.Bitmap
import android.graphics.Color
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.data.WatchProgram
import com.leanbitlab.ltvl.media.CardImage
import com.leanbitlab.ltvl.media.IconLoader
import kotlinx.coroutines.CoroutineScope

/** Corner radius per theme name stored by the Flutter app. */
val THEMES = linkedMapOf(
    "modern" to 8, "premium" to 16, "glow" to 12, "squircle" to 24, "classic" to 0, "minimal" to 4, "capsule" to 48,
)

/** How far a focused card grows, per theme, as in the Flutter app (other themes: 1.1). */
private val FOCUS_SCALE = mapOf("premium" to 1.15f, "classic" to 1f, "minimal" to 1.05f, "glow" to 1.12f, "squircle" to 1.12f)

/** The shadow behind a focused card in dp (other themes: 16). */
private val FOCUS_SHADOW = mapOf("minimal" to 6, "classic" to 8, "premium" to 24, "glow" to 24)

/** The outline of a focused card: a line on its edge and one inside it, so that one of them stands out on any picture. Widths in dp. */
data class Ring(val edge: Int, val edgeColor: Int, val inner: Int, val innerColor: Int)

private fun ringOf(theme: String, accent: Int) = when (theme) {
    "premium" -> Ring(3, Color.WHITE, 1, 0x99000000.toInt())
    "glow" -> Ring(4, accent, 0, 0)
    "classic" -> Ring(4, accent, 2, Color.WHITE) // it does not grow
    "minimal" -> Ring(2, accent, 1, Color.WHITE)
    else -> Ring(3, accent, 2, Color.WHITE)
}

data class CardStyle(val accent: Int, val cornerDp: Int, val focusScale: Float, val showNames: Boolean, val showTitles: Boolean,
    val showCount: Boolean, val pulse: Boolean, val animateFocus: Boolean, val hideRing: Boolean, val iconAlpha: Float = 1f,
    val shadowDp: Int, val shadowColor: Int, val ring: Ring) {
    /** Status bar boxes follow the cards. They are half as high, so more than 12 would turn them into circles. */
    val boxCornerDp get() = cornerDp.coerceAtMost(12)
}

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
    shadowColor = if (prefs.theme == "glow") accentOf(prefs) else Color.BLACK,
    ring = ringOf(prefs.theme, accentOf(prefs)),
)

private fun accentOf(prefs: PrefsStore) = runCatching { Color.parseColor("#" + prefs.accentColor) }.getOrDefault(Color.WHITE)

interface HomeHost {
    val style: CardStyle
    val icons: IconLoader
    val scope: CoroutineScope
    suspend fun loadIcon(app: AppEntry): CardImage?
    fun open(app: AppEntry)
    fun showActions(app: AppEntry, category: Category)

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
