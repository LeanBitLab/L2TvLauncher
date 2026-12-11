package com.leanbitlab.ltvl.ui

import com.leanbitlab.ltvl.data.canReadWatchNext
import com.leanbitlab.ltvl.data.WATCH_PERMISSION
import android.os.Build
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.leanbitlab.ltvL.LauncherAccessibilityService
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.data.CategoryKind
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.data.SortMode
import com.leanbitlab.ltvl.data.addCategory
import com.leanbitlab.ltvl.data.moveCategory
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
import com.leanbitlab.ltvl.system.WeatherReceiver
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ACCENTS = linkedMapOf(
    "Purple" to "7C4DFF", "Teal" to "00BFA5", "Blue" to "2979FF", "Orange" to "FF6D00", "Pink" to "F50057",
    "Green" to "00C853", "White" to "FFFFFF", "Yellow" to "FFD600", "Red" to "D50000", "Cyan" to "00E5FF",
    "Indigo" to "536DFE", "Lime" to "AEEA00", "Amber" to "FFAB00", "Rose" to "FF4081", "Ice blue" to "80D8FF",
)

private val SPACER_HEIGHTS = listOf(10, 20, 30, 40, 50, 75, 100, 150)

private val GROUPS = listOf(R.string.all_apps, R.string.appearance, R.string.status_bar, R.string.system, R.string.backup_restore)

class SettingsDrawer(private val activity: LauncherActivity, val root: ViewGroup) {
    private val prefs = (activity.application as LtvApp).prefs
    private val items = root.findViewById<ViewGroup>(R.id.drawer_items)

    val isOpen get() = root.visibility == View.VISIBLE

    /** The group being shown; null is the top level. */
    private var page: Int? = null

    fun open() {
        root.visibility = View.VISIBLE
        page = null
        build()
        focus(0)
    }

    /** Leaves a group for the top level. False if already there. */
    fun back(): Boolean {
        val from = page ?: return false
        if (from == R.string.continue_watching_options) {
            page = R.string.all_apps
            build()
            focus(1)
            return true
        }
        page = null
        build()
        focus(GROUPS.indexOf(from))
        return true
    }

    private fun focus(index: Int) {
        // The title above a group's entries is not focusable.
        val first = if (page == null) 0 else 1
        items.getChildAt(maxOf(index, first))?.requestFocusFromTouch()
    }

