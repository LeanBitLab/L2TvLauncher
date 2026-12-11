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
    "modern" to 8, "premium" to 16, "glow" to 12, "squircle" to 24, "classic" to 8, "minimal" to 4, "capsule" to 48,
)

data class CardStyle(val accent: Int, val cornerDp: Int, val showNames: Boolean, val showTitles: Boolean,
    val pulse: Boolean, val animateFocus: Boolean, val hideRing: Boolean)

fun cardStyle(prefs: PrefsStore) = CardStyle(
    accent = runCatching { Color.parseColor("#" + prefs.accentColor) }.getOrDefault(Color.WHITE),
    cornerDp = THEMES[prefs.theme] ?: 8,
    showNames = prefs.showAppNames,
    showTitles = prefs.showCategoryTitles,
    pulse = prefs.highlightAnimation,
    animateFocus = prefs.selectorAnimation,
    hideRing = prefs.hideHighlightOutline,
)

interface HomeHost {
    val style: CardStyle
    val icons: IconLoader
    val scope: CoroutineScope
    suspend fun loadIcon(app: AppEntry): CardImage?
    fun open(app: AppEntry)
    fun showActions(app: AppEntry, category: Category)
    val showProgress: Boolean
    val showPercentage: Boolean
    val watchCardHeight: Int
    val showDescription: Boolean
    suspend fun loadPoster(program: WatchProgram, width: Int, height: Int): Bitmap?
    fun open(program: WatchProgram)
    fun showActions(program: WatchProgram)
}
