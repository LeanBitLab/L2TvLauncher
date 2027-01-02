package com.leanbitlab.ltvl.data

import android.content.Context

/** Keys match the Flutter app (without its "flutter." prefix), and so do most defaults: not the look (theme, background). */
class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE)

    var theme: String
        get() = (prefs.getString("app_banner_shape", null) ?: "squircle").let { if (it == "minimal") "modern" else it } // too close to have both
        set(value) = prefs.edit().putString("app_banner_shape", value).apply()

    var accentColor: String
        get() = prefs.getString("accent_color", null) ?: "FFFFFF"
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

    var appsAtBottom: Boolean
        get() = prefs.getBoolean("apps_at_bottom", false)
        set(value) = prefs.edit().putBoolean("apps_at_bottom", value).apply()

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

    var showContinueWatching: Boolean
        get() = prefs.getBoolean("show_continue_watching", false)
        set(value) = prefs.edit().putBoolean("show_continue_watching", value).apply()

    /** Where the row sits among the home rows: 0 is the top. */
    var watchOrder: Int
        get() = prefs.getLong("continue_watching_order", 0).toInt()
        set(value) = prefs.edit().putLong("continue_watching_order", value.toLong()).apply()

    var watchMax: Int
        get() = prefs.getLong("continue_watching_max_items", 15).toInt()
        set(value) = prefs.edit().putLong("continue_watching_max_items", value.toLong()).apply()

    var watchHideAt: Int
        get() = prefs.getLong("continue_watching_hide_threshold", 0).toInt()
        set(value) = prefs.edit().putLong("continue_watching_hide_threshold", value.toLong()).apply()

    var watchProgress: Boolean
        get() = prefs.getBoolean("continue_watching_show_progress", true)
        set(value) = prefs.edit().putBoolean("continue_watching_show_progress", value).apply()

    var watchPercentage: Boolean
        get() = prefs.getBoolean("continue_watching_show_percentage", true)
        set(value) = prefs.edit().putBoolean("continue_watching_show_percentage", value).apply()

    var watchDescription: Boolean
        get() = prefs.getBoolean("continue_watching_show_description", true)
        set(value) = prefs.edit().putBoolean("continue_watching_show_description", value).apply()

    /** Card height in dp. The Flutter app stored a number or one of compact, normal, large as text. */
    var watchCardHeight: Int
        get() {
            val stored = prefs.getString("continue_watching_card_size", null)
            return stored?.toIntOrNull() ?: when (stored) { "compact" -> 110; "large" -> 160; else -> 135 }
        }
        set(value) = prefs.edit().putString("continue_watching_card_size", value.toString()).apply()

    fun unblockWatchPackage(packageName: String) =
        prefs.edit().putStringSet("hidden_watch_next_packages", hiddenWatchPackages - packageName).apply()
    val hiddenWatchPackages: Set<String> get() = prefs.getStringSet("hidden_watch_next_packages", null).orEmpty()

    var hiddenWatchIds: Set<String>
        get() = prefs.getStringSet("hidden_watch_next_program_ids", null).orEmpty()
        set(value) = prefs.edit().putStringSet("hidden_watch_next_program_ids", value).apply()

    /** Apps without a card at the last scan, for the first frame of the next start. Describes this TV: not in backups. */
    var disabledApps: Set<String>
        get() = prefs.getStringSet("disabled_apps", null).orEmpty()
        set(value) = prefs.edit().putStringSet("disabled_apps", value).apply()

    fun hideWatchPackage(packageName: String) =
        prefs.edit().putStringSet("hidden_watch_next_packages", hiddenWatchPackages + packageName).apply()

    var dateFormat: String
        get() = prefs.getString("date_format", null) ?: "EEEE d"
        set(value) = prefs.edit().putString("date_format", value).apply()

    var showData: Boolean
        get() = prefs.getBoolean("show_wifi_widget_in_status_bar", false)
        set(value) = prefs.edit().putBoolean("show_wifi_widget_in_status_bar", value).apply()

    /** Percent, 10 to 100. */
    var iconOpacity: Int
        // A restored backup stores whole numbers as Long, like the Flutter settings.
        get() = (prefs.all["app_icon_opacity"] as? Number)?.toInt() ?: 100
        set(value) = prefs.edit().putLong("app_icon_opacity", value.toLong()).apply()

    var showNetworkSpeed: Boolean
        get() = prefs.getBoolean("show_network_speed_in_status_bar", false)
        set(value) = prefs.edit().putBoolean("show_network_speed_in_status_bar", value).apply()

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

    /** The built-in weather location, stored as "lat|lon|name". Setting it drops the cached temperature. */
    var place: Place?
        get() = prefs.getString("weather_place", null)?.split('|', limit = 3)?.takeIf { it.size == 3 }?.let { p ->
            val lat = p[0].toDoubleOrNull()
            val lon = p[1].toDoubleOrNull()
            if (lat == null || lon == null) null else Place(p[2], lat, lon)
        }
        set(value) = prefs.edit().putString("weather_place", value?.let { "${it.lat}|${it.lon}|${it.name}" })
            .remove("weather_cache").apply()

    /** Last temperature from the built-in weather and when it was read (millis). */
    var weatherCache: Pair<Double, Long>?
        get() = prefs.getString("weather_cache", null)?.split('|')?.takeIf { it.size == 2 }?.let { p ->
            val t = p[0].toDoubleOrNull()?.takeIf { it.isFinite() }
            val at = p[1].toLongOrNull()
            if (t == null || at == null) null else t to at
        }
        set(value) = prefs.edit().putString("weather_cache", value?.let { "${it.first}|${it.second}" }).apply()

    /** "daily", "weekly" or "monthly". */
    var dataPeriod: String
        get() = prefs.getString("wifi_usage_period", null) ?: "daily"
        set(value) = prefs.edit().putString("wifi_usage_period", value).apply()

    /** Path of the user's banner for an app (same key as the Flutter app), or null. */
    fun customBanner(packageName: String): String? = prefs.getString("custom_banner_$packageName", null)

    fun setCustomBanner(packageName: String, path: String?) =
        prefs.edit().apply { if (path == null) remove("custom_banner_$packageName") else putString("custom_banner_$packageName", path) }.apply()

    /** The build whose notes were last shown (same key as the Flutter app, which stores it as an int or a long). */
    var lastSeenBuild: Long?
        get() = (prefs.all["last_seen_build"] as? Number)?.toLong()
        set(value) = prefs.edit().putLong("last_seen_build", value ?: 0).apply()

    var highlightAnimation: Boolean
        get() = prefs.getBoolean("app_highlight_animation_enabled", false)
        set(value) = prefs.edit().putBoolean("app_highlight_animation_enabled", value).apply()

    var keyClick: Boolean
        get() = prefs.getBoolean("app_key_click_enabled", true)
        set(value) = prefs.edit().putBoolean("app_key_click_enabled", value).apply()

    var selectorAnimation: Boolean
        get() = prefs.getBoolean("app_selector_transition_animation_enabled", true)
        set(value) = prefs.edit().putBoolean("app_selector_transition_animation_enabled", value).apply()

    var hideHighlightOutline: Boolean
        get() = prefs.getBoolean("hide_highlight_outline_on_homescreen", false)
        set(value) = prefs.edit().putBoolean("hide_highlight_outline_on_homescreen", value).apply()

    var hideFocusShadow: Boolean
        get() = prefs.getBoolean("hide_focus_shadow", false)
        set(value) = prefs.edit().putBoolean("hide_focus_shadow", value).apply()

    var clockSize: Int
        get() = prefs.getLong("status_bar_clock_size", 18).toInt().coerceAtMost(32) // the Flutter app went up to 128
        set(value) = prefs.edit().putLong("status_bar_clock_size", value.toLong()).apply()

    var autoHideStatusBar: Boolean
        get() = prefs.getBoolean("auto_hide_app_bar", false)
        set(value) = prefs.edit().putBoolean("auto_hide_app_bar", value).apply()

    var showCategoryCount: Boolean
        get() = prefs.getBoolean("show_category_app_count", false)
        set(value) = prefs.edit().putBoolean("show_category_app_count", value).apply()

    /** "" does nothing, "CLOCK" shows the clock, "SCREENSAVER" starts the screensaver. */
    var backAction: String
        get() = prefs.getString("back_button_action", null).orEmpty()
        set(value) = prefs.edit().putString("back_button_action", value).apply()

    var screensaverClockStyle: String
        get() = when (val style = prefs.getString("screensaver_clock_style", null)) {
            null, "neon" -> "minimal"
            "digital", "pixel" -> "retro"
            else -> style
        } // LTvLauncher has more, some with the same font
        set(value) = prefs.edit().putString("screensaver_clock_style", value).apply()

    /** In percent of the normal size. */
    var screensaverClockSize: Int
        get() = prefs.getLong("screensaver_clock_size", 100).toInt().coerceIn(50, 200)
        set(value) = prefs.edit().putLong("screensaver_clock_size", value.toLong()).apply()

    var screensaverAnimation: String
        get() = prefs.getString("screensaver_animation_style", null).let { if (it == "still") "fade" else it ?: "bounce" }
        set(value) = prefs.edit().putString("screensaver_animation_style", value).apply()

    /** A language tag such as "de", or "" for the system language. The Flutter app also stored "zh_Hant" and "iw": here the only Chinese is "zh". */
    var appLanguage: String
        get() = prefs.getString("app_language", null).orEmpty().split('_', '-')[0].let { if (it == "iw") "he" else it }
        set(value) = prefs.edit().putString("app_language", value).apply()

    var hidePersistentNotifications: Boolean
        get() = prefs.getBoolean("hide_persistent_notifications", false)
        set(value) = prefs.edit().putBoolean("hide_persistent_notifications", value).apply()

    val blockedNotificationPackages: Set<String> get() = prefs.getStringSet("blocked_notification_packages", null).orEmpty()

    fun blockNotifications(packageName: String, block: Boolean) = prefs.edit().putStringSet(
        "blocked_notification_packages", if (block) blockedNotificationPackages + packageName else blockedNotificationPackages - packageName,
    ).apply()

    fun unblockAllNotifications() = prefs.edit().remove("blocked_notification_packages").apply()
}
