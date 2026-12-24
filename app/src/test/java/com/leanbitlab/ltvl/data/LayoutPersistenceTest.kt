package com.leanbitlab.ltvl.data

import android.content.Context
import android.content.pm.PackageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream

/** Customised layouts must survive a restart, new apps and a backup round trip (issues 46, 95, 111, 125, 143, 146). */
@RunWith(RobolectricTestRunner::class)
class LayoutPersistenceTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun app(name: String, sideloaded: Boolean = false) =
        AppEntry(name, name.uppercase(), 1, sideloaded, false, 0)

    /** Lists in the order the database returns them. */
    private fun LayoutData.sorted() = copy(
        apps = apps.sortedBy { it.displayName.lowercase() },
        categories = categories.sortedBy { it.position },
        categoryApps = categoryApps.sortedWith(compareBy({ it.categoryId }, { it.position })),
        spacers = spacers.sortedBy { it.position },
    )

    private fun customised(): LayoutData {
        val base = LayoutData(listOf(app("a"), app("b"), app("c"), app("d")), emptyList(), emptyList(), emptyList())
            .withDefaultCategories()
        val tv = base.categories.first { it.name == "TV Apps" }
        return base
            .updateCategory(tv.copy(columnsCount = 3, rowHeightDp = 200, sortMode = SortMode.MANUAL, layoutMode = LayoutMode.ROW))
            .addCategory("Mine").addSpacer(40)
            .moveApp(tv.id, "d", -1).moveCategory(tv.id, 1)
    }

    @Test
    fun customisedLayoutSurvivesRestart() {
        val saved = customised()
        LtvDbHelper(context).use { it.replaceLayout(saved) }
        val reopened = LtvDbHelper(context) // a new process opens the same file
        assertEquals(saved.sorted(), reopened.readLayout())
        val tv = reopened.readLayout().categories.first { it.name == "TV Apps" }
        assertEquals(3, tv.columnsCount)
        assertEquals(200, tv.rowHeightDp)
        // Positive control: the check can tell a lost size from a kept one.
        assertFalse(saved == saved.updateCategory(tv.copy(columnsCount = 6)))
    }

    @Test
    fun newAppsKeepTheManualOrder() {
        val db = LtvDbHelper(context)
        db.replaceLayout(customised())
        val before = db.readLayout()
        val tv = before.categories.first { it.name == "TV Apps" }
        val order = before.appsIn(tv).map { it.packageName }
        val added = before.copy(apps = before.apps + app("e") + app("f"))
        db.replaceLayout(added.placeNewApps(listOf("e", "f")))
        val after = LtvDbHelper(context).readLayout()
        assertEquals(order + listOf("e", "f"), after.appsIn(after.categories.first { it.name == "TV Apps" }).map { it.packageName })
        // Positive control: a reorder would show here.
        assertEquals(listOf("a", "b", "d", "c"), order)
    }

    @Test
    fun backupRoundTripKeepsSizesAndOrder() {
        val db = LtvDbHelper(context)
        val saved = customised()
        saved.apps.forEach { shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = it.packageName }) }
        db.replaceLayout(saved)
        val out = ByteArrayOutputStream().also { BackupManager(context, db).export(it) }.toByteArray()
        db.replaceLayout(LayoutData(emptyList(), emptyList(), emptyList(), emptyList()))
        BackupManager(context, db).import(out.inputStream())
        assertEquals(saved.sorted(), db.readLayout())
    }

    @Test
    fun flutterBackupImports() {
        val json = """{"version":1,"settings":{"accent_color":"FF0000","status_bar_clock_size":18},
            "apps":[{"packageName":"a","name":"A","version":"1.2.3","hidden":false,"lastLaunchedAt":null},
                    {"packageName":"b","name":"B","version":"7","hidden":true,"lastLaunchedAt":1700000000000}],
            "categories":[{"id":3,"name":"Games","sort":0,"type":0,"rowHeight":150,"columnsCount":4,"order":0}],
            "appsCategories":[{"categoryId":3,"appPackageName":"a","order":1},{"categoryId":3,"appPackageName":"gone","order":2}],
            "spacers":[{"id":1,"height":30,"order":1}]}"""
        val db = LtvDbHelper(context)
        BackupManager(context, db).import(json.byteInputStream())
        val layout = db.readLayout()
        assertEquals(150, layout.categories.single().rowHeightDp)
        assertEquals(1, layout.categoryApps.size)
        assertEquals(1700000000000L, layout.apps.first { it.packageName == "b" }.lastLaunched)
    }
}
