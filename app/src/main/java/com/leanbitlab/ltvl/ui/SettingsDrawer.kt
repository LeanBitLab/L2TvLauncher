package com.leanbitlab.ltvl.ui

import com.leanbitlab.ltvl.data.canReadWatchNext
import android.os.Build
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.widget.ScrollView
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.EditText
import android.graphics.drawable.Drawable
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.leanbitlab.ltvL.LauncherAccessibilityService
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.data.searchPlaces
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.LayoutData
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.data.SortMode
import com.leanbitlab.ltvl.data.addCategory
import com.leanbitlab.ltvl.data.moveCategory
import com.leanbitlab.ltvl.data.looseApps
import com.leanbitlab.ltvl.data.placeNewApps
import com.leanbitlab.ltvl.data.removeCategory
import com.leanbitlab.ltvl.data.updateApp
import com.leanbitlab.ltvl.data.HomeRow
import com.leanbitlab.ltvl.data.Spacer
import com.leanbitlab.ltvl.data.addSpacer
import com.leanbitlab.ltvl.data.editorRows
import com.leanbitlab.ltvl.data.moveSpacer
import com.leanbitlab.ltvl.data.removeSpacer
import com.leanbitlab.ltvl.data.updateCategory
import com.leanbitlab.ltvl.data.updateSpacer
import com.leanbitlab.ltvl.system.NotificationService
import com.leanbitlab.ltvl.system.Release
import com.leanbitlab.ltvl.system.WeatherReceiver
import com.leanbitlab.ltvl.system.download
import com.leanbitlab.ltvl.system.installIntent
import com.leanbitlab.ltvl.system.isNewer
import com.leanbitlab.ltvl.system.latestRelease
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SPACER_HEIGHTS = listOf(10, 20, 30, 40, 50, 75, 100, 150)

internal val GROUPS = listOf(
    R.string.all_apps to R.drawable.ic_group_apps,
    R.string.appearance to R.drawable.ic_group_appearance,
    R.string.display_screensaver to R.drawable.ic_group_display,
    R.string.status_bar to R.drawable.ic_group_status_bar,
    R.string.notifications_group to R.drawable.ic_group_notifications,
    R.string.system to R.drawable.ic_group_system,
    R.string.backup_restore to R.drawable.ic_group_backup,
).toMap()

/** Pages opened from a group's page rather than from the top level, with the page they return to. */
internal val SUBPAGES = mapOf(
    R.string.continue_watching_options to R.string.all_apps,
    R.string.focus_animations to R.string.appearance,
    R.string.time_heading to R.string.status_bar,
    R.string.weather to R.string.status_bar,
    R.string.data_usage to R.string.status_bar,
)

/** The icon beside a row. Every settings row has one, so that the labels line up. */
private val ROW_ICONS = mapOf(
    R.string.categories to R.drawable.ic_row_folder,
    R.string.hidden_apps to R.drawable.ic_row_hidden,
    R.string.continue_watching_options to R.drawable.ic_group_system,
    R.string.theme to R.drawable.ic_row_theme,
    R.string.accent to R.drawable.ic_row_accent,
    R.string.background to R.drawable.ic_row_image,
    R.string.icon_opacity to R.drawable.ic_row_opacity,
    R.string.focus_animations to R.drawable.ic_row_focus,
    R.string.pick_day_wallpaper to R.drawable.ic_row_sun,
    R.string.pick_night_wallpaper to R.drawable.ic_row_moon,
    R.string.screensaver_now to R.drawable.ic_row_play,
    R.string.screensaver_settings to R.drawable.ic_group_system,
    R.string.support_us to R.drawable.ic_row_accent,
    R.string.screensaver_clock_style to R.drawable.ic_row_clock,
    R.string.screensaver_animation to R.drawable.ic_row_wave,
    R.string.time_heading to R.drawable.ic_row_clock,
    R.string.weather to R.drawable.ic_row_cloud,
    R.string.data_usage to R.drawable.ic_row_chart,
    R.string.data_usage_period to R.drawable.ic_row_calendar,
    R.string.date_time_format to R.drawable.ic_row_calendar,
    R.string.clock_size to R.drawable.ic_row_textsize,
    R.string.blocked_notification_apps to R.drawable.ic_row_ban,
    R.string.unblock_all to R.drawable.ic_row_check,
    R.string.back_action to R.drawable.ic_row_back,
    R.string.app_language to R.drawable.ic_row_globe,
    R.string.android_settings to R.drawable.ic_row_phone,
    R.string.check_updates to R.drawable.ic_row_refresh,
    R.string.about to R.drawable.ic_row_info,
    R.string.export_backup to R.drawable.ic_row_upload,
    R.string.restore_backup to R.drawable.ic_group_backup,
    R.string.auto_add to R.drawable.ic_row_add,
    R.string.show_category_count to R.drawable.ic_row_count,
    R.string.continue_watching to R.drawable.ic_row_play,
    R.string.apps_at_bottom to R.drawable.ic_row_bottom,
    R.string.app_names to R.drawable.ic_row_textsize,
    R.string.category_titles to R.drawable.ic_row_folder,
    R.string.time_wallpaper to R.drawable.ic_row_clock,
    R.string.highlight_animation to R.drawable.ic_row_focus,
    R.string.selector_animation to R.drawable.ic_row_wave,
    R.string.hide_highlight_outline to R.drawable.ic_row_hidden,
    R.string.hide_focus_shadow to R.drawable.ic_row_shadow,
    R.string.key_click to R.drawable.ic_row_sound,
    R.string.network_indicator to R.drawable.ic_row_globe,
    R.string.inputs to R.drawable.ic_group_display,
    R.string.notification_bell to R.drawable.ic_group_notifications,
    R.string.auto_hide_notification_bell to R.drawable.ic_row_hidden,
    R.string.auto_hide_status_bar to R.drawable.ic_row_hidden,
    R.string.show_clock to R.drawable.ic_row_clock,
    R.string.show_date to R.drawable.ic_row_calendar,
    R.string.network_speed to R.drawable.ic_row_wave,
    R.string.show_weather_warnings to R.drawable.ic_row_info,
    R.string.temperature_unit to R.drawable.ic_row_sun,
    R.string.weather_location to R.drawable.ic_row_globe,
    R.string.notification_access to R.drawable.ic_row_check,
    R.string.hide_persistent to R.drawable.ic_row_hidden,
    R.string.set_default_launcher to R.drawable.ic_row_check,
    R.string.home_fix to R.drawable.ic_row_home,
    R.string.start_on_boot to R.drawable.ic_row_power,
    R.string.card_size to R.drawable.ic_row_textsize,
    R.string.max_items to R.drawable.ic_row_count,
    R.string.hide_nearly_finished to R.drawable.ic_row_hidden,
    R.string.row_position to R.drawable.ic_row_theme,
    R.string.playback_progress to R.drawable.ic_row_wave,
    R.string.playback_percentage to R.drawable.ic_row_chart,
    R.string.video_details to R.drawable.ic_row_info,
    R.string.restore_hidden_programs to R.drawable.ic_row_refresh,
    R.string.add_category to R.drawable.ic_row_add,
    R.string.add_spacer to R.drawable.ic_row_add,
    R.string.rename to R.drawable.ic_row_edit,
    R.string.move_up to R.drawable.ic_row_up,
    R.string.move_down to R.drawable.ic_row_down,
    R.string.show_as_row to R.drawable.ic_group_status_bar,
    R.string.show_as_grid to R.drawable.ic_group_apps,
    R.string.size to R.drawable.ic_row_textsize,
    R.string.height to R.drawable.ic_row_textsize,
    R.string.sort to R.drawable.ic_row_sort,
    R.string.delete to R.drawable.ic_row_delete,
    R.string.whats_new to R.drawable.ic_row_info,
    R.string.links to R.drawable.ic_row_globe,
    R.string.download_install to R.drawable.ic_group_backup,
)

