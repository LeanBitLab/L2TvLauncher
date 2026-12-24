package com.leanbitlab.ltvl.data

import android.content.Context
import android.content.pm.PackageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
class BackupRestoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val db = LtvDbHelper(context)
    private val prefs = context.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE)

    private fun seed() {
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = "a.b" })
        prefs.edit().putString("accent_color", "FF0000").putLong("last_seen_build", 8119)
            .putStringSet("blocked_notification_packages", setOf("a.b")).commit()
        db.replaceLayout(
            LayoutData(
                apps = listOf(AppEntry("a.b", "App", 1, false, true, 100_000)),
                categories = listOf(Category(1, "Favorites", CategoryKind.FAVORITES, LayoutMode.GRID, SortMode.RECENCY, 5, 120, 0)),
                categoryApps = listOf(CategoryApp(1, "a.b", 0)),
                spacers = listOf(Spacer(1, 20, 1)),
            ),
        )
    }

    @Test
    fun ownBackupRoundTripsLayoutAndSettings() {
        seed()
        val layout = db.readLayout()
        val backup = ByteArrayOutputStream().also { BackupManager(context, db).export(it) }.toByteArray()
        db.replaceLayout(LayoutData(emptyList(), emptyList(), emptyList(), emptyList()))
        prefs.edit().clear().commit()

        BackupManager(context, db).import(backup.inputStream())
        assertEquals(layout, db.readLayout())
        assertEquals("FF0000", prefs.getString("accent_color", null))
        assertEquals(false, prefs.contains("last_seen_build")) // describes the other installation
        assertEquals(setOf("a.b"), prefs.getStringSet("blocked_notification_packages", null))
    }

    @Test
    fun duplicateAndDanglingRowsInABackupDoNotBlockRestore() {
        val json = """{"version":1,"settings":{},
            "apps":[{"packageName":"a.b","name":"App","version":"1.0","hidden":false,"lastLaunchedAt":null},
                    {"packageName":"a.b","name":"App","version":"1.0","hidden":false,"lastLaunchedAt":null}],
            "categories":[{"id":1,"name":"Mine","sort":0,"type":0,"rowHeight":100,"columnsCount":5,"order":0}],
            "appsCategories":[{"categoryId":1,"appPackageName":"a.b","order":0},{"categoryId":1,"appPackageName":"a.b","order":1}],
            "spacers":[]}"""
        BackupManager(context, db).import(json.byteInputStream())
        assertEquals(1, db.readLayout().apps.size)
        assertEquals(1, db.readLayout().categoryApps.size)
    }

    @Test
    fun badBackupLeavesDataUntouched() {
        seed()
        val before = db.readLayout()
        val empty = "\"apps\":[],\"categories\":[],\"appsCategories\":[],\"spacers\":[]"
        listOf(
            "not json",
            "{\"version\":2,\"settings\":{},$empty}",
            "{\"version\":1,\"settings\":{\"accent_color\":5},$empty}",
            "{\"version\":1,\"settings\":{},\"apps\":[]}",
        ).forEach { bad ->
            assertThrows(Exception::class.java) { BackupManager(context, db).import(bad.byteInputStream()) }
        }
        assertEquals(before, db.readLayout())
    }
}