    private fun build() {
        items.removeAllViews()
        page?.let(::title)
        when (page) {
            null -> {
                GROUPS.forEach { group -> item(group) { page = group; build(); focus(1) } }
                item(R.string.screensaver_now) { activity.startActivity(Intent(activity, OledScreensaverActivity::class.java)) }
            }
            R.string.all_apps -> {
                item(R.string.categories) { categories() }
                item(R.string.hidden_apps) { hiddenApps() }
                toggle(R.string.auto_add, prefs.autoAddNewApps) { prefs.autoAddNewApps = it }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val on = prefs.showContinueWatching && canReadWatchNext(activity)
                    toggle(R.string.continue_watching, on) { wanted ->
                        prefs.showContinueWatching = wanted
                        if (wanted && !canReadWatchNext(activity)) {
                            activity.requestPermissions(arrayOf(WATCH_PERMISSION), REQUEST_WATCH)
                        } else {
                            activity.loadWatching()
                        }
                    }
                    if (prefs.showContinueWatching) item(R.string.continue_watching_options) {
                        page = R.string.continue_watching_options; build(); focus(1)
                    }
                }
            }
            R.string.continue_watching_options -> continueWatching()
            R.string.appearance -> {
                item(R.string.theme) { choose(R.string.theme, THEMES.keys.toList()) { prefs.theme = it } }
                item(R.string.accent) { choose(R.string.accent, ACCENTS.keys.toList()) { prefs.accentColor = ACCENTS.getValue(it) } }
                item(R.string.background) { background() }
                toggle(R.string.time_wallpaper, prefs.timeBasedWallpaper) { prefs.timeBasedWallpaper = it }
                toggle(R.string.app_names, prefs.showAppNames) { prefs.showAppNames = it }
                toggle(R.string.category_titles, prefs.showCategoryTitles) { prefs.showCategoryTitles = it }
                toggle(R.string.highlight_animation, prefs.highlightAnimation) { prefs.highlightAnimation = it }
                toggle(R.string.selector_animation, prefs.selectorAnimation) { prefs.selectorAnimation = it }
                toggle(R.string.hide_highlight_outline, prefs.hideHighlightOutline) { prefs.hideHighlightOutline = it }
                toggle(R.string.key_click, prefs.keyClick) { prefs.keyClick = it }
            }
            R.string.status_bar -> {
                toggle(R.string.show_clock, prefs.showTime) { prefs.showTime = it }
                toggle(R.string.show_date, prefs.showDate) { prefs.showDate = it }
                toggle(R.string.clock_24h, 'H' in prefs.timeFormat) { prefs.timeFormat = if (it) "H:mm" else "h:mm a" }
                toggle(R.string.data_usage, prefs.showData) { prefs.showData = it }
                toggle(R.string.network_indicator, prefs.showNetwork) { prefs.showNetwork = it }
                toggle(R.string.inputs, prefs.showInputs) { prefs.showInputs = it }
                toggle(R.string.notification_bell, prefs.showNotifications) { prefs.showNotifications = it }
                if (prefs.showNotifications) toggle(R.string.auto_hide_notification_bell, prefs.autoHideNotifications) { prefs.autoHideNotifications = it }
                toggle(R.string.weather, prefs.showWeather) { prefs.showWeather = it }
                if (prefs.showWeather) {
                    toggle(R.string.show_weather_warnings, prefs.showWeatherWarnings) { prefs.showWeatherWarnings = it }
                    val unit = activity.getString(if (prefs.fahrenheit) R.string.fahrenheit else R.string.celsius)
                    button("${activity.getString(R.string.temperature_unit)}: $unit") {
                        prefs.fahrenheit = !prefs.fahrenheit
                        activity.restyle()
                        refresh()
                    }
                    if (WeatherReceiver.latest(activity) == null) hint(R.string.breezy_weather_setup_hint)
                }
            }
            R.string.system -> {
                val state = activity.getString(if (homeFixOn()) R.string.on else R.string.off)
                button("${activity.getString(R.string.home_fix)}: $state") { openHomeFix() }
                toggle(R.string.start_on_boot, prefs.startOnBoot) { prefs.startOnBoot = it }
                item(R.string.android_settings) { activity.tryStart(Intent(Settings.ACTION_SETTINGS)) }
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
            AlertDialog.Builder(activity)
                .setTitle(R.string.home_fix)
                .setMessage(
                    "adb shell settings put secure enabled_accessibility_services $service\n" +
                        "adb shell settings put secure accessibility_enabled 1"
                )
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun title(label: Int) = TextView(activity).also {
        it.setText(label)
        it.setTextColor(Color.WHITE)
        it.textSize = 20f
        items.addView(it)
    }

    private fun hint(label: Int) = TextView(activity).also {
        it.setText(label)
        it.setTextColor(0xB3FFFFFF.toInt())
        it.textSize = 14f
        items.addView(it)
    }

    private fun item(label: Int, action: () -> Unit) = button(activity.getString(label), action)

    private fun button(label: CharSequence, action: () -> Unit) = Button(activity).also {
        it.text = label
        it.isAllCaps = false
        it.setOnClickListener { action() }
        it.background = focusBackground()
        it.setTextColor(Color.WHITE)
        val gap = (4 * activity.resources.displayMetrics.density).toInt()
        items.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = gap })
    }

