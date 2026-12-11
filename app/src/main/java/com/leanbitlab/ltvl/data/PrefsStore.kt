package com.leanbitlab.ltvl.data

import android.content.Context

/** Keys and defaults match the Flutter app (without its "flutter." prefix). */
class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE)

    var theme: String
        get() = prefs.getString("app_banner_shape", null) ?: "modern"
        set(value) = prefs.edit().putString("app_banner_shape", value).apply()

    var accentColor: String
        get() = prefs.getString("accent_color", null) ?: "7C4DFF"
        set(value) = prefs.edit().putString("accent_color", value).apply()

    var timeFormat: String
        get() = prefs.getString("time_format", null) ?: "H:mm"
        set(value) = prefs.edit().putString("time_format", value).apply()

    var showTime: Boolean
        get() = prefs.getBoolean("show_time_in_status_bar", true)
        set(value) = prefs.edit().putBoolean("show_time_in_status_bar", value).apply()

    var showDate: Boolean
        get() = prefs.getBoolean("show_date_in_status_bar", true)
        set(value) = prefs.edit().putBoolean("show_date_in_status_bar", value).apply()

    var showAppNames: Boolean
        get() = prefs.getBoolean("show_app_names_below_icons", false)
        set(value) = prefs.edit().putBoolean("show_app_names_below_icons", value).apply()

    var showCategoryTitles: Boolean
        get() = prefs.getBoolean("show_category_titles", true)
        set(value) = prefs.edit().putBoolean("show_category_titles", value).apply()

    var autoAddNewApps: Boolean
        get() = prefs.getBoolean("auto_add_new_apps", true)
        set(value) = prefs.edit().putBoolean("auto_add_new_apps", value).apply()

    var timeBasedWallpaper: Boolean
        get() = prefs.getBoolean("time_based_wallpaper_enabled", false)
        set(value) = prefs.edit().putBoolean("time_based_wallpaper_enabled", value).apply()

    var defaultsCreated: Boolean
        get() = prefs.getBoolean("defaults_created", false)
        set(value) = prefs.edit().putBoolean("defaults_created", value).apply()

    var gradientId: String?
        get() = prefs.getString("gradient_uuid", null)
        set(value) = prefs.edit().putString("gradient_uuid", value).apply()

    var importOffered: Boolean
        get() = prefs.getBoolean("import_offered", false)
        set(value) = prefs.edit().putBoolean("import_offered", value).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean("start_on_boot", false)
        set(value) = prefs.edit().putBoolean("start_on_boot", value).apply()

    val migrated: Boolean
        get() = prefs.getBoolean(MIGRATED_FLAG, false)

    var showContinueWatching: Boolean
        get() = prefs.getBoolean("show_continue_watching", false)
        set(value) = prefs.edit().putBoolean("show_continue_watching", value).apply()

    val watchOrder: Int get() = prefs.getLong("continue_watching_order", 0).toInt()
    val watchMax: Int get() = prefs.getLong("continue_watching_max_items", 15).toInt()
    val watchHideAt: Int get() = prefs.getLong("continue_watching_hide_threshold", 0).toInt()
    val watchProgress: Boolean get() = prefs.getBoolean("continue_watching_show_progress", true)
    val hiddenWatchPackages: Set<String> get() = prefs.getStringSet("hidden_watch_next_packages", null).orEmpty()

    var hiddenWatchIds: Set<String>
        get() = prefs.getStringSet("hidden_watch_next_program_ids", null).orEmpty()
        set(value) = prefs.edit().putStringSet("hidden_watch_next_program_ids", value).apply()

    fun hideWatchPackage(packageName: String) =
        prefs.edit().putStringSet("hidden_watch_next_packages", hiddenWatchPackages + packageName).apply()

    var dateFormat: String
        get() = prefs.getString("date_format", null) ?: "EEEE d"
        set(value) = prefs.edit().putString("date_format", value).apply()

    var showData: Boolean
        get() = prefs.getBoolean("show_wifi_widget_in_status_bar", false)
        set(value) = prefs.edit().putBoolean("show_wifi_widget_in_status_bar", value).apply()

    var showNetwork: Boolean
        get() = prefs.getBoolean("show_network_indicator_in_status_bar", true)
        set(value) = prefs.edit().putBoolean("show_network_indicator_in_status_bar", value).apply()

    var showInputs: Boolean
        get() = prefs.getBoolean("show_inputs_widget_in_status_bar", true)
        set(value) = prefs.edit().putBoolean("show_inputs_widget_in_status_bar", value).apply()

    var showNotifications: Boolean
        get() = prefs.getBoolean("show_notifications_widget_in_status_bar", true)
        set(value) = prefs.edit().putBoolean("show_notifications_widget_in_status_bar", value).apply()

    var autoHideNotifications: Boolean
        get() = prefs.getBoolean("auto_hide_notifications_widget", false)
        set(value) = prefs.edit().putBoolean("auto_hide_notifications_widget", value).apply()

    var showWeather: Boolean
        get() = prefs.getBoolean("show_weather_in_status_bar", false)
        set(value) = prefs.edit().putBoolean("show_weather_in_status_bar", value).apply()

    var showWeatherWarnings: Boolean
        get() = prefs.getBoolean("show_weather_warnings", true)
        set(value) = prefs.edit().putBoolean("show_weather_warnings", value).apply()

    var fahrenheit: Boolean
        get() = prefs.getString("temperature_unit", null) == "fahrenheit"
        set(value) = prefs.edit().putString("temperature_unit", if (value) "fahrenheit" else "celsius").apply()

    /** "daily", "weekly" or "monthly". */
    var dataPeriod: String
        get() = prefs.getString("wifi_usage_period", null) ?: "daily"
        set(value) = prefs.edit().putString("wifi_usage_period", value).apply()
}
