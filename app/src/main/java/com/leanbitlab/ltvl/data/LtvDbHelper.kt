package com.leanbitlab.ltvl.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper

class LtvDbHelper(context: Context) : SQLiteOpenHelper(context, "ltv.db", null, 1) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) = Sql.CREATE.forEach(db::execSQL)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit // only version 1 exists

    fun categories(): List<Category> = readableDatabase.rawQuery(Sql.CATEGORIES, null).map {
        Category(
            id = it.getLong(0),
            name = it.getString(1),
            kind = kindOf(it.getString(2), it.getString(1)),
            layoutMode = LayoutMode.valueOf(it.getString(3)),
            sortMode = SortMode.valueOf(it.getString(4)),
            columnsCount = it.getInt(5),
            rowHeightDp = it.getInt(6),
            position = it.getInt(7),
        )
    }

    fun apps(): List<AppEntry> = readableDatabase.rawQuery(Sql.ALL_APPS, null).map(::app).byName()

    fun readLayout() = LayoutData(
        apps = apps(),
        categories = categories(),
        categoryApps = readableDatabase.rawQuery(Sql.CATEGORY_APPS, null)
            .map { CategoryApp(it.getLong(0), it.getString(1), it.getInt(2)) },
        spacers = readableDatabase.rawQuery(Sql.SPACERS, null)
            .map { Spacer(it.getLong(0), it.getInt(1), it.getInt(2)) },
    )

    /** Replaces the whole layout atomically; a bad row leaves the old layout untouched. */
    fun replaceLayout(data: LayoutData) = transaction { db ->
        listOf("category_apps", "categories", "apps", "spacers").forEach { db.delete(it, null, null) }
        data.apps.forEach { db.insertOrThrow("apps", null, values(it)) }
        data.categories.forEach {
            db.insertOrThrow("categories", null, ContentValues().apply {
                put("id", it.id)
                put("name", it.name)
                put("kind", it.kind.name)
                put("layout_mode", it.layoutMode.name)
                put("sort_mode", it.sortMode.name)
                put("columns_count", it.columnsCount)
                put("row_height_dp", it.rowHeightDp)
                put("position", it.position)
            })
        }
        data.categoryApps.forEach {
            db.insertOrThrow("category_apps", null, ContentValues().apply {
                put("category_id", it.categoryId)
                put("package_name", it.packageName)
                put("position", it.position)
            })
        }
        data.spacers.forEach {
            db.insertOrThrow("spacers", null, ContentValues().apply {
                put("id", it.id)
                put("height_dp", it.heightDp)
                put("position", it.position)
            })
        }
    }

    /** Inserts new apps and refreshes installed facts, keeping hidden state and launch time. */
    fun upsertApps(apps: List<AppEntry>) = transaction { db ->
        apps.forEach {
            val installed = values(it).apply {
                remove("is_hidden")
                remove("last_launched")
            }
            if (db.update("apps", installed, "package_name = ?", arrayOf(it.packageName)) == 0) {
                db.insertOrThrow("apps", null, values(it))
            }
        }
    }

    fun setLaunched(packageName: String, at: Long) {
        writableDatabase.update("apps", ContentValues().apply { put("last_launched", at) }, "package_name = ?", arrayOf(packageName))
    }

    fun deleteApps(packageNames: Collection<String>) = transaction { db ->
        packageNames.forEach { db.delete("apps", "package_name = ?", arrayOf(it)) }
    }

    private fun values(app: AppEntry) = ContentValues().apply {
        put("package_name", app.packageName)
        put("display_name", app.displayName)
        put("version_code", app.versionCode)
        put("is_sideloaded", app.isSideloaded)
        put("is_hidden", app.isHidden)
        put("last_launched", app.lastLaunched)
    }

    private fun transaction(block: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            block(db)
            db.setTransactionSuccessful()
        } catch (e: Throwable) {
            // On a full disk SQLite has already rolled back, and doing it again fails: that must not hide the reason.
            try { db.endTransaction() } catch (again: SQLiteException) { e.addSuppressed(again) }
            throw e
        }
        db.endTransaction()
    }

    private fun app(c: Cursor) = AppEntry(
        packageName = c.getString(0),
        displayName = c.getString(1),
        versionCode = c.getLong(2),
        isSideloaded = c.getInt(3) != 0,
        isHidden = c.getInt(4) != 0,
        lastLaunched = c.getLong(5),
    )

    private fun <T> Cursor.map(row: (Cursor) -> T): List<T> =
        use { buildList { while (it.moveToNext()) add(row(it)) } }
}
