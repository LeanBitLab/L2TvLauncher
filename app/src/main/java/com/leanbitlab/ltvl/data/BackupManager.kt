package com.leanbitlab.ltvl.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

internal const val PREFS = "ltv_prefs"
internal const val MIGRATED_FLAG = "flutter_migrated"

internal fun LayoutData.withoutDanglingLinks(): LayoutData {
    val packages = apps.mapTo(HashSet()) { it.packageName }
    val ids = categories.mapTo(HashSet()) { it.id }
    return copy(categoryApps = categoryApps.filter { it.categoryId in ids && it.packageName in packages })
}

internal fun SharedPreferences.Editor.putAny(key: String, value: Any) {
    when (value) {
        is Boolean -> putBoolean(key, value)
        is Int -> putLong(key, value.toLong())
        is Long -> putLong(key, value)
        is Number -> putFloat(key, value.toFloat())
        is String -> putString(key, value)
        // Every list setting (hidden ids, blocked packages) is a set.
        is List<*> -> putStringSet(key, value.map { it.toString() }.toSet())
        else -> throw IllegalArgumentException("Unsupported setting $key")
    }
}

/** Reads and writes the version 1 JSON of the Flutter app's backup_service.dart. */
class BackupManager(context: Context, private val db: LtvDbHelper) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun export(out: OutputStream) {
        val data = db.readLayout()
        val settings = JSONObject()
        prefs.all.forEach { (key, value) ->
            if (key != MIGRATED_FLAG && value != null) {
                settings.put(key, if (value is Set<*>) JSONArray(value) else value)
            }
        }
        fun <T> array(items: List<T>, fill: JSONObject.(T) -> Unit) =
            JSONArray(items.map { JSONObject().apply { fill(it) } })
        val json = JSONObject()
            .put("version", 1)
            .put("settings", settings)
            .put("apps", array(data.apps) {
                put("packageName", it.packageName)
                put("name", it.displayName)
                put("version", it.versionCode.toString())
                put("hidden", it.isHidden)
                put("lastLaunchedAt", if (it.lastLaunched > 0) it.lastLaunched else JSONObject.NULL)
            })
            .put("categories", array(data.categories) {
                put("id", it.id)
                put("name", it.name)
                put("kind", it.kind.name) // extra field, ignored by the Flutter app
                put("sort", it.sortMode.ordinal)
                put("type", it.layoutMode.ordinal)
                put("rowHeight", it.rowHeightDp)
                put("columnsCount", it.columnsCount)
                put("order", it.position)
            })
            .put("appsCategories", array(data.categoryApps) {
                put("categoryId", it.categoryId)
                put("appPackageName", it.packageName)
                put("order", it.position)
            })
            .put("spacers", array(data.spacers) {
                put("id", it.id)
                put("height", it.heightDp)
                put("order", it.position)
            })
        out.write(json.toString(2).toByteArray())
        out.flush()
    }

    /** Throws on invalid input, before anything is written. */
    fun import(input: InputStream) {
        val json = JSONObject(input.readBytes().decodeToString())
        require(json.opt("version") == 1) { "Invalid backup file version" }
        val data: LayoutData
        val settings = HashMap<String, Any>()
        try {
            data = parse(json)
            val source = json.getJSONObject("settings")
            for (key in source.keys()) {
                val raw = source.get(key)
                if (key == MIGRATED_FLAG || raw == JSONObject.NULL) continue
                val value = if (raw is JSONArray) List(raw.length()) { raw.get(it) as String } else raw
                require(sameType(key, value)) { "Invalid value for setting '$key'" }
                settings[key] = value
            }
        } catch (e: ClassCastException) {
            throw IllegalArgumentException("Invalid backup file", e)
        }
        // Check every value is storable before the layout is replaced.
        val editor = prefs.edit()
        settings.forEach { (key, value) -> editor.putAny(key, value) }
        db.replaceLayout(data)
        editor.apply()
    }

    private fun sameType(key: String, value: Any): Boolean {
        val old = prefs.all[key] ?: when (key) {
            "app_banner_shape", "accent_color", "time_format" -> ""
            "show_time_in_status_bar" -> true
            else -> return true
        }
        return when (old) {
            is Boolean -> value is Boolean
            is String -> value is String
            is Set<*> -> value is List<*>
            else -> value is Number
        }
    }

    private fun parse(json: JSONObject): LayoutData {
        fun <T> list(name: String, item: (JSONObject) -> T): List<T> {
            val array = json.getJSONArray(name)
            return List(array.length()) { item(array.getJSONObject(it)) }
        }
        fun JSONObject.string(key: String) = get(key) as String
        fun JSONObject.long(key: String) = (get(key) as Number).toLong()
        fun JSONObject.int(key: String) = (get(key) as Number).toInt()
        return LayoutData(
            apps = list("apps") {
                AppEntry(
                    packageName = it.string("packageName"),
                    displayName = it.string("name"),
                    versionCode = it.string("version").toLongOrNull() ?: 0, // Flutter stores a version name
                    isSideloaded = false,
                    isHidden = it.get("hidden") as Boolean,
                    lastLaunched = if (it.isNull("lastLaunchedAt")) 0 else it.long("lastLaunchedAt"),
                )
            },
            categories = list("categories") {
                val name = it.string("name")
                Category(
                    id = it.long("id"),
                    name = name,
                    kind = CategoryKind.entries.find { k -> k.name == it.optString("kind") } ?: kindOf(name),
                    layoutMode = LayoutMode.entries.getOrElse(it.optInt("type")) { LayoutMode.GRID },
                    sortMode = SortMode.entries.getOrElse(it.optInt("sort")) { SortMode.MANUAL },
                    columnsCount = it.int("columnsCount"),
                    rowHeightDp = it.int("rowHeight"),
                    position = it.int("order"),
                )
            },
            categoryApps = list("appsCategories") {
                CategoryApp(it.long("categoryId"), it.string("appPackageName"), it.int("order"))
            },
            spacers = list("spacers") { Spacer(it.long("id"), it.int("height"), it.int("order")) },
        ).withoutDanglingLinks()
    }
}

internal fun kindOf(name: String) = if (name == "Favorites") CategoryKind.FAVORITES else CategoryKind.CUSTOM
