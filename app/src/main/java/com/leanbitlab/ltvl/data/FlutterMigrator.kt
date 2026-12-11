package com.leanbitlab.ltvl.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectStreamClass

private const val LIST_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBhIGxpc3Qu"
private const val JSON_LIST_PREFIX = "$LIST_PREFIX!"
private const val DOUBLE_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"

/** One-time import of the Flutter app's data. Legacy files are only read. */
class FlutterMigrator(private val context: Context, private val db: LtvDbHelper) {
    private val legacyDir = File(context.applicationInfo.dataDir, "app_flutter")

    /** Call off the main thread, before default categories are created. False: retried next start. */
    fun migrate(): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(MIGRATED_FLAG, false)) return true
        return try {
            copyWallpapers()
            val editor = prefs.edit()
            context.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE).all
                .forEach { (key, value) ->
                    if (key.startsWith("flutter.") && value != null) {
                        // One unreadable setting must not block the rest.
                        runCatching { editor.putAny(key.removePrefix("flutter."), decode(value)) }
                            .onFailure { Log.w("FlutterMigrator", "Skipped setting $key", it) }
                    }
                }
            // A retry after a failure must not overwrite what was arranged in between.
            if (db.categories().isEmpty()) readLayout()?.let(db::replaceLayout)
            editor.putBoolean(MIGRATED_FLAG, true).commit()
        } catch (e: Exception) {
            Log.w("FlutterMigrator", "Migration failed", e)
            false
        }
    }

    private fun decode(value: Any): Any = when {
        value !is String -> value
        value.startsWith(JSON_LIST_PREFIX) -> JSONArray(value.removePrefix(JSON_LIST_PREFIX))
            .let { array -> List(array.length()) { array.getString(it) } }
        value.startsWith(LIST_PREFIX) -> deserializeList(value.removePrefix(LIST_PREFIX))
        value.startsWith(DOUBLE_PREFIX) -> value.removePrefix(DOUBLE_PREFIX).toDouble()
        else -> value
    }

    /** Older plugin versions stored lists with Java serialization. */
    private fun deserializeList(encoded: String): List<*> {
        val bytes = ByteArrayInputStream(Base64.decode(encoded, Base64.DEFAULT))
        val allowed = setOf("java.util.ArrayList", "java.util.Arrays\$ArrayList", "[Ljava.lang.String;", "[Ljava.lang.Object;")
        return object : ObjectInputStream(bytes) {
            override fun resolveClass(desc: ObjectStreamClass): Class<*> {
                require(desc.name in allowed) { "Unexpected class ${desc.name}" }
                return super.resolveClass(desc)
            }
        }.use { it.readObject() as List<*> }
    }

    private fun copyWallpapers() {
        for (name in listOf("wallpaper", "wallpaper_day", "wallpaper_night")) {
            val source = File(legacyDir, name)
            val target = File(context.filesDir, name)
            if (!source.isFile || target.exists()) continue
            val partial = File(context.filesDir, "$name.part")
            source.copyTo(partial, overwrite = true)
            check(partial.renameTo(target)) { "Cannot save $name" }
        }
    }

    private fun readLayout(): LayoutData? {
        val source = File(legacyDir, "db.sqlite")
        if (!source.isFile) return null
        // Work on a copy (with its WAL) so SQLite never writes to the legacy files.
        val dir = File(context.cacheDir, "flutter_migration").apply { mkdirs() }
        try {
            for (suffix in listOf("", "-wal")) {
                val file = File(source.path + suffix)
                val copy = File(dir, source.name + suffix)
                if (file.isFile) file.copyTo(copy, overwrite = true) else copy.delete()
            }
            return SQLiteDatabase.openDatabase(File(dir, source.name).path, null, SQLiteDatabase.OPEN_READWRITE)
                .use(::read)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun read(old: SQLiteDatabase): LayoutData {
        fun <T> rows(table: String, row: Cursor.() -> T): List<T> =
            old.rawQuery("SELECT * FROM $table", null).use { c -> buildList { while (c.moveToNext()) add(c.row()) } }
        fun Cursor.string(name: String) = getString(getColumnIndexOrThrow(name))
        fun Cursor.long(name: String) = getLong(getColumnIndexOrThrow(name))
        fun Cursor.int(name: String) = getInt(getColumnIndexOrThrow(name))
        // Columns and tables added by later schema versions may be missing.
        fun Cursor.optional(name: String, default: Int) =
            getColumnIndex(name).let { if (it < 0 || isNull(it)) default else getInt(it) }
        val hasSpacers = old.rawQuery("SELECT 1 FROM sqlite_master WHERE name = 'launcher_spacers'", null)
            .use { it.moveToFirst() }
        return LayoutData(
            apps = rows("apps") {
                AppEntry(
                    packageName = string("package_name"),
                    displayName = string("name"),
                    versionCode = 0,
                    isSideloaded = false,
                    isHidden = optional("hidden", 0) != 0,
                    // Drift stores DateTime as Unix seconds.
                    lastLaunched = optional("last_launched_at", 0) * 1000L,
                )
            },
            categories = rows("categories") {
                val name = string("name")
                Category(
                    id = long("id"),
                    name = name,
                    kind = kindOf(name),
                    layoutMode = LayoutMode.entries.getOrElse(optional("type", 0)) { LayoutMode.GRID },
                    sortMode = SortMode.entries.getOrElse(optional("sort", 0)) { SortMode.MANUAL },
                    columnsCount = optional("columns_count", 6),
                    rowHeightDp = optional("row_height", 110),
                    position = int("order"),
                )
            },
            categoryApps = rows("apps_categories") {
                CategoryApp(long("category_id"), string("app_package_name"), int("order"))
            },
            spacers = if (!hasSpacers) emptyList() else rows("launcher_spacers") {
                Spacer(long("id"), int("height"), int("order"))
            },
        ).withoutDanglingLinks()
    }
}