private val DATE_FORMATS = listOf("EEEE d", "E d", "E, d MMM", "dd/MM/y", "dd.MM.y", "E, dd.MM.y", "MMM d, y", "d MMMM", "M/d/y")
private val TIME_FORMATS = listOf("H:mm", "hh:mm", "h:mm a", "hh:mm a", "HH:mm")
private val SCREENSAVER_SIZES = listOf(75, 100, 125, 150)
private val CLOCK_SIZES = listOf(18, 24, 32) // the big clock is the "apps at the bottom" layout
internal val THEME_NAMES = listOf("modern" to R.string.theme_modern, "premium" to R.string.theme_premium, "glow" to R.string.theme_glow,
    "squircle" to R.string.theme_squircle, "classic" to R.string.theme_classic, "capsule" to R.string.theme_capsule)

const val PICTURES_IN_ROW = 2
const val PICTURE_ROWS = 8
const val PICTURE_HEIGHT = 76

private val LANGUAGES = listOf("en", "ar", "de", "es", "fr", "he", "hi", "it", "ja", "ko", "pt", "ru", "sl", "sv", "tr", "uk", "zh")

class SettingsDrawer(private val activity: LauncherActivity, val root: ViewGroup) {
    private val prefs = (activity.application as LtvApp).prefs
    private val items = root.findViewById<ViewGroup>(R.id.drawer_items)

    val isOpen get() = root.visibility == View.VISIBLE

    /** The group being shown; null is the top level. */
    private var page: Int? = null

    private class Panel(val title: () -> CharSequence, val returnTo: Int, val content: () -> Unit)

    /** Option pages opened on top of [page], inside the drawer, so nothing pops up as a dialog. */
    private val panels = ArrayList<Panel>()

    fun open() {
        root.visibility = View.VISIBLE
        page = null
        menuRoot = false
        panels.clear()
        build()
        focus(0)
    }

    /** Keeps no page behind: one can hold pictures. */
    fun close() {
        root.visibility = View.GONE
        panels.clear()
        items.removeAllViews()
    }

    /** Leaves a group for the top level. False if already there. */
    fun back(): Boolean {
        if (panels.isNotEmpty()) {
            applyAccent()
            val closed = panels.removeAt(panels.lastIndex)
            if (menuRoot && panels.isEmpty()) {
                menuRoot = false
                return false
            }
            build()
            focus(closed.returnTo)
            return true
        }
        val from = page ?: return false
        val parent = SUBPAGES[from]
        page = parent
        build()
        focus(if (parent == null) GROUPS.keys.indexOf(from) else subRow)
        return true
    }

    private fun focus(index: Int) {
        // The title above a group's entries is not focusable.
        val first = if (page == null && panels.isEmpty()) 0 else 1
        // Notes and hints cannot take focus: use the next row that can, else the last one.
        val rows = (0 until items.childCount).filter { stops(it).isNotEmpty() }
        val row = rows.firstOrNull { it >= maxOf(index, first) } ?: rows.lastOrNull() ?: return
        stops(row).first().requestFocusFromTouch()
    }

    private val rtl get() = activity.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    /** What can take focus in a row: the row itself, or the pictures or arrows in it. */
    private fun stops(row: Int): List<View> {
        val view = items.getChildAt(row)
        if (view.isFocusable || view !is ViewGroup) return listOf(view).filter { it.isFocusable }
        return (0 until view.childCount).map(view::getChildAt).filter { it.isFocusable }
    }

