package com.leanbitlab.ltvl.data

import java.text.Collator
import java.util.Collections
import kotlin.math.abs

/** One home screen entry. Categories and spacers share one position sequence. */
sealed interface HomeRow {
    data class Apps(val category: Category, val apps: List<AppEntry>) : HomeRow
    data class Gap(val spacer: Spacer) : HomeRow
    data class Watch(val programs: List<WatchProgram>) : HomeRow

    /** The big clock above the rows when the apps are at the bottom. */
    data object Clock : HomeRow
}

private const val LAST_USED_LIMIT = 10

/** By name as a reader expects it: "É" beside "E", not after "Z". */
fun List<AppEntry>.byName(): List<AppEntry> = sortedWith(compareBy(Collator.getInstance()) { it.displayName })

fun LayoutData.appsIn(category: Category): List<AppEntry> {
    val byName = apps.associateBy { it.packageName }
    if (category.kind == CategoryKind.LAST_USED) {
        return apps.filter { !it.isHidden && it.lastLaunched > 0 }
            .sortedByDescending { it.lastLaunched }.take(LAST_USED_LIMIT)
    }
    val members = categoryApps.filter { it.categoryId == category.id }.sortedBy { it.position }
        .mapNotNull { byName[it.packageName] }.filter { !it.isHidden }
    return when (category.sortMode) {
        SortMode.MANUAL -> members
        SortMode.ALPHABETICAL -> members.byName()
        SortMode.RECENCY -> members.sortedByDescending { it.lastLaunched }
    }
}

/** Visible apps in no category. "Last used" does not count: apps drop out of it. */
fun LayoutData.looseApps(): List<AppEntry> {
    val real = categories.filter { it.kind != CategoryKind.LAST_USED }.mapTo(HashSet()) { it.id }
    val placed = categoryApps.filter { it.categoryId in real }.mapTo(HashSet()) { it.packageName }
    return apps.filter { !it.isHidden && it.packageName !in placed }
}

/** Categories and spacers in display order. Empty categories are left out. */
fun LayoutData.homeRows(): List<HomeRow> = ordered().mapNotNull { row ->
    if (row is HomeRow.Apps) row.copy(apps = appsIn(row.category)).takeIf { it.apps.isNotEmpty() } else row
}

private fun LayoutData.ordered(): List<HomeRow> =
    (categories.map { HomeRow.Apps(it, emptyList()) } + spacers.map { HomeRow.Gap(it) }).sortedBy {
        when (it) {
            is HomeRow.Apps -> it.category.position
            is HomeRow.Gap -> it.spacer.position
            HomeRow.Clock, is HomeRow.Watch -> 0 // never stored: added when drawing
        }
    }

private fun LayoutData.nextCategoryId() = (categories.maxOfOrNull { it.id } ?: 0) + 1

private fun LayoutData.nextPosition() =
    (categories.map { it.position } + spacers.map { it.position }).maxOrNull()?.plus(1) ?: 0

fun LayoutData.addCategory(name: String, layoutMode: LayoutMode = LayoutMode.ROW): LayoutData {
    val favorites = name == "Favorites" && categories.none { it.kind == CategoryKind.FAVORITES }
    val kind = if (favorites) CategoryKind.FAVORITES else CategoryKind.CUSTOM
    val category =
        Category(nextCategoryId(), name, kind, layoutMode, SortMode.MANUAL, 6, 93, nextPosition()) // 93: as large as the cards of a 6 column grid on a TV
    return copy(categories = categories + category)
}

fun LayoutData.updateCategory(category: Category) =
    copy(categories = categories.map { if (it.id == category.id) category else it })

/** Apps that were only in this category move to another one: without a card they could not be reached again. */
fun LayoutData.removeCategory(id: Long): LayoutData {
    val (removed, kept) = categoryApps.partition { it.categoryId == id }
    val orphans = removed.sortedBy { it.position }.map { it.packageName } - kept.map { it.packageName }.toSet()
    return copy(categories = categories.filter { it.id != id }, categoryApps = kept).placeNewApps(orphans)
}

/** Swaps a category with its neighbour ([step] -1 up, +1 down). */
fun LayoutData.moveCategory(id: Long, step: Int) = moveRow(step) { it is HomeRow.Apps && it.category.id == id }

/**
 * Moves a category past the next row on the home screen, and so past the empty categories between them too.
 * [shown]: this layout with only the apps that have a card.
 */
fun LayoutData.moveCategoryOnHome(id: Long, step: Int, shown: LayoutData = this): LayoutData {
    fun key(row: HomeRow) = (row as? HomeRow.Apps)?.category?.id to (row as? HomeRow.Gap)?.spacer?.id
    val home = shown.homeRows().map(::key)
    val from = home.indexOf(id to null)
    val other = home.getOrNull(from + step)
    if (from < 0 || other == null) return this
    val all = ordered().map(::key)
    return (1..abs(all.indexOf(other) - all.indexOf(id to null))).fold(this) { data, _ -> data.moveCategory(id, step) }
}

fun LayoutData.moveSpacer(id: Long, step: Int) = moveRow(step) { it is HomeRow.Gap && it.spacer.id == id }

