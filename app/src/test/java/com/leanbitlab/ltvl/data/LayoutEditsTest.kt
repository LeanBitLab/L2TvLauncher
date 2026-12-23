package com.leanbitlab.ltvl.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