    private fun build() {
        // A choice that closed the drawer still redraws its page.
        if (isOpen) activity.dimHome(dark = page != R.string.appearance && SUBPAGES[page] != R.string.appearance)
        items.removeAllViews()
        val top = panels.lastOrNull()
        if (top != null) {
            title(top.title())
            top.content()
        } else {
            fill()
        }
        // Keep the arrow keys inside the drawer: an edge press must not move focus to the cards behind it.
        // A page with only text takes focus too, so that it can be scrolled.
        if ((0 until items.childCount).none { stops(it).isNotEmpty() }) items.getChildAt(items.childCount - 1)?.apply {
            isFocusable = true
            id = View.generateViewId()
            if (Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false // plain text: nothing to select
        }
        val rows = (0 until items.childCount).map(::stops).filter { it.isNotEmpty() }
        // Bring the page title back into view with the first row.
        rows.firstOrNull()?.forEach { it.setOnFocusChangeListener { _, focused -> if (focused) root.post { (root as ScrollView).smoothScrollTo(0, 0) } } }
        for (row in rows) {
            val leftToRight = if (rtl) row.reversed() else row
            leftToRight.first().let { it.nextFocusLeftId = it.id }
            leftToRight.last().let { it.nextFocusRightId = it.id }
        }
        rows.firstOrNull()?.forEach { it.nextFocusUpId = it.id }
        rows.lastOrNull()?.forEach { it.nextFocusDownId = it.id }
    }

    private fun panel(title: CharSequence, content: () -> Unit) = panel({ title }, content)

    private fun panel(title: () -> CharSequence, content: () -> Unit) {
        panels += Panel(title, items.indexOfChild(items.focusedChild), content)
        build()
        focus(1)
    }

    /** A page of choices. Choosing one closes the page, unless the choice opens another. */
    private fun list(title: CharSequence, entries: List<Pair<CharSequence, () -> Unit>>, current: Int? = null) = panel(title) {
        entries.forEachIndexed { i, (label, action) ->
            val row = button(label) {
                val depth = panels.size
                action()
                if (panels.size == depth) {
                    val closed = panels.removeAt(panels.lastIndex)
                    build()
                    focus(closed.returnTo)
                }
            }
            if (current != null) row.tick(i == current)
        }
    }

    private fun panel(title: CharSequence, entries: List<Pair<CharSequence, () -> Unit>>) = list(title, entries)

    /** True while the drawer shows only a long-press menu, so Back closes it instead of showing the settings. */
    private var menuRoot = false

    /** For the activity: a menu. A choice closes the drawer unless it opens another page. */
    fun menu(title: CharSequence, entries: List<Pair<CharSequence, () -> Unit>>, message: CharSequence?, icons: List<Drawable?>?, root: Boolean) {
        if (root) menuRoot = true
        panel(title) {
            message?.let { note(it.toString()) }
            entries.forEachIndexed { i, (label, action) ->
                val button = button(label) {
                    val depth = panels.size
                    action()
                    if (panels.size == depth) activity.closeDrawer()
                }
                icons?.getOrNull(i)?.let { icon ->
                    button.setCompoundDrawablesRelative(icon, null, null, null)
                    button.compoundDrawablePadding = icon.bounds.width() / 2
                }
            }
        }
    }

    /** For the activity: a page of choices in the open drawer. */
    fun pick(title: CharSequence, entries: List<Pair<CharSequence, () -> Unit>>) = panel(title, entries)

    private var picturePage: Panel? = null

    val showsPictures get() = isOpen && picturePage != null && panels.lastOrNull() === picturePage

    /** For the activity: pictures, two in a row, and arrows to the pages before and after. Turning a page replaces the one shown. */
    fun pictures(pictures: List<Pair<Drawable, String>>, previous: (() -> Unit)?, next: (() -> Unit)?, root: Boolean, pick: (Int) -> Unit) {
        if (root) menuRoot = true
        val turned = showsPictures
        val title = activity.getString(R.string.picture)
        val page = Panel({ title }, if (turned) panels.removeAt(panels.lastIndex).returnTo else items.indexOfChild(items.focusedChild)) {
            pictures.withIndex().chunked(PICTURES_IN_ROW).forEach { row ->
                tiles(row.map { (i, picture) -> tile(picture.first, picture.second) { pick(i); activity.closeDrawer() } }, PICTURE_HEIGHT)
            }
            if (previous != null || next != null) tiles(listOf(
                previous?.let { arrow(R.string.previous_page, back = true, it) }, next?.let { arrow(R.string.next_page, back = false, it) },
            ), 48)
        }
        picturePage = page
        panels += page
        build()
        focus(1)
    }

    /** A row of equal parts; null leaves its part empty. */
    private fun tiles(views: List<View?>, height: Int) {
        val density = activity.resources.displayMetrics.density
        val gap = (8 * density).toInt()
        val row = LinearLayout(activity)
        for (i in 0 until PICTURES_IN_ROW) row.addView(views.getOrNull(i) ?: View(activity),
            LinearLayout.LayoutParams(0, (height * density).toInt(), 1f).apply { if (i > 0) marginStart = gap })
        items.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = gap })
    }

    private fun tile(picture: Drawable?, name: String, click: () -> Unit) = ImageView(activity).also {
        val pad = (4 * activity.resources.displayMetrics.density).toInt()
        it.id = View.generateViewId()
        it.isFocusable = true
        it.setOnClickListener { click() }
        it.contentDescription = name
        it.background = focusBackground()
        it.setPadding(pad, pad, pad, pad)
        it.scaleType = ImageView.ScaleType.FIT_XY
        it.setImageDrawable(picture)
    }

    private fun arrow(label: Int, back: Boolean, click: () -> Unit) =
        tile(activity.getDrawable(R.drawable.ic_row_back), activity.getString(label), click).also {
            it.scaleType = ImageView.ScaleType.CENTER
            it.scaleX = if (back != rtl) 1f else -1f // the icon points left
        }

    private fun fill() {
        page?.let(::title)
        when (page) {
            null -> {
                GROUPS.forEach { (group, icon) -> item(group, icon) { page = group; build(); focus(1) } }
            }
            R.string.all_apps -> {
                item(R.string.categories) { categories() }
                item(R.string.hidden_apps, value = "${activity.layout.apps.count { it.isHidden }}") { hiddenApps() }
                toggle(R.string.auto_add, prefs.autoAddNewApps) { on ->
                    prefs.autoAddNewApps = on
                    if (on) activity.edit { data -> data.placeNewApps(data.looseApps().map { it.packageName }) }
                }
                toggle(R.string.show_category_count, prefs.showCategoryCount) { prefs.showCategoryCount = it }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val on = prefs.showContinueWatching && canReadWatchNext(activity)
                    toggle(R.string.continue_watching, on) { wanted ->
                        prefs.showContinueWatching = wanted
                        if (wanted && !canReadWatchNext(activity)) {
                            activity.requestWatchAccess()
                        } else {
                            activity.loadWatching()
                        }
                    }
                    if (on) sub(R.string.continue_watching_options)
                }
            }
            R.string.continue_watching_options -> continueWatching()
            R.string.appearance -> {
                setting(R.string.theme, THEME_NAMES.map { (v, l) -> v to activity.getString(l) }, prefs.theme) { prefs.theme = it; activity.restyle() }
                item(R.string.accent) { colorPage() }.compoundDrawablesRelative[0]?.setTint(cardStyle(prefs).accent)
                item(R.string.background, value = if (hasPicture()) null else (BACKDROPS.find { it.id == prefs.gradientId } ?: BACKDROPS.first()).name) { background() }
                toggle(R.string.time_wallpaper, prefs.timeBasedWallpaper) { prefs.timeBasedWallpaper = it }
                if (prefs.timeBasedWallpaper) {
                    item(R.string.pick_day_wallpaper) { activity.pickPicture("wallpaper_day") }
                    item(R.string.pick_night_wallpaper) { activity.pickPicture("wallpaper_night") }
                }
                toggle(R.string.apps_at_bottom, prefs.appsAtBottom) { prefs.appsAtBottom = it }
                toggle(R.string.app_names, prefs.showAppNames) { prefs.showAppNames = it }
                toggle(R.string.category_titles, prefs.showCategoryTitles) { prefs.showCategoryTitles = it }
                setting(R.string.icon_opacity, listOf(100, 80, 60, 40, prefs.iconOpacity).distinct().sortedDescending().map { "$it" to "$it%" }, "${prefs.iconOpacity}") { prefs.iconOpacity = it.toInt(); activity.restyle() }
                sub(R.string.focus_animations)
            }
            R.string.focus_animations -> {
                toggle(R.string.highlight_animation, prefs.highlightAnimation) { prefs.highlightAnimation = it }
                toggle(R.string.selector_animation, prefs.selectorAnimation) { prefs.selectorAnimation = it }
                toggle(R.string.hide_highlight_outline, prefs.hideHighlightOutline) { prefs.hideHighlightOutline = it }
                toggle(R.string.hide_focus_shadow, prefs.hideFocusShadow) { prefs.hideFocusShadow = it }
                toggle(R.string.key_click, prefs.keyClick) { prefs.keyClick = it }
            }
            R.string.display_screensaver -> {
                item(R.string.screensaver_now) { activity.startActivity(Intent(activity, OledScreensaverActivity::class.java)) }
                item(R.string.screensaver_settings) {
                    // Android TV hides this screen from the public action. Sony renamed it.
                    val tv = listOf("com.android.tv", "com.sony.dtv").map {
                        Intent(Intent.ACTION_MAIN).setClassName("com.android.tv.settings", "$it.settings.device.display.daydream.DaydreamActivity")
                    }
                    // Google TV closes that screen at once and has its own, which in turn closes at once on Android TV
                    // and never finishes loading without the Ambient Mode app.
                    val google = listOf(Intent("com.google.android.tv.settings.ambient"))
                        .filter { activity.packageManager.hasSystemFeature("com.google.android.feature.AMATI_EXPERIENCE") &&
                            runCatching { activity.packageManager.getApplicationInfo("com.google.android.apps.tv.dreamx", 0).enabled }.getOrDefault(false) }
                    activity.tryStart(*(google + tv).toTypedArray(), Intent(Settings.ACTION_DREAM_SETTINGS), Intent(Settings.ACTION_DISPLAY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                }
                val styles = listOf("minimal" to R.string.style_minimal, "bold" to R.string.style_bold, "retro" to R.string.style_retro,
                    "elegant" to R.string.style_elegant)
                setting(R.string.screensaver_clock_style, styles.map { (v, l) -> v to activity.getString(l) }, prefs.screensaverClockStyle) { prefs.screensaverClockStyle = it }
                setting(R.string.clock_size, SCREENSAVER_SIZES.map { "$it" to "$it%" }, "${prefs.screensaverClockSize}") { prefs.screensaverClockSize = it.toInt() }
                val animations = listOf("bounce" to R.string.animation_bounce, "fade" to R.string.animation_fade, "scatter" to R.string.animation_scatter)
                setting(R.string.screensaver_animation, animations.map { (v, l) -> v to activity.getString(l) }, prefs.screensaverAnimation) { prefs.screensaverAnimation = it }
            }
            R.string.status_bar -> {
                sub(R.string.time_heading)
                sub(R.string.weather)
                sub(R.string.data_usage)
                toggle(R.string.network_indicator, prefs.showNetwork) { prefs.showNetwork = it }
                toggle(R.string.inputs, prefs.showInputs) { prefs.showInputs = it }
                toggle(R.string.notification_bell, prefs.showNotifications) { prefs.showNotifications = it }
                if (prefs.showNotifications) toggle(R.string.auto_hide_notification_bell, prefs.autoHideNotifications) { prefs.autoHideNotifications = it }
                toggle(R.string.auto_hide_status_bar, prefs.autoHideStatusBar) { prefs.autoHideStatusBar = it }
            }
            R.string.time_heading -> {
                toggle(R.string.show_clock, prefs.showTime) { prefs.showTime = it }
                toggle(R.string.show_date, prefs.showDate) { prefs.showDate = it }
                item(R.string.date_time_format, value = "${sample(prefs.dateFormat)}   ${sample(prefs.timeFormat)}") { dateTimePage() }
                setting(R.string.clock_size, CLOCK_SIZES.map { "$it" to "$it" }, "${prefs.clockSize}") { prefs.clockSize = it.toInt(); activity.restyle() }
            }
            R.string.data_usage -> {
                toggle(R.string.data_usage, prefs.showData) { prefs.showData = it }
                setting(R.string.data_usage_period, listOf("daily" to R.string.daily, "weekly" to R.string.weekly, "monthly" to R.string.monthly)
                    .map { (v, l) -> v to activity.getString(l) }, prefs.dataPeriod) { prefs.dataPeriod = it; activity.restyle() }
                toggle(R.string.network_speed, prefs.showNetworkSpeed) { prefs.showNetworkSpeed = it }
            }
            R.string.weather -> {
                toggle(R.string.weather, prefs.showWeather) { prefs.showWeather = it }
                if (prefs.showWeather) {
                    toggle(R.string.show_weather_warnings, prefs.showWeatherWarnings) { prefs.showWeatherWarnings = it }
                    val unit = activity.getString(if (prefs.fahrenheit) R.string.fahrenheit else R.string.celsius)
                    item(R.string.temperature_unit, value = unit) {
                        prefs.fahrenheit = !prefs.fahrenheit
                        activity.restyle()
                        refresh()
                    }
                    item(R.string.weather_location, value = prefs.place?.name ?: activity.getString(R.string.not_set)) {
                        askName(activity.getString(R.string.weather_location), "") { searchWeatherPlace(it) }
                    }
                    if (WeatherReceiver.latest(activity) == null && prefs.place == null) hint(R.string.breezy_weather_setup_hint)
                }
            }
            R.string.notifications_group -> {
                val state = activity.getString(if (NotificationService.instance != null) R.string.access_granted else R.string.permission_required)
                item(R.string.notification_access, value = state) {
                    activity.tryStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                val blocked = prefs.blockedNotificationPackages
                if (blocked.isNotEmpty()) {
                    item(R.string.blocked_notification_apps) {
                        panel(activity.getString(R.string.blocked_notification_apps), blocked.map { name ->
                            appLabel(name) to { prefs.blockNotifications(name, false); activity.restyle() }
                        })
                    }
                    item(R.string.unblock_all) { prefs.unblockAllNotifications(); activity.restyle(); build(); focus(1) }
                }
                toggle(R.string.hide_persistent, prefs.hidePersistentNotifications) { prefs.hidePersistentNotifications = it }
            }
            R.string.system -> {
                val names = LANGUAGES.map { tag -> Locale.forLanguageTag(tag).let { tag to it.getDisplayName(it).replaceFirstChar(Char::uppercase) } }
                setting(R.string.app_language, listOf("" to activity.getString(R.string.system_default)) + names, prefs.appLanguage) {
                    prefs.appLanguage = it
                    activity.recreate()
                }
                setting(R.string.back_action, listOf("" to R.string.back_nothing, "CLOCK" to R.string.back_clock, "SCREENSAVER" to R.string.back_screensaver,
                    "BACKGROUND" to R.string.back_previous_app)
                    .map { (v, l) -> v to activity.getString(l) }, prefs.backAction) { prefs.backAction = it }
                switchRow(R.string.set_default_launcher, activity.isDefaultLauncher()) {
                    // Only Android can change it. Some TVs miss the first screen or the first two.
                    activity.tryStart(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), Intent(Settings.ACTION_SETTINGS))
                }
                switchRow(R.string.home_fix, homeFixOn()) { openHomeFix() }
                toggle(R.string.start_on_boot, prefs.startOnBoot) { prefs.startOnBoot = it }
                if (prefs.startOnBoot && bootBlocked()) hint(R.string.start_on_boot_hint)
                item(R.string.android_settings) { activity.tryStart(Intent(Settings.ACTION_SETTINGS)) }
                item(R.string.check_updates, value = "v${activity.packageManager.getPackageInfo(activity.packageName, 0).versionName}") { checkUpdates() }
                item(R.string.about) { about() }
            }
            R.string.backup_restore -> {
                item(R.string.export_backup) { export() }
                item(R.string.restore_backup) { activity.pickBackup() }
            }
        }
    }

    /** Redraws after the user returns from an Android settings screen. */
    fun refresh() {
        if (!isOpen) return
        val index = items.indexOfChild(items.focusedChild)
        build()
        focus(index)
    }

    private fun appLabel(name: String) = activity.packageManager.let { pm ->
        runCatching { pm.getApplicationInfo(name, 0).loadLabel(pm).toString() }.getOrDefault(name)
    }

    /** Android 10 and later let nothing open from the background, except for the home app or with the Home fix. */
    private fun bootBlocked() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !homeFixOn() && !activity.isDefaultLauncher()

    private fun homeFixOn() = (activity.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager)
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any {
            it.resolveInfo.serviceInfo.packageName == activity.packageName &&
                it.resolveInfo.serviceInfo.name == LauncherAccessibilityService::class.java.name
        }

    private fun openHomeFix() {
        try {
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            // Some TVs have no accessibility screen: show the adb way.
            val service = "${activity.packageName}/${LauncherAccessibilityService::class.java.name}"
            panel(activity.getString(R.string.home_fix)) {
                note(
                    "adb shell settings put secure enabled_accessibility_services $service\n" +
                        "adb shell settings put secure accessibility_enabled 1"
                )
            }
        }
    }

    private fun title(label: Int) = title(activity.getString(label))

    private fun title(label: CharSequence) = TextView(activity).also {
        it.text = label
        it.setTextColor(Color.WHITE)
        it.textSize = 20f
        it.setPadding(0, 0, 0, (8 * activity.resources.displayMetrics.density).toInt())
        items.addView(it)
    }

    /** Belongs to the rows around it: level with their text. */
    private fun hint(label: Int) = note(activity.getString(label)).also {
        val pad = (16 * activity.resources.displayMetrics.density).toInt()
        it.setPadding(pad, pad / 2, pad, pad / 4)
    }

    private fun note(text: CharSequence) = TextView(activity).also {
        it.text = text
        it.setTextColor(0xB3FFFFFF.toInt())
        it.textSize = 14f
        it.setPadding(0, 0, 0, (8 * activity.resources.displayMetrics.density).toInt())
        items.addView(it)
    }

    /** Closes the top [count] pages and redraws the one below. */
    private fun closeTop(count: Int = 1) {
        var returnTo = 0
        repeat(count.coerceAtMost(panels.size)) { returnTo = panels.removeAt(panels.lastIndex).returnTo }
        build()
        focus(returnTo)
    }

    private var updateText: TextView? = null
    private var updateStatus: CharSequence = ""
    private var updateRelease: Release? = null

    private fun setUpdateStatus(text: CharSequence, speak: Boolean = true) {
        updateStatus = text
        updateText?.accessibilityLiveRegion = if (speak) View.ACCESSIBILITY_LIVE_REGION_POLITE else View.ACCESSIBILITY_LIVE_REGION_NONE
        updateText?.text = text
    }

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    private fun checkUpdates() {
        // One check and one download at a time: opening the page again shows how far it is.
        val busy = checkJob?.isActive == true || downloadJob?.isActive == true
        if (!busy) {
            updateRelease = null
            updateStatus = activity.getString(R.string.checking_updates)
        }
        panel(activity.getString(R.string.check_updates)) {
            updateText = note(updateStatus)
            updateRelease?.let { release ->
                item(R.string.download_install, value = release.version) { downloadAndInstall(release) }
            }
        }
        if (busy) return
        checkJob = activity.scope.launch {
            val release = withContext((activity.application as LtvApp).netDispatcher) { latestRelease() }
            val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()
            when {
                release == null -> setUpdateStatus(activity.getString(R.string.update_failed))
                !isNewer(release.version, current) -> setUpdateStatus(activity.getString(R.string.up_to_date))
                else -> {
                    updateRelease = release
                    setUpdateStatus(activity.getString(R.string.update_available, release.version))
                    if (isOpen && updateText?.isAttachedToWindow == true) { build(); focus(1) }
                }
            }
        }
    }

    private fun downloadAndInstall(release: Release) {
        if (downloadJob?.isActive == true) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            setUpdateStatus(activity.getString(R.string.allow_installs))
            activity.tryStart(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${activity.packageName}"))
            )
            return
        }
        downloadJob = activity.scope.launch {
            val file = withContext((activity.application as LtvApp).netDispatcher) {
                download(activity, release) { percent ->
                    activity.runOnUiThread { setUpdateStatus(activity.getString(R.string.downloading, percent), speak = false) }
                }
            }
            if (file == null) setUpdateStatus(activity.getString(R.string.update_failed)) else activity.tryStart(installIntent(activity, file))
        }
    }

    private fun whatsNew() {
        val notes = activity.whatsNewNotes() ?: return toast(activity.getString(R.string.cannot_open))
        panel(activity.getString(R.string.whats_new)) { note(notes.joinToString("\n") { "•  $it" }) }
    }

    /** The row that opened the current sub-page. */
    private var subRow = 1

    private fun sub(label: Int, value: CharSequence? = null) = item(label, value = value) { subRow = items.indexOfChild(items.focusedChild); page = label; build(); focus(1) }

    private fun item(label: Int, icon: Int? = ROW_ICONS[label], value: CharSequence? = null, action: () -> Unit) =
        button(withValue(activity.getString(label), value), action).also { b -> icon?.let { b.icon(it) } }

    /** The current value goes below the label, smaller and dimmer. */
    private fun withValue(label: CharSequence, value: CharSequence?): CharSequence = if (value.isNullOrEmpty()) label else
        SpannableStringBuilder(label).append("\n").append(value).apply {
            setSpan(RelativeSizeSpan(0.86f), label.length, length, 0)
            setSpan(ForegroundColorSpan(0xB3FFFFFF.toInt()), label.length, length, 0)
        }

    /** Marks the option in use. The others are indented, so that all the labels line up. */
    private fun Button.tick(current: Boolean) {
        isSelected = current // announced by TalkBack
        if (current) icon(R.drawable.ic_row_check)
        else setPaddingRelative(paddingStart + (36 * resources.displayMetrics.density).toInt(), paddingTop, paddingEnd, paddingBottom)
    }

    /** An icon at the start of the row, with the text after it. */
    private fun TextView.icon(res: Int) {
        val size = (24 * activity.resources.displayMetrics.density).toInt()
        val d = activity.getDrawable(res)!!.mutate().apply { setBounds(0, 0, size, size) }
        setCompoundDrawablesRelative(d, null, null, null)
        compoundDrawablePadding = size / 2
    }

    private fun button(label: CharSequence, action: () -> Unit) = Button(activity).also {
        it.text = label
        it.isAllCaps = false
        it.id = View.generateViewId()
        it.setOnClickListener { action() }
        it.background = focusBackground()
        it.setTextColor(Color.WHITE)
        // Same font, height and inset as the switch rows.
        val density = activity.resources.displayMetrics.density
        val pad = (16 * density).toInt()
        it.typeface = Typeface.DEFAULT
        it.minimumHeight = (56 * density).toInt()
        it.setPadding(pad, pad / 2, pad, pad / 2)
        it.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        it.textAlignment = View.TEXT_ALIGNMENT_VIEW_START // else a Latin value under an Arabic label goes to the other edge
        val gap = (4 * density).toInt()
        items.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = gap })
    }

    private fun focusBackground(): StateListDrawable {
        val density = activity.resources.displayMetrics.density
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), focusedBox(cardStyle(prefs).accent, density))
            addState(intArrayOf(), GradientDrawable().apply {
                cornerRadius = 8 * density
                setColor(0xFF2A2A2A.toInt())
            })
        }
    }

    private fun toggle(label: Int, on: Boolean, set: (Boolean) -> Unit) = switchRow(label, on) {
        set(!on)
        activity.restyle()
        rebuildKeepingFocus()
    }

    /** An On/Off setting as a labelled switch in the accent colour. */
    private fun switchRow(label: Int, on: Boolean, click: () -> Unit) = LinearLayout(activity).also {
        val density = activity.resources.displayMetrics.density
        val pad = (16 * density).toInt()
        it.orientation = LinearLayout.HORIZONTAL
        it.gravity = Gravity.CENTER_VERTICAL
        it.id = View.generateViewId()
        it.isFocusable = true
        it.isClickable = true
        it.background = focusBackground()
        it.minimumHeight = (56 * density).toInt()
        it.setPadding(pad, pad / 2, pad, pad / 2)
        it.addView(TextView(activity).apply { text = activity.getString(label); setTextColor(Color.WHITE); textSize = 14f; gravity = Gravity.CENTER_VERTICAL; ROW_ICONS[label]?.let { icon(it) } },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = pad })
        it.addView(PillSwitch(activity, on, cardStyle(prefs).accent))
        it.setOnClickListener { click() }
        it.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.isCheckable = true
                info.isChecked = on
            }
        }
        items.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = (4 * density).toInt() })
    }

    /** A row that shows its current value and opens the options for it. */
    private fun setting(label: Int, options: List<Pair<String, String>>, current: String, set: (String) -> Unit) =
        item(label, value = options.find { it.first == current }?.second) { choice(label, options, current, set) }

    /** A page of options with the current one ticked. */
    private fun choice(title: Int, options: List<Pair<String, String>>, current: String, set: (String) -> Unit) =
        choice(activity.getString(title), options.map { (value, label) -> label to { set(value) } }, options.indexOfFirst { it.first == current })

    /** [current] is the index of the option in use, -1 for none. */
    private fun choice(title: CharSequence, options: List<Pair<CharSequence, () -> Unit>>, current: Int) {
        list(title, options, current)
        focus(current + 1)
    }

    private fun sample(pattern: String) = runCatching { SimpleDateFormat(pattern, activity.locale).format(Date()) }.getOrDefault(pattern) // a restored backup can hold any text

    private fun dateTimePage() = panel(activity.getString(R.string.date_time_format)) {
        fun option(pattern: String, current: String, set: () -> Unit) =
            button(sample(pattern)) { set(); activity.restyle(); rebuildKeepingFocus() }.tick(pattern == current)
        hint(R.string.show_date)
        DATE_FORMATS.forEach { option(it, prefs.dateFormat) { prefs.dateFormat = it } }
        hint(R.string.time_heading)
        TIME_FORMATS.forEach { option(it, prefs.timeFormat) { prefs.timeFormat = it } }
    }

    private fun rebuildKeepingFocus() {
        val index = items.indexOfChild(items.focusedChild)
        build()
        items.getChildAt(index)?.requestFocus()
    }

    private var pendingAccent: FloatArray? = null

    /** Saves and applies a colour picked with the sliders. Restyling redraws the whole home screen, so it waits until the page or drawer closes. */
    fun applyAccent() {
        val hsv = pendingAccent ?: return
        pendingAccent = null
        prefs.accentColor = "%06X".format(Color.HSVToColor(hsv) and 0xFFFFFF)
        activity.restyle()
    }

    private fun colorPage() = panel(activity.getString(R.string.accent)) {
        val hsv = FloatArray(3).also { Color.colorToHSV(cardStyle(prefs).accent, it) }
        val density = activity.resources.displayMetrics.density
        val swatch = View(activity).apply {
            background = GradientDrawable().apply { cornerRadius = 8 * density; setColor(Color.HSVToColor(hsv)) }
        }
        items.addView(swatch, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (40 * density).toInt())
            .apply { topMargin = (8 * density).toInt() })
        val bars = ArrayList<GradientSlider>()
        fun slider(label: Int, max: Int, step: Int, index: Int, scale: Float, colors: () -> IntArray) {
            hint(label)
            val bar = GradientSlider(activity, max, step, (hsv[index] * scale).toInt(), colors) { progress ->
                hsv[index] = progress / scale
                if (index == 0 && hsv[1] == 0f) { // white and greys have no hue: without this the slider would do nothing
                    hsv[1] = 1f
                    bars[1].progress = 100
                }
                (swatch.background as GradientDrawable).setColor(Color.HSVToColor(hsv))
                bars.forEach(View::invalidate)
                pendingAccent = hsv
            }
            bar.id = View.generateViewId()
            bar.contentDescription = activity.getString(label)
            bar.background = focusBackground()
            bars += bar
            items.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (40 * density).toInt()))
        }
        slider(R.string.hue, 360, 5, 0, 1f) { IntArray(7) { Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f)) } }
        slider(R.string.saturation, 100, 2, 1, 100f) {
            intArrayOf(Color.HSVToColor(floatArrayOf(hsv[0], 0f, hsv[2])), Color.HSVToColor(floatArrayOf(hsv[0], 1f, hsv[2])))
        }
        slider(R.string.brightness, 100, 2, 2, 100f) {
            intArrayOf(Color.BLACK, Color.HSVToColor(floatArrayOf(hsv[0], hsv[1], 1f)))
        }
    }

    private fun hasPicture() = (activity.application as LtvApp).wallpaper.exists(prefs.timeBasedWallpaper)

    private fun background() {
        val picture = activity.getString(R.string.picture) to { activity.pickPicture("wallpaper") }
        choice(activity.getString(R.string.background),
            listOf<Pair<CharSequence, () -> Unit>>(picture) +
                BACKDROPS.map { backdrop -> backdrop.name to { activity.setBackdrop(backdrop.id) } },
            if (hasPicture()) 0 else BACKDROPS.indexOfFirst { it.id == prefs.gradientId }.coerceAtLeast(0) + 1)
    }

    private fun categories() = panel(activity.getString(R.string.categories)) {
        val add = activity.getString(R.string.add_category)
        item(R.string.add_category) { askName(add, "") { name -> activity.edit { it.addCategory(name) } } }
        item(R.string.add_spacer) { pickSpacerHeight(activity.getString(R.string.add_spacer)) { h -> activity.edit { it.addSpacer(h) } } }
        val firstRow = items.childCount
        activity.layout.editorRows().forEach { row ->
            when (row) {
                is HomeRow.Apps -> button(row.category.shownName(activity)) { editCategory(row.category) }.icon(R.drawable.ic_row_folder)
                is HomeRow.Gap -> button(withValue(activity.getString(R.string.spacer), "${row.spacer.heightDp} dp")) { editSpacer(row.spacer) }.icon(R.drawable.ic_row_sort)
                HomeRow.Clock, is HomeRow.Watch -> Unit
            }
        }
        (items.getChildAt(firstRow)?.layoutParams as? LinearLayout.LayoutParams)?.topMargin = (16 * activity.resources.displayMetrics.density).toInt()
    }

    /** Where a row is on the home screen, and the two rows that move it. The page stays open, to move it further. */
    private fun moveRows(isThis: (HomeRow) -> Boolean, move: (LayoutData, Int) -> LayoutData) {
        val rows = activity.layout.editorRows()
        item(R.string.move_up, value = "${rows.indexOfFirst(isThis) + 1} / ${rows.size}") { activity.edit { move(it, -1) } }
        item(R.string.move_down) { activity.edit { move(it, 1) } }
    }

    private fun pickSpacerHeight(title: String, current: Int? = null, set: (Int) -> Unit) =
        choice(title, SPACER_HEIGHTS.map { "$it dp" to { set(it) } }, SPACER_HEIGHTS.indexOf(current))

    private fun editSpacer(spacer: Spacer) = panel(activity.getString(R.string.spacer)) {
        val height = activity.layout.spacers.find { it.id == spacer.id }?.heightDp ?: spacer.heightDp
        item(R.string.height, value = "$height dp") {
            pickSpacerHeight(activity.getString(R.string.height), height) { h -> activity.edit { it.updateSpacer(spacer.id, h) } }
        }
        moveRows({ it is HomeRow.Gap && it.spacer.id == spacer.id }) { data, step -> data.moveSpacer(spacer.id, step) }
        item(R.string.delete) { closeTop(); activity.edit { it.removeSpacer(spacer.id) } }
    }

    private fun editCategory(opened: Category) {
        fun label(id: Int) = activity.getString(id)
        fun now() = activity.layout.categories.find { it.id == opened.id } ?: opened // this page stays open after a change
        fun update(change: Category.() -> Category) = activity.edit { data -> data.categories.find { it.id == opened.id }?.let { data.updateCategory(it.change()) } ?: data }
        panel({ now().shownName(activity) }) {
            val category = now()
            val name = category.shownName(activity)
            val grid = category.layoutMode == LayoutMode.GRID
            item(R.string.rename) { askName(label(R.string.rename), name) { new -> if (new != name) update { copy(name = new) } } }
            moveRows({ it is HomeRow.Apps && it.category.id == category.id }) { data, step -> data.moveCategory(category.id, step) }
            item(if (grid) R.string.show_as_row else R.string.show_as_grid) { update { copy(layoutMode = if (grid) LayoutMode.ROW else LayoutMode.GRID) } }
            val size = if (grid) category.columnsCount else category.rowHeightDp
            val unit = if (grid) "" else " dp"
            item(R.string.size, value = "$size$unit") {
                val sizes = if (grid) (4..8).toList() else listOf(80, 93, 100, 110, 130, 150, 180)
                choice(label(R.string.size), sizes.map { "$it$unit" to { update { if (grid) copy(columnsCount = it) else copy(rowHeightDp = it) } } }, sizes.indexOf(size))
            }
            val sorts = listOf(R.string.sort_manual, R.string.sort_name, R.string.sort_recent)
            item(R.string.sort, value = label(sorts[category.sortMode.ordinal])) {
                choice(label(R.string.sort), SortMode.entries.mapIndexed { i, mode -> label(sorts[i]) to { update { copy(sortMode = mode) } } }, category.sortMode.ordinal)
            }
            item(R.string.delete) {
                panel(name) {
                    note(activity.getString(R.string.delete_confirm, name))
                    item(R.string.delete, icon = null) { closeTop(2); activity.edit { it.removeCategory(category.id) } }
                    item(android.R.string.cancel) { closeTop() }
                }
            }
        }
    }

    private fun askName(title: String, current: String, save: (String) -> Unit) = panel(title) {
        val input = EditText(activity).apply {
            id = View.generateViewId()
            setText(current)
            hint = title // names the field for TalkBack
            setHintTextColor(0xB3FFFFFF.toInt())
            isSingleLine = true
            setTextColor(Color.WHITE)
            background = focusBackground()
            val pad = (16 * resources.displayMetrics.density).toInt() // as the buttons
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        items.addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        item(android.R.string.ok) {
            val name = input.text.toString().trim()
            closeTop()
            if (name.isNotEmpty()) save(name)
        }
        item(android.R.string.cancel) { closeTop() }
    }

    private var searchJob: Job? = null

    private fun searchWeatherPlace(query: String) {
        val from = page
        val top = panels.lastOrNull()
        searchJob?.cancel() // only the last search may answer
        searchJob = activity.scope.launch {
            val found = withContext((activity.application as LtvApp).netDispatcher) { searchPlaces(query) }
            if (!isOpen || page != from || panels.lastOrNull() !== top) return@launch // the user went on: do not cover their page
            panel(activity.getString(R.string.weather_location)) {
                if (found.isEmpty()) note(activity.getString(R.string.no_results))
                found.forEach { place ->
                    button(place.name) { prefs.place = place; WeatherReceiver.clear(activity); closeTop(); activity.restyle(); refresh() }
                }
            }
        }
    }

    private fun continueWatching() {
        fun label(id: Int) = activity.getString(id)
        fun pick(title: Int, options: List<Pair<String, Int>>, current: Int, set: (Int) -> Unit) =
            setting(title, options.map { (name, value) -> "$value" to name }, "$current") { set(it.toInt()); activity.restyle() }
        pick(R.string.card_size, listOf(80, 90, 100, 110, 120, 130, 135, 140, 150, 160, 170).map { "$it dp" to it }, prefs.watchCardHeight) { prefs.watchCardHeight = it }
        pick(R.string.max_items, listOf(5, 10, 15, 20).map { "$it" to it } + (label(R.string.unlimited) to 0), prefs.watchMax) { prefs.watchMax = it }
        pick(R.string.hide_nearly_finished, listOf(label(R.string.off) to 0) + listOf(80, 90, 95).map { "$it%" to it }, prefs.watchHideAt) { prefs.watchHideAt = it }
        val names = activity.rowNames()
        val entries = names.mapIndexed { i, name -> "${label(R.string.before)} $name" to i } + (label(R.string.at_end) to Int.MAX_VALUE) // stays last when rows are added
        pick(R.string.row_position, entries, prefs.watchOrder.let { if (it >= names.size) Int.MAX_VALUE else it.coerceAtLeast(0) }) { prefs.watchOrder = it }
        toggle(R.string.playback_progress, prefs.watchProgress) { prefs.watchProgress = it }
        toggle(R.string.playback_percentage, prefs.watchPercentage) { prefs.watchPercentage = it }
        toggle(R.string.video_details, prefs.watchDescription) { prefs.watchDescription = it }
        val blocked = prefs.hiddenWatchPackages
        if (blocked.isNotEmpty()) item(R.string.hidden_apps) {
            panel(label(R.string.hidden_apps), blocked.sortedBy { appLabel(it).lowercase() }.map { name ->
                appLabel(name) to { prefs.unblockWatchPackage(name); activity.restyle(); refresh() }
            })
        }
        if (prefs.hiddenWatchIds.isNotEmpty()) item(R.string.restore_hidden_programs) {
            prefs.hiddenWatchIds = emptySet()
            activity.restyle()
            refresh()
            toast(label(R.string.programs_restored))
        }
    }

    private fun about() {
        fun link(label: String, url: String): Pair<CharSequence, () -> Unit> =
            label to { activity.tryStart(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val entries = listOf(
            link("GitHub", "https://github.com/LeanBitLab/L2TvLauncher"),
            link(activity.getString(R.string.website), "https://leanbitlab.github.io/LeanBitLab/"),
            link("Telegram (@LeanBitLab)", "https://t.me/LeanBitLab"),
            link("Reddit (r/LeanBitLab_)", "https://www.reddit.com/r/LeanBitLab_/"),
            link("Discord", "https://discord.gg/StrXS7PZqm"),
            link("X (@LeanBitLab)", "https://x.com/LeanBitLab"),
            link("YouTube (@LeanBitLab)", "https://www.youtube.com/@LeanBitLab"),
        )
        panel("${activity.getString(R.string.app_name)} v${info.versionName}") {
            note(activity.getString(R.string.about_text))
            item(R.string.whats_new) { whatsNew() }
            item(R.string.links) { panel(activity.getString(R.string.links), entries) }
            item(R.string.support_us) { supportUs() }
        }
    }

    fun supportUs() = panel(activity.getString(R.string.support_us)) {
        button("Open Collective") { donate("Open Collective", "https://opencollective.com/leanbitlab-org", R.drawable.qr_open_collective) }
        button("GitHub Sponsors") { donate("GitHub Sponsors", "https://github.com/sponsors/LeanBitLab", R.drawable.qr_github_sponsors) }
    }

    /** Few TVs have a browser, so the page also comes as a code for the phone. The pictures hold the same address as [url]. */
    private fun donate(name: String, url: String, code: Int) = panel(name) {
        note(url)
        val size = (180 * activity.resources.displayMetrics.density).toInt()
        items.addView(ImageView(activity).also {
            it.setImageResource(code)
            it.drawable.isFilterBitmap = false // one pixel per square: keep the edges sharp
        }, LinearLayout.LayoutParams(size, size))
        button(activity.getString(R.string.open)) { activity.tryStart(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    }

    /** Built from the layout each time, so an app shown again leaves the list. */
    private fun hiddenApps() = panel(activity.getString(R.string.hidden_apps)) {
        val hidden = activity.layout.apps.filter { it.isHidden }
        if (hidden.isEmpty()) note(activity.getString(R.string.no_hidden_apps))
        hidden.forEach { app ->
            val name = app.packageName
            button(app.displayName) {
                panel(app.displayName, listOf(
                    activity.getString(R.string.open) to { activity.closeDrawer(); activity.open(app) },
                    activity.getString(R.string.unhide) to { activity.edit { data -> data.updateApp(name) { it.copy(isHidden = false) } } },
                    activity.getString(R.string.app_info) to { activity.appInfo(name) },
                    activity.getString(R.string.uninstall) to { activity.uninstall(name) },
                ))
            }
        }
    }

    private fun export() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "ltv_backup_$stamp.json"
        val create = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, name)
        // Many TVs have no file picker: save into the app's own folder.
        if (!activity.startPicker(create, REQUEST_EXPORT)) activity.export(File(activity.backupDir(), name))
    }

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