    private fun focusBackground(): StateListDrawable {
        val density = activity.resources.displayMetrics.density
        fun shape(color: Int, border: Int) = GradientDrawable().apply {
            cornerRadius = 8 * density
            setColor(color)
            setStroke((border * density).toInt(), Color.WHITE)
        }
        val accent = cardStyle(prefs).accent
        // Half-strength accent keeps white text readable on light accents.
        val tint = Color.rgb(Color.red(accent) / 2, Color.green(accent) / 2, Color.blue(accent) / 2)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), shape(tint, 2))
            addState(intArrayOf(), shape(0xFF2A2A2A.toInt(), 0))
        }
    }

    private fun toggle(label: Int, on: Boolean, set: (Boolean) -> Unit) {
        val state = activity.getString(if (on) R.string.on else R.string.off)
        button("${activity.getString(label)}: $state") {
            val index = items.indexOfChild(items.focusedChild)
            set(!on)
            activity.restyle()
            build()
            items.getChildAt(index)?.requestFocus()
        }
    }

    private fun choose(title: Int, names: List<String>, set: (String) -> Unit) =
        menu(activity, activity.getString(title), names.map { name -> name to { set(name); activity.restyle() } })

    private fun background() {
        val picture = activity.getString(R.string.picture) to {
            val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
            @Suppress("DEPRECATION")
            try {
                activity.startActivityForResult(pick, REQUEST_PICTURE)
            } catch (_: ActivityNotFoundException) {
                toast(activity.getString(R.string.cannot_open))
            }
        }
        menu(activity, activity.getString(R.string.background),
            listOf<Pair<CharSequence, () -> Unit>>(picture) +
                BACKDROPS.map { backdrop -> backdrop.name to { activity.setBackdrop(backdrop.id) } })
    }

    private fun categories() {
        val add = activity.getString(R.string.add_category)
        val addEntry: Pair<CharSequence, () -> Unit> =
            add to { askName(add, "") { name -> activity.edit { it.addCategory(name) } } }
        val spacer = activity.getString(R.string.add_spacer)
        val spacerEntry: Pair<CharSequence, () -> Unit> = spacer to { pickSpacerHeight(spacer) { h -> activity.edit { it.addSpacer(h) } } }
        val rows = activity.layout.editorRows().mapNotNull { row ->
            when (row) {
                is HomeRow.Apps -> row.category.name to { editCategory(row.category) }
                is HomeRow.Gap -> "${activity.getString(R.string.spacer)} (${row.spacer.heightDp})" to { editSpacer(row.spacer) }
                is HomeRow.Watch -> null
            }
        }
        menu(activity, activity.getString(R.string.categories), listOf(addEntry, spacerEntry) + rows)
    }

    private fun pickSpacerHeight(title: String, set: (Int) -> Unit) =
        menu(activity, title, SPACER_HEIGHTS.map { it.toString() to { set(it) } })

    private fun editSpacer(spacer: Spacer) = menu(activity, activity.getString(R.string.spacer), listOf(
        activity.getString(R.string.height) to {
            pickSpacerHeight(activity.getString(R.string.height)) { h -> activity.edit { it.updateSpacer(spacer.id, h) } }
        },
        activity.getString(R.string.move_up) to { activity.edit { it.moveSpacer(spacer.id, -1) } },
        activity.getString(R.string.move_down) to { activity.edit { it.moveSpacer(spacer.id, 1) } },
        activity.getString(R.string.delete) to { activity.edit { it.removeSpacer(spacer.id) } },
    ))

    private fun editCategory(category: Category) {
        fun label(id: Int) = activity.getString(id)
        fun update(changed: Category) = activity.edit { it.updateCategory(changed) }
        val grid = category.layoutMode == LayoutMode.GRID
        val entries = mutableListOf<Pair<CharSequence, () -> Unit>>(
            label(R.string.rename) to {
                askName(label(R.string.rename), category.name) { update(category.copy(name = it)) }
            },
            label(R.string.move_up) to { activity.edit { it.moveCategory(category.id, -1) } },
            label(R.string.move_down) to { activity.edit { it.moveCategory(category.id, 1) } },
            label(if (grid) R.string.show_as_row else R.string.show_as_grid) to {
                update(category.copy(layoutMode = if (grid) LayoutMode.ROW else LayoutMode.GRID))
            },
            label(R.string.size) to {
                val sizes = if (grid) (4..8).toList() else listOf(80, 100, 110, 130, 150)
                menu(activity, label(R.string.size), sizes.map { size ->
                    size.toString() to {
                        update(if (grid) category.copy(columnsCount = size) else category.copy(rowHeightDp = size))
                    }
                })
            },
        )
        if (category.kind != CategoryKind.LAST_USED) {
            val sorts = listOf(R.string.sort_manual, R.string.sort_name, R.string.sort_recent)
            entries.add(label(R.string.sort) to {
                menu(activity, label(R.string.sort), SortMode.entries.mapIndexed { i, mode ->
                    label(sorts[i]) to { update(category.copy(sortMode = mode)) }
                })
            })
        }
        entries.add(label(R.string.delete) to {
            AlertDialog.Builder(activity)
                .setMessage(activity.getString(R.string.delete_confirm, category.name))
                .setPositiveButton(R.string.delete) { _, _ -> activity.edit { it.removeCategory(category.id) } }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        })
        menu(activity, category.name, entries)
    }

    private fun askName(title: String, current: String, save: (String) -> Unit) {
        val input = EditText(activity).apply { setText(current); isSingleLine = true }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                input.text.toString().trim().takeIf { it.isNotEmpty() }?.let(save)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun continueWatching() {
        fun label(id: Int) = activity.getString(id)
        fun pick(title: Int, options: List<Pair<String, Int>>, set: (Int) -> Unit) = menu(activity, label(title),
            options.map { (name, value) -> name to { set(value); activity.restyle(); refresh() } })
        item(R.string.card_size) {
            pick(R.string.card_size, listOf(80, 90, 100, 110, 120, 130, 135, 140, 150, 160, 170).map { "$it dp" to it }) { prefs.watchCardHeight = it }
        }
        item(R.string.max_items) {
            pick(R.string.max_items, listOf(5, 10, 15, 20).map { "$it" to it } + (label(R.string.unlimited) to 0)) { prefs.watchMax = it }
        }
        item(R.string.hide_nearly_finished) {
            pick(R.string.hide_nearly_finished, listOf(label(R.string.off) to 0) + listOf(80, 90, 95).map { "$it%" to it }) { prefs.watchHideAt = it }
        }
        toggle(R.string.playback_progress, prefs.watchProgress) { prefs.watchProgress = it }
        toggle(R.string.playback_percentage, prefs.watchPercentage) { prefs.watchPercentage = it }
        toggle(R.string.video_details, prefs.watchDescription) { prefs.watchDescription = it }
        val blocked = prefs.hiddenWatchPackages
        if (blocked.isNotEmpty()) item(R.string.blocked_watch_apps) {
            menu(activity, label(R.string.blocked_watch_apps), blocked.sorted().map { name ->
                name to { prefs.unblockWatchPackage(name); activity.restyle(); refresh() }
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
        AlertDialog.Builder(activity)
            .setTitle("LTvLauncher v${info.versionName} (${activity.currentBuild()})")
            .setMessage(activity.getString(R.string.about_text))
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.whats_new) { _, _ -> activity.showWhatsNew() }
            .setNegativeButton(R.string.links) { _, _ ->
                val entries = listOf(
                    link("GitHub Repository", "https://github.com/leanbitlab-org/LtvLauncher"),
                    link("Website", "https://leanbitlab.github.io/LeanBitLab/"),
                    link("Telegram (@LeanBitLab)", "https://t.me/LeanBitLab"),
                    link("Reddit (r/LeanBitLab_)", "https://www.reddit.com/r/LeanBitLab_/"),
                    link("Discord", "https://discord.gg/StrXS7PZqm"),
                    link("X (@LeanBitLab)", "https://x.com/LeanBitLab"),
                    link("YouTube (@LeanBitLab)", "https://www.youtube.com/@LeanBitLab"),
                    link(activity.getString(R.string.support_us) + ": Open Collective", "https://opencollective.com/leanbitlab-org"),
                    link(activity.getString(R.string.support_us) + ": GitHub Sponsors", "https://github.com/sponsors/LeanBitLab"),
                )
                menu(activity, activity.getString(R.string.links), entries)
            }
            .show()
    }

    private fun hiddenApps() {
        val hidden = activity.layout.apps.filter { it.isHidden }
        if (hidden.isEmpty()) return toast(activity.getString(R.string.no_hidden_apps))
        menu(activity, activity.getString(R.string.unhide), hidden.map { app ->
            app.displayName to {
                activity.edit { data -> data.updateApp(app.packageName) { it.copy(isHidden = false) } }
            }
        })
    }

    private fun backupDir() = activity.backupDir()

    private fun export() {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "ltv_backup_$stamp.json"
        val create = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json").putExtra(Intent.EXTRA_TITLE, name)
        try {
            @Suppress("DEPRECATION")
            return activity.startActivityForResult(create, REQUEST_EXPORT)
        } catch (_: ActivityNotFoundException) {
            // Many TVs have no file picker: save into the app's own folder.
        }
        val file = File(backupDir(), name)
        val result = runCatching { file.outputStream().use { activity.backup().export(it) } }
        toast(if (result.isSuccess) file.path else activity.getString(R.string.export_failed))
    }

    private fun toast(message: String) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
}
