package com.leanbitlab.ltvl.data

/** One home screen entry. Categories and spacers share one position sequence. */
sealed interface HomeRow {
    data class Apps(val category: Category, val apps: List<AppEntry>) : HomeRow
    data class Gap(val spacer: Spacer) : HomeRow
    data class Watch(val programs: List<WatchProgram>) : HomeRow

    /** The big clock above the rows when the apps are at the bottom. */
    data object Clock : HomeRow
}

private const val LAST_USED_LIMIT = 10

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
        SortMode.ALPHABETICAL -> members.sortedBy { it.displayName.lowercase() }
        SortMode.RECENCY -> members.sortedByDescending { it.lastLaunched }
    }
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
    val kind = if (name == "Favorites") CategoryKind.FAVORITES else CategoryKind.CUSTOM
    val category =
        Category(nextCategoryId(), name, kind, layoutMode, SortMode.MANUAL, 6, 93, nextPosition()) // 93: as large as the cards of a 6 column grid on a TV
    return copy(categories = categories + category)
}

fun LayoutData.updateCategory(category: Category) =
    copy(categories = categories.map { if (it.id == category.id) category else it })

/** Apps that were only in this category move to another one: without a card they could not be reached again. */
fun LayoutData.removeCategory(id: Long): LayoutData {
    val (removed, kept) = categoryApps.partition { it.categoryId == id }
    val orphans = removed.map { it.packageName } - kept.map { it.packageName }.toSet()
    return copy(categories = categories.filter { it.id != id }, categoryApps = kept).placeNewApps(orphans)
}

/** Swaps a category with its neighbour ([step] -1 up, +1 down). */
fun LayoutData.moveCategory(id: Long, step: Int) = moveRow(step) { it is HomeRow.Apps && it.category.id == id }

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
    val existing = categories.find { it.kind == CategoryKind.FAVORITES }
    val base = if (existing == null) addCategory("Favorites") else this
    return base.toggleMember(base.categories.first { it.kind == CategoryKind.FAVORITES }.id, packageName)
}

/** Moves an app among the visible apps of a manually sorted category. [skip]: apps without a card. */
fun LayoutData.moveApp(categoryId: Long, packageName: String, step: Int, skip: Set<String> = emptySet()): LayoutData {
    val category = categories.find { it.id == categoryId } ?: return this
    if (category.sortMode != SortMode.MANUAL || category.kind == CategoryKind.LAST_USED) return this
    val visible = appsIn(category).map { it.packageName }.filterNot { it in skip }
    val from = visible.indexOf(packageName)
    val other = visible.getOrNull(from + step) ?: return this
    if (from < 0) return this
    val positions = categoryApps.filter { it.categoryId == categoryId }
        .associate { it.packageName to it.position }
    return copy(categoryApps = categoryApps.map {
        when {
            it.categoryId != categoryId -> it
            it.packageName == packageName -> it.copy(position = positions.getValue(other))
            it.packageName == other -> it.copy(position = positions.getValue(packageName))
            else -> it
        }
    })
}

fun LayoutData.updateApp(packageName: String, change: (AppEntry) -> AppEntry) =
    copy(apps = apps.map { if (it.packageName == packageName) change(it) else it })

/** The categories a fresh install starts with, as in the Flutter app. */
fun LayoutData.withDefaultCategories(): LayoutData {
    val empty = addCategory("TV Apps", LayoutMode.GRID).addCategory("Non-TV Apps").addCategory("Favorites")
    return empty.placeNewApps(apps.map { it.packageName })
}

/** Adds newly installed apps to "TV Apps" or "Non-TV Apps", else the first custom category. */
fun LayoutData.placeNewApps(packageNames: Collection<String>): LayoutData {
    var result = this
    apps.filter { it.packageName in packageNames }.forEach { app ->
        val wanted = if (app.isSideloaded) "Non-TV Apps" else "TV Apps"
        val target = result.categories.find { it.name == wanted }
            ?: result.categories.find { it.kind == CategoryKind.CUSTOM }
            ?: return@forEach
        if (!result.contains(target.id, app.packageName)) {
            result = result.toggleMember(target.id, app.packageName)
        }
    }
    return result
}
