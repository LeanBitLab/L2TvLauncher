package com.leanbitlab.ltvl.data

internal object Sql {
    // Categories and spacers share one position sequence.
    val CREATE = listOf(
        """CREATE TABLE apps (
            package_name TEXT PRIMARY KEY,
            display_name TEXT NOT NULL,
            version_code INTEGER NOT NULL,
            is_sideloaded INTEGER NOT NULL DEFAULT 0,
            is_hidden INTEGER NOT NULL DEFAULT 0,
            last_launched INTEGER NOT NULL DEFAULT 0
        )""",
        """CREATE TABLE categories (
            id INTEGER PRIMARY KEY,
            name TEXT NOT NULL,
            kind TEXT NOT NULL,
            layout_mode TEXT NOT NULL,
            sort_mode TEXT NOT NULL,
            columns_count INTEGER NOT NULL DEFAULT 6,
            row_height_dp INTEGER NOT NULL DEFAULT 110,
            position INTEGER NOT NULL
        )""",
        """CREATE TABLE category_apps (
            category_id INTEGER NOT NULL REFERENCES categories(id) ON DELETE CASCADE,
            package_name TEXT NOT NULL REFERENCES apps(package_name) ON DELETE CASCADE,
            position INTEGER NOT NULL,
            PRIMARY KEY (category_id, package_name)
        )""",
        """CREATE TABLE spacers (
            id INTEGER PRIMARY KEY,
            height_dp INTEGER NOT NULL,
            position INTEGER NOT NULL
        )""",
        "CREATE INDEX idx_cat_apps_order ON category_apps(category_id, position)",
    )

    const val CATEGORIES =
        "SELECT id, name, kind, layout_mode, sort_mode, columns_count, row_height_dp, position " +
            "FROM categories ORDER BY position"

    private const val APP_COLUMNS =
        "a.package_name, a.display_name, a.version_code, a.is_sideloaded, a.is_hidden, a.last_launched"

    const val ALL_APPS = "SELECT $APP_COLUMNS FROM apps a ORDER BY a.display_name COLLATE NOCASE"
    const val CATEGORY_APPS =
        "SELECT category_id, package_name, position FROM category_apps ORDER BY category_id, position"
    const val SPACERS = "SELECT id, height_dp, position FROM spacers ORDER BY position"

}