private fun LayoutData.moveRow(step: Int, match: (HomeRow) -> Boolean): LayoutData {
    val rows = ordered().toMutableList()
    val from = rows.indexOfFirst(match)
    val to = from + step
    if (from < 0 || to !in rows.indices) return this
    rows[from] = rows[to].also { rows[to] = rows[from] }
    return copy(
        categories = rows.mapIndexedNotNull { i, row -> (row as? HomeRow.Apps)?.category?.copy(position = i) },
        spacers = rows.mapIndexedNotNull { i, row -> (row as? HomeRow.Gap)?.spacer?.copy(position = i) },
    )
}

fun LayoutData.addSpacer(heightDp: Int) =
    copy(spacers = spacers + Spacer((spacers.maxOfOrNull { it.id } ?: 0) + 1, heightDp, nextPosition()))

fun LayoutData.updateSpacer(id: Long, heightDp: Int) =
    copy(spacers = spacers.map { if (it.id == id) it.copy(heightDp = heightDp) else it })

fun LayoutData.removeSpacer(id: Long) = copy(spacers = spacers.filter { it.id != id })

/** Categories and spacers in display order, for the layout editor. */
fun LayoutData.editorRows(): List<HomeRow> = ordered()

fun LayoutData.contains(categoryId: Long, packageName: String) =
    categoryApps.any { it.categoryId == categoryId && it.packageName == packageName }

fun LayoutData.toggleMember(categoryId: Long, packageName: String): LayoutData {
    if (contains(categoryId, packageName)) {
        return copy(categoryApps = categoryApps.filterNot {
            it.categoryId == categoryId && it.packageName == packageName
        })
    }
    val position = categoryApps.filter { it.categoryId == categoryId }.maxOfOrNull { it.position }?.plus(1) ?: 0
    return copy(categoryApps = categoryApps + CategoryApp(categoryId, packageName, position))
}

fun LayoutData.toggleFavorite(packageName: String): LayoutData {
    val favorites = categories.filter { it.kind == CategoryKind.FAVORITES }
    // A restored layout can have more than one: Unfavorite clears them all.
    val holding = favorites.filter { contains(it.id, packageName) }
    if (holding.isNotEmpty()) return holding.fold(this) { data, category -> data.toggleMember(category.id, packageName) }
    favorites.firstOrNull()?.let { return toggleMember(it.id, packageName) }
    val named = categories.find { it.kind == CategoryKind.CUSTOM && it.name == "Favorites" }
        ?: return addCategory("Favorites").let { it.toggleMember(it.categories.last().id, packageName) }
    val adopted = updateCategory(named.copy(kind = CategoryKind.FAVORITES)) // renamed to Favorites by the user
    return if (contains(named.id, packageName)) adopted else adopted.toggleMember(named.id, packageName)
}

/**
 * Swaps an app with the one [step] places away among the visible apps of a manually sorted category. In a grid a whole
 * row is one step: above a short last row it stops at the last app. [skip]: apps without a card.
 */
fun LayoutData.moveApp(categoryId: Long, packageName: String, step: Int, skip: Set<String> = emptySet()): LayoutData {
    val category = categories.find { it.id == categoryId } ?: return this
    if (category.sortMode != SortMode.MANUAL || category.kind == CategoryKind.LAST_USED) return this
    val visible = appsIn(category).map { it.packageName }.filterNot { it in skip }
    val from = visible.indexOf(packageName)
    if (from < 0) return this
    val last = visible.lastIndex
    val to = if (step > 0 && last / step > from / step) minOf(from + step, last) else from + step
    val other = visible.getOrNull(to) ?: return this
    val order = categoryApps.filter { it.categoryId == categoryId }.sortedBy { it.position }.map { it.packageName }.toMutableList()
    Collections.swap(order, order.indexOf(packageName), order.indexOf(other))
    // Numbered again, as moveRow does: positions in a restored backup can be equal.
    return copy(categoryApps = categoryApps.map { if (it.categoryId == categoryId) it.copy(position = order.indexOf(it.packageName)) else it })
}

fun LayoutData.updateApp(packageName: String, change: (AppEntry) -> AppEntry) =
    copy(apps = apps.map { if (it.packageName == packageName) change(it) else it })

/** The categories a fresh install starts with, as in the Flutter app. */
fun LayoutData.withDefaultCategories(): LayoutData {
    val empty = addCategory("TV Apps", LayoutMode.GRID).addCategory("Non-TV Apps").addCategory("Favorites")
    return empty.placeNewApps(apps.map { it.packageName })
}

/** Adds apps, in the given order, to "TV Apps" or "Non-TV Apps", else the first custom category. */
fun LayoutData.placeNewApps(packageNames: Collection<String>): LayoutData {
    var result = this
    val byPackage = apps.associateBy { it.packageName }
    packageNames.mapNotNull(byPackage::get).forEach { app ->
        val wanted = if (app.isSideloaded) "Non-TV Apps" else "TV Apps"
        val target = result.categories.find { it.name.equals(wanted, ignoreCase = true) }
            ?: result.categories.find { it.kind == CategoryKind.CUSTOM }
            ?: return@forEach
        if (!result.contains(target.id, app.packageName)) {
            result = result.toggleMember(target.id, app.packageName)
        }
    }
    return result
}
