package com.leanbitlab.ltvl.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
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
            kind = CategoryKind.valueOf(it.getString(2)),
            layoutMode = LayoutMode.valueOf(it.getString(3)),
            sortMode = SortMode.valueOf(it.getString(4)),
            columnsCount = it.getInt(5),
            rowHeightDp = it.getInt(6),
            position = it.getInt(7),
        )
    }

    fun appsIn(category: Category): List<AppEntry> =
        readableDatabase.rawQuery(Sql.appsInCategory(category.sortMode), arrayOf(category.id.toString()))
            .map(::app)

    fun lastUsed(limit: Int): List<AppEntry> =
        readableDatabase.rawQuery(Sql.LAST_USED, arrayOf(limit.toString())).map(::app)

    /** Adds the traffic since the previous poll to [day], given the since-boot counters. */
    fun recordUsage(day: Int, bootRx: Long, bootTx: Long) = transaction { db ->
        // day_key, rx, tx, last_boot_rx, last_boot_tx
        val last = db.rawQuery(Sql.LATEST_USAGE, null).map { c -> LongArray(5) { c.getLong(it) } }.firstOrNull()
        val today = db.rawQuery("SELECT rx_bytes, tx_bytes FROM daily_data_usage WHERE day_key = ?", arrayOf(day.toString()))
            .map { c -> LongArray(2) { c.getLong(it) } }.firstOrNull()
        val values = ContentValues().apply {
            put("day_key", day)
            put("rx_bytes", (today?.get(0) ?: 0) + counterDelta(last?.get(3), bootRx))
            put("tx_bytes", (today?.get(1) ?: 0) + counterDelta(last?.get(4), bootTx))
            put("last_boot_rx", bootRx)
            put("last_boot_tx", bootTx)
        }
        db.insertWithOnConflict("daily_data_usage", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        // The clock was wrong before or is wrong now (a TV boots in 1970): the newest day stays the baseline, so keep its counters current.
        if (last != null && last[0] > day) {
            db.execSQL("UPDATE daily_data_usage SET last_boot_rx = ?, last_boot_tx = ? WHERE day_key = ?", arrayOf<Any>(bootRx, bootTx, last[0]))
        }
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
        } finally {
            db.endTransaction()
        }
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
