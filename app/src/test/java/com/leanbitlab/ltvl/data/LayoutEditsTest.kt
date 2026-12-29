package com.leanbitlab.ltvl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LayoutEditsTest {
    private fun app(name: String, sideloaded: Boolean = false, hidden: Boolean = false) =
        AppEntry(name, name, 1, sideloaded, hidden, 0)

    private val fresh = LayoutData(listOf(app("a"), app("b"), app("s", sideloaded = true)), emptyList(), emptyList(), emptyList())
        .withDefaultCategories()

    private fun LayoutData.names() = homeRows().filterIsInstance<HomeRow.Apps>()
        .map { row -> row.category.name to row.apps.map { it.packageName } }

    @Test
    fun defaultsSplitTvAndSideloadedAndHideEmptyRows() {
        assertEquals(listOf("TV Apps" to listOf("a", "b"), "Non-TV Apps" to listOf("s")), fresh.names())
    }

    @Test
    fun favoritesToggle() {
        val once = fresh.toggleFavorite("b")
        assertTrue("Favorites" to listOf("b") in once.names())
        assertEquals(fresh.names(), once.toggleFavorite("b").names())
    }

    @Test
    fun reorderSkipsHiddenAppsAndStopsAtEdges() {
        val tv = fresh.categories.first { it.name == "TV Apps" }
        val three = fresh.copy(apps = fresh.apps + app("h", hidden = true) + app("c"))
            .toggleMember(tv.id, "h").toggleMember(tv.id, "c")
        assertEquals(listOf("a", "c", "b"), three.moveApp(tv.id, "c", -1).appsIn(tv).map { it.packageName })
        assertEquals(three, three.moveApp(tv.id, "a", -1))
    }

    @Test
    fun inAGridAnAppMovesByAWholeRow() {
        val tv = fresh.categories.first { it.name == "TV Apps" }
        val five = listOf("c", "d", "e").fold(fresh) { data, name -> data.copy(apps = data.apps + app(name)).toggleMember(tv.id, name) }
        fun after(name: String, step: Int) = five.moveApp(tv.id, name, step).appsIn(tv).joinToString("") { it.packageName }
        // Three columns: a b c / d e
        assertEquals("dbcae", after("a", 3))
        assertEquals("aecdb", after("e", -3))
        assertEquals("abedc", after("c", 3)) // nothing below: the last app of the short row
        assertEquals("abcde", after("b", -3))
        assertEquals("abcde", after("d", 3)) // already in the last row
        assertEquals("abcde", after("e", 3))
    }

    @Test
    fun onTheHomeScreenACategoryJumpsOverEmptyOnes() {
        val tv = fresh.category("TV Apps").id
        val other = fresh.category("Non-TV Apps").id
        // Two empty categories in between, one of them only because its app has no card.
        val data = fresh.addCategory("Empty").addCategory("Off").let { it.toggleMember(it.category("Off").id, "x") }.copy(apps = fresh.apps + app("x"))
            .let { d -> d.copy(categories = d.categories.map { it.copy(position = listOf("TV Apps", "Empty", "Off", "Non-TV Apps", "Favorites").indexOf(it.name)) }) }
        val shown = data.copy(apps = fresh.apps)
        fun LayoutData.onScreen() = copy(apps = fresh.apps).names().map { it.first }
        assertEquals(listOf("TV Apps", "Non-TV Apps"), data.onScreen())
        assertEquals(data.onScreen(), data.moveCategory(tv, 1).onScreen()) // one plain step shows nothing
        assertEquals(listOf("Non-TV Apps", "TV Apps"), data.moveCategoryOnHome(tv, 1, shown).onScreen())
        assertEquals(listOf("Non-TV Apps", "TV Apps"), data.moveCategoryOnHome(other, -1, shown).onScreen())
        assertEquals(data, data.moveCategoryOnHome(tv, -1, shown)) // the edges
        assertEquals(data, data.moveCategoryOnHome(other, 1, shown))
        assertEquals(data, data.moveCategoryOnHome(99, 1, shown))
        val spaced = fresh.copy(spacers = listOf(Spacer(1, 40, 9)))
        assertTrue(spaced.moveCategoryOnHome(other, 1).homeRows()[1] is HomeRow.Gap)
    }

    @Test
    fun movingACategoryKeepsSpacers() {
        val spaced = fresh.copy(spacers = listOf(Spacer(1, 40, 3)))
        val favorites = spaced.categories.first { it.name == "Favorites" }
        val moved = spaced.moveCategory(favorites.id, 1)
        assertEquals(2, moved.spacers.single().position)
        assertEquals(3, moved.categories.first { it.id == favorites.id }.position)
    }

    @Test
    fun spacersShareTheOrderWithCategories() {
        val added = fresh.addSpacer(30).addSpacer(50)
        assertEquals(listOf(30, 50), added.spacers.map { it.heightDp })
        val moved = added.moveSpacer(1, -1) // swaps with Favorites, the row above it
        val kinds = moved.editorRows().map { if (it is HomeRow.Gap) "gap" else "apps" }
        assertEquals(listOf("apps", "apps", "gap", "apps", "gap"), kinds)
        assertEquals(40, moved.updateSpacer(2, 40).spacers.first { it.id == 2L }.heightDp)
        assertEquals(listOf(2L), moved.removeSpacer(1).spacers.map { it.id })
    }

    @Test
    fun deletingACategoryKeepsItsAppsReachable() {
        val tv = fresh.categories.first { it.name == "TV Apps" }
        val left = fresh.toggleFavorite("a").removeCategory(tv.id).names().toMap()
        assertEquals(listOf("s", "b"), left["Non-TV Apps"]) // "a" is still in Favorites, "b" was nowhere else
        assertEquals(listOf("a"), left["Favorites"])
    }

    @Test
    fun movingSkipsAppsWithoutACard() {
        val three = LayoutData(listOf(app("a"), app("b"), app("c")), emptyList(), emptyList(), emptyList()).withDefaultCategories()
        val tv = three.categories.first { it.name == "TV Apps" }
        assertEquals(listOf("c", "b", "a"), three.moveApp(tv.id, "a", 1, skip = setOf("b")).appsIn(tv).map { it.packageName })
    }

    @Test
    fun defaultRowCardsMatchTheGridCardsOnATv() {
        val categories = LayoutData(listOf(app("a")), emptyList(), emptyList(), emptyList()).withDefaultCategories().categories
        val gridWidth = (960 - 80) / categories.first { it.layoutMode == LayoutMode.GRID }.columnsCount.toDouble() - 12
        for (row in categories.filter { it.layoutMode == LayoutMode.ROW }) assertEquals(gridWidth, row.rowHeightDp * 0.82 * 16 / 9, 1.0)
    }

    private fun LayoutData.category(name: String) = categories.first { it.name == name }
    private fun LayoutData.packagesIn(name: String) = appsIn(category(name)).map { it.packageName }

    @Test
    fun accentedNamesSortWithTheirLetter() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            val apps = listOf("Zed", "Émile", "eric").map { AppEntry(it, it, 1, false, false, 0) }
            val data = LayoutData(apps, emptyList(), emptyList(), emptyList()).withDefaultCategories()
            val sorted = data.category("TV Apps").copy(sortMode = SortMode.ALPHABETICAL)
            assertEquals(listOf("Émile", "eric", "Zed"), data.appsIn(sorted).map { it.packageName })
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun appsWithoutACategoryAreLoose() {
        assertEquals(emptyList<AppEntry>(), fresh.looseApps())
        val onlyFavorites = fresh.toggleFavorite("a").let { it.removeCategory(it.category("TV Apps").id) }
            .let { it.removeCategory(it.category("Non-TV Apps").id) }
        assertEquals(listOf("b", "s"), onlyFavorites.looseApps().map { it.packageName }.sorted())
        val unchecked = fresh.toggleMember(fresh.category("TV Apps").id, "b")
        assertEquals(listOf("b"), unchecked.looseApps().map { it.packageName })
        assertEquals(emptyList<AppEntry>(), unchecked.updateApp("b") { it.copy(isHidden = true) }.looseApps())
        // Last used is no place of its own: apps drop out of it.
        val used = unchecked.copy(categories = unchecked.categories + unchecked.category("TV Apps").copy(id = 9, kind = CategoryKind.LAST_USED))
            .toggleMember(9, "b")
        assertEquals(listOf("b"), used.looseApps().map { it.packageName })
        assertEquals(emptyList<AppEntry>(), unchecked.placeNewApps(listOf("b")).looseApps())
    }

    @Test
    fun unfavoriteRemovesTheAppFromEveryFavoritesCategory() {
        val two = fresh.copy(categories = fresh.categories + fresh.category("Favorites").copy(id = 9, position = 9)).toggleMember(9, "a")
        val left = two.toggleFavorite("a")
        assertTrue(left.categories.filter { it.kind == CategoryKind.FAVORITES }.none { left.contains(it.id, "a") })
    }

    @Test
    fun onlyOneCategoryIsTheFavorites() {
        val added = fresh.addCategory("Favorites")
        assertEquals(1, added.categories.count { it.kind == CategoryKind.FAVORITES })
        val renamed = fresh.removeCategory(fresh.category("Favorites").id).addCategory("Kids")
            .let { it.updateCategory(it.category("Kids").copy(name = "Favorites")) }.toggleFavorite("a")
        assertEquals(1, renamed.categories.count { it.name == "Favorites" })
        assertEquals(listOf("a"), renamed.packagesIn("Favorites"))
    }

    @Test
    fun deletingACategoryKeepsTheOrderOfItsApps() {
        val tv = fresh.category("TV Apps").id
        assertEquals(listOf("s", "b", "a"), fresh.moveApp(tv, "b", -1).removeCategory(tv).packagesIn("Non-TV Apps"))
    }

    @Test
    fun movingWorksWhenPositionsAreEqual() {
        val tied = fresh.copy(categoryApps = fresh.categoryApps.map { it.copy(position = 0) })
        assertEquals(listOf("b", "a"), tied.moveApp(tied.category("TV Apps").id, "a", 1).packagesIn("TV Apps"))
    }

    @Test
    fun newAppsFindARenamedCategoryInAnyCase() {
        val renamed = fresh.updateCategory(fresh.category("Non-TV Apps").copy(name = "non-tv apps")).let { it.copy(apps = it.apps + app("n", sideloaded = true)) }
        assertEquals(listOf("s", "n"), renamed.placeNewApps(listOf("n")).packagesIn("non-tv apps"))
    }
}
