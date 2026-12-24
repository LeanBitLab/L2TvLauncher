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

data class CardStyle(val accent: Int, val cornerDp: Int, val focusScale: Float, val showNames: Boolean, val showTitles: Boolean,
    val showCount: Boolean, val pulse: Boolean, val animateFocus: Boolean, val hideRing: Boolean, val iconAlpha: Float = 1f)

fun cardStyle(prefs: PrefsStore) = CardStyle(
    accent = runCatching { Color.parseColor("#" + prefs.accentColor) }.getOrDefault(Color.WHITE),
    cornerDp = THEMES[prefs.theme] ?: 8,
    focusScale = FOCUS_SCALE[prefs.theme] ?: 1.1f,
    showNames = prefs.showAppNames,
    showTitles = prefs.showCategoryTitles,
    showCount = prefs.showCategoryCount,
    pulse = prefs.highlightAnimation,
    animateFocus = prefs.selectorAnimation,
    hideRing = prefs.hideHighlightOutline,
    iconAlpha = prefs.iconOpacity / 100f,
)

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
