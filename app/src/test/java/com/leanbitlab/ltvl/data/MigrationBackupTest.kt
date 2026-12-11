package com.leanbitlab.ltvl.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MigrationBackupTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val db = LtvDbHelper(context)
    private val prefs = context.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE)

    private fun seedLegacy() {
        context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE).edit()
            .putString("flutter.accent_color", "FF0000")
            .putLong("flutter.last_seen_build", 8119)
            .putString(
                "flutter.blocked_notification_packages",
                "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu![\"a.b\"]",
            )
            .commit()
        val dir = File(context.applicationInfo.dataDir, "app_flutter").apply { mkdirs() }
        File(dir, "wallpaper").writeText("img")
        SQLiteDatabase.openOrCreateDatabase(File(dir, "db.sqlite"), null).use {
            it.execSQL("CREATE TABLE apps(package_name TEXT PRIMARY KEY, name TEXT, version TEXT, hidden INTEGER, last_launched_at INTEGER)")
            it.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY, name TEXT, sort INTEGER, type INTEGER, row_height INTEGER, columns_count INTEGER, \"order\" INTEGER)")
            it.execSQL("CREATE TABLE apps_categories(category_id INTEGER, app_package_name TEXT, \"order\" INTEGER)")
            it.execSQL("CREATE TABLE launcher_spacers(id INTEGER PRIMARY KEY, height INTEGER, \"order\" INTEGER)")
            it.execSQL("INSERT INTO apps VALUES('a.b', 'App', '1.0', 1, 100)")
            it.execSQL("INSERT INTO categories VALUES(1, 'Favorites', 2, 1, 120, 5, 0)")
            it.execSQL("INSERT INTO apps_categories VALUES(1, 'a.b', 0), (1, 'gone', 1)")
            it.execSQL("INSERT INTO launcher_spacers VALUES(1, 20, 1)")
        }
    }

    @Test
    fun migratesOnceThenRoundTripsBackup() {
        seedLegacy()
        assertTrue(FlutterMigrator(context, db).migrate())

        val layout = db.readLayout()
        assertEquals(100_000L, layout.apps.single().lastLaunched)
        assertEquals(CategoryKind.FAVORITES, layout.categories.single().kind)
        assertEquals(SortMode.RECENCY, layout.categories.single().sortMode)
        assertEquals(1, layout.categoryApps.size)
        assertEquals(1, layout.spacers.single().position)
        assertEquals("FF0000", prefs.getString("accent_color", null))
        assertEquals(8119L, prefs.getLong("last_seen_build", 0))
        assertEquals(setOf("a.b"), prefs.getStringSet("blocked_notification_packages", null))
        assertEquals("img", File(context.filesDir, "wallpaper").readText())

        val backup = ByteArrayOutputStream().also { BackupManager(context, db).export(it) }.toByteArray()
        db.replaceLayout(LayoutData(emptyList(), emptyList(), emptyList(), emptyList()))
        assertTrue(FlutterMigrator(context, db).migrate()) // flag set: no second import
        assertTrue(db.readLayout().apps.isEmpty())
        prefs.edit().remove("accent_color").commit()

        BackupManager(context, db).import(backup.inputStream())
        assertEquals(layout, db.readLayout())
        assertEquals("FF0000", prefs.getString("accent_color", null))
    }

    @Test
    fun badBackupLeavesDataUntouched() {
        seedLegacy()
        FlutterMigrator(context, db).migrate()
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
