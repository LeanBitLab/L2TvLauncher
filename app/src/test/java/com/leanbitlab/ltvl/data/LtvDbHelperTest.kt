package com.leanbitlab.ltvl.data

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
    fun layoutRoundTripsAndSorts() {
        db.replaceLayout(layout)
        assertEquals(listOf(category), db.categories())
        assertEquals(listOf("b", "a"), db.appsIn(category).map { it.packageName })
        assertEquals(listOf("a", "b"), db.lastUsed(10).map { it.packageName })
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
    fun badLayoutLeavesTheOldOne() {
        db.replaceLayout(layout)
        val broken = layout.copy(categoryApps = listOf(CategoryApp(1, "missing", 0)))
        assertThrows(SQLiteConstraintException::class.java) { db.replaceLayout(broken) }
        assertEquals(3, db.readLayout().categoryApps.size)
    }

    @Test
    fun usageAccumulatesAcrossDaysAndReboot() {
        db.recordUsage(20261231, 100, 10)
        db.recordUsage(20261231, 150, 15)
        db.recordUsage(20270101, 40, 4) // new day, counters reset by a reboot
        val rows = db.readableDatabase.rawQuery(
            "SELECT rx_bytes, tx_bytes FROM daily_data_usage ORDER BY day_key", null,
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) } }
        assertEquals(listOf(50L to 5L, 40L to 4L), rows)
    }

    @Test
    fun usageSurvivesAWrongClock() {
        db.recordUsage(20261231, 100, 10)
        db.recordUsage(20261223, 150, 15) // the clock was a week ahead and is corrected
        db.recordUsage(20261223, 170, 17)
        val rx = db.readableDatabase.rawQuery("SELECT rx_bytes FROM daily_data_usage WHERE day_key = 20261223", null)
            .use { c -> c.moveToFirst(); c.getLong(0) }
        assertEquals(70L, rx)
    }
}
