package com.leanbitlab.ltvl.data

enum class CategoryKind { FAVORITES, LAST_USED, WATCH_NEXT, CUSTOM }
enum class LayoutMode { ROW, GRID }
enum class SortMode { MANUAL, ALPHABETICAL, RECENCY }

/** [AppEntry.versionCode] of a restored app that this TV has never had: its place is kept until it is installed. */
const val AWAITING_INSTALL = -1L

data class AppEntry(
    val packageName: String,
    val displayName: String,
    /** Changes with every installed build; more than the plain version code, and never negative. */
    val versionCode: Long,
    val isSideloaded: Boolean,
    val isHidden: Boolean,
    val lastLaunched: Long,
)

data class Category(
    val id: Long,
    val name: String,
    val kind: CategoryKind,
    val layoutMode: LayoutMode,
    val sortMode: SortMode,
    val columnsCount: Int,
    val rowHeightDp: Int,
    val position: Int,
) {
    /** A restored backup can hold any number. */
    val gridColumns get() = columnsCount.coerceIn(2, 10)
}

data class CategoryApp(val categoryId: Long, val packageName: String, val position: Int)

data class Spacer(val id: Long, val heightDp: Int, val position: Int)

/** Everything the user arranged: used by backup. */
data class LayoutData(
    val apps: List<AppEntry>,
    val categories: List<Category>,
    val categoryApps: List<CategoryApp>,
    val spacers: List<Spacer>,
)
