package com.leanbitlab.ltvl.data

import android.database.sqlite.SQLiteFullException
import android.database.sqlite.SQLiteConstraintException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LtvDbHelperTest {
    private val db = LtvDbHelper(RuntimeEnvironment.getApplication())

    @After
    fun close() = db.close()

    private fun app(name: String, launched: Long = 0, hidden: Boolean = false) =
        AppEntry(name, name, 1, false, hidden, launched)

    private val category =
        Category(1, "Favorites", CategoryKind.FAVORITES, LayoutMode.ROW, SortMode.MANUAL, 6, 110, 0)

    private val layout = LayoutData(
        apps = listOf(app("a", launched = 9), app("b", launched = 5), app("h", hidden = true)),
        categories = listOf(category),
        categoryApps = listOf(CategoryApp(1, "b", 0), CategoryApp(1, "a", 1), CategoryApp(1, "h", 2)),
        spacers = listOf(Spacer(1, 40, 1)),
    )

    @Test
    fun layoutRoundTrips() {
        db.replaceLayout(layout)
        assertEquals(listOf(category), db.categories())
        assertEquals(layout.spacers, db.readLayout().spacers)
    }

    @Test
    fun deletingAnAppRemovesItsLinks() {
        db.replaceLayout(layout)
        db.deleteApps(listOf("a"))
        assertEquals(listOf("b", "h"), db.readLayout().categoryApps.map { it.packageName })
    }

    @Test
    fun upsertKeepsHiddenAndLaunchTime() {
        db.replaceLayout(layout)
        db.upsertApps(listOf(app("h").copy(versionCode = 2)))
        val h = db.apps().single { it.packageName == "h" }
        assertEquals(app("h", hidden = true).copy(versionCode = 2), h)
        assertEquals(3, db.readLayout().categoryApps.size)
    }

    @Test
    fun aFullDiskIsReportedAsSuchAndLosesNothing() {
        db.replaceLayout(layout)
        db.limitTo(1)
        val large = layout.copy(categories = listOf(category.copy(name = "x".repeat(500_000))))
        assertThrows(SQLiteFullException::class.java) { db.replaceLayout(large) }
        assertEquals(listOf(category), db.categories())
        db.limitTo(1L shl 30)
        db.replaceLayout(large) // space was freed
        assertEquals(500_000, db.readLayout().categories.single().name.length)
    }

    @Test
    fun badLayoutLeavesTheOldOne() {
        db.replaceLayout(layout)
        val broken = layout.copy(categoryApps = listOf(CategoryApp(1, "missing", 0)))
        assertThrows(SQLiteConstraintException::class.java) { db.replaceLayout(broken) }
        assertEquals(3, db.readLayout().categoryApps.size)
    }

    @Test
    fun aLaunchChangesOnlyThatApp() {
        db.replaceLayout(layout)
        db.setLaunched("b", 99)
        db.setLaunched("gone", 99) // uninstalled a moment ago
        assertEquals(layout.copy(apps = layout.apps.map { if (it.packageName == "b") it.copy(lastLaunched = 99) else it }), db.readLayout())
    }

    @Test
    fun anUnknownKindOfCategoryIsACustomOne() {
        db.replaceLayout(layout)
        db.writableDatabase.execSQL("UPDATE categories SET kind = 'LAST_USED', name = 'Recent'") // 1.0.0 took it from an edited backup
        assertEquals(listOf(category.copy(name = "Recent", kind = CategoryKind.CUSTOM)), db.categories())
    }
}

/** The database can grow to [bytes] at most: with less than it has now, the disk is as good as full. */
internal fun LtvDbHelper.limitTo(bytes: Long) = writableDatabase.run {
    beginTransaction() // the limit belongs to one connection, this is the one that writes
    try { setMaximumSize(bytes) } finally { endTransaction() }
}
