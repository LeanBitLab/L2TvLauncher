package com.leanbitlab.ltvl.data

enum class CategoryKind { FAVORITES, LAST_USED, WATCH_NEXT, CUSTOM }
enum class LayoutMode { ROW, GRID }
enum class SortMode { MANUAL, ALPHABETICAL, RECENCY }

data class AppEntry(
    val packageName: String,
    val displayName: String,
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
)

data class CategoryApp(val categoryId: Long, val packageName: String, val position: Int)

data class Spacer(val id: Long, val heightDp: Int, val position: Int)

/** Everything the user arranged: used by migration and backup. */
data class LayoutData(
    val apps: List<AppEntry>,
    val categories: List<Category>,
    val categoryApps: List<CategoryApp>,
    val spacers: List<Spacer>,
)
