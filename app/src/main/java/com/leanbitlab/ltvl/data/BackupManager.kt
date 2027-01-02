package com.leanbitlab.ltvl.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.leanbitlab.ltvl.system.isInstalled
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Locale

internal const val PREFS = "ltv_prefs"

/** Drops rows that would break the database keys (duplicates, links to missing rows) so one bad row cannot block a restore. */
internal fun LayoutData.withoutDanglingLinks(): LayoutData {
    val apps = apps.distinctBy { it.packageName }
    val categories = categories.distinctBy { it.id }
    val packages = apps.mapTo(HashSet()) { it.packageName }
    val ids = categories.mapTo(HashSet()) { it.id }
    return copy(
        apps = apps,
        categories = categories,
        categoryApps = categoryApps.filter { it.categoryId in ids && it.packageName in packages }
            .distinctBy { it.categoryId to it.packageName },
        spacers = spacers.distinctBy { it.id },
    )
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

/** The settings PrefsStore reads, by type, without what describes one TV: its first run, notices, temperature and hidden program ids. A backup value of another type would crash the next read, and any other key is not ours. */
private val BOOLEANS = setOf(
    "app_highlight_animation_enabled",
    "app_key_click_enabled",
    "app_selector_transition_animation_enabled",
    "apps_at_bottom",
    "auto_add_new_apps",
    "auto_hide_app_bar",
    "auto_hide_notifications_widget",
    "continue_watching_show_description",
    "continue_watching_show_percentage",
    "continue_watching_show_progress",
    "hide_focus_shadow",
    "hide_highlight_outline_on_homescreen",
    "hide_persistent_notifications",
    "show_app_names_below_icons",
    "show_category_app_count",
    "show_category_titles",
    "show_continue_watching",
    "show_date_in_status_bar",
    "show_inputs_widget_in_status_bar",
    "show_network_indicator_in_status_bar",
    "show_network_speed_in_status_bar",
    "show_notifications_widget_in_status_bar",
    "show_time_in_status_bar",
    "show_weather_in_status_bar",
    "show_weather_warnings",
    "show_wifi_widget_in_status_bar",
    "start_on_boot",
    "time_based_wallpaper_enabled",
)

private val STRINGS = setOf(
    "accent_color",
    "app_banner_shape",
    "app_language",
    "back_button_action",
    "continue_watching_card_size",
    "date_format",
    "gradient_uuid",
    "screensaver_animation_style",
    "screensaver_clock_style",
    "temperature_unit",
    "time_format",
    "weather_place",
    "wifi_usage_period",
)

private val NUMBERS = setOf(
    "app_icon_opacity",
    "continue_watching_hide_threshold",
    "continue_watching_max_items",
    "continue_watching_order",
    "screensaver_clock_size",
    "status_bar_clock_size",
)

private val SETS = setOf(
    "blocked_notification_packages",
    "hidden_watch_next_packages",
)

private val FORMATS = setOf("time_format", "date_format")

private fun isPattern(text: String) = try {
    SimpleDateFormat(text, Locale.US)
    text.isNotBlank()
} catch (e: IllegalArgumentException) {
    Log.w("BackupManager", "Ignoring the format $text", e)
    false
}

/** Reads and writes the version 1 JSON of the Flutter app's backup_service.dart. */
class BackupManager(private val context: Context, private val db: LtvDbHelper) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun export(out: OutputStream) {
        val data = db.readLayout()
        val settings = JSONObject()
        prefs.all.forEach { (key, value) ->
            // Only our own settings: a banner path or a cache entry means nothing on another device.
            if (expected(key) != null && value != null) {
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
                if (raw == JSONObject.NULL) continue
                val old = expected(key) ?: continue
                var value = if (raw is JSONArray) List(raw.length()) { raw.get(it) as String } else raw
                // Whole numbers may arrive as 18.0; a real fraction is rejected below.
                if (old is Long && value is Double && value % 1.0 == 0.0) value = value.toLong()
                require(sameType(old, value)) { "Invalid value for setting '$key'" }
                if (key in FORMATS && !isPattern(value as String)) continue // the clock would crash or stay empty
                settings[key] = value
            }
        } catch (e: ClassCastException) {
            throw IllegalArgumentException("Invalid backup file", e)
        }
        // Check every value is storable before the layout is replaced.
        val editor = prefs.edit()
        // Not in the file: it was at its default there.
        (BOOLEANS + STRINGS + NUMBERS + SETS - settings.keys).forEach { editor.remove(it) }
        editor.remove("weather_cache") // the old temperature belongs to the old city
        settings.forEach { (key, value) -> editor.putAny(key, value) }
        db.replaceLayout(data.copy(apps = data.apps.map {
            // A backup made while an app was waiting holds the mark too.
            it.copy(versionCode = if (isInstalled(context, it.packageName)) it.versionCode.coerceAtLeast(0) else AWAITING_INSTALL)
        }))
        editor.apply()
    }

    /** Null: not a setting of this app, skip it. */
    private fun expected(key: String): Any? = when (key) {
        in BOOLEANS -> true
        in STRINGS -> ""
        in NUMBERS -> 0L
        in SETS -> emptySet<String>()
        else -> null
    }

    private fun sameType(old: Any, value: Any) = when (old) {
        is Boolean -> value is Boolean
        is String -> value is String
        is Set<*> -> value is List<*>
        else -> value is Int || value is Long // a float would crash the getLong reads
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
                    kind = kindOf(it.optString("kind"), name),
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
            spacers = list("spacers") { Spacer(it.long("id"), it.int("height").coerceIn(10, 150), it.int("order")) },
        ).withoutDanglingLinks()
    }
}

/** The stored [kind], or by [name] for one this version does not know. */
internal fun kindOf(kind: String, name: String) = CategoryKind.entries.find { it.name == kind } ?: kindOf(name)

internal fun kindOf(name: String) = if (name == "Favorites") CategoryKind.FAVORITES else CategoryKind.CUSTOM
