package com.leanbitlab.ltvl.ui

import com.leanbitlab.ltvl.data.watchIntent
import com.leanbitlab.ltvl.data.visiblePrograms
import com.leanbitlab.ltvl.data.queryWatchNext
import com.leanbitlab.ltvl.data.canReadWatchNext
import com.leanbitlab.ltvl.data.WatchProgram
import android.media.tv.TvContract
import android.graphics.Bitmap
import android.database.ContentObserver
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import androidx.core.content.pm.PackageInfoCompat
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.SoundEffectConstants
import android.view.View
import android.view.ViewGroup
import android.window.OnBackInvokedDispatcher
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.AppEntry
import com.leanbitlab.ltvl.data.BackupManager
import com.leanbitlab.ltvl.data.Category
import com.leanbitlab.ltvl.media.IconLoader
import com.leanbitlab.ltvl.data.CategoryKind
import com.leanbitlab.ltvl.data.FlutterMigrator
import com.leanbitlab.ltvl.data.HomeRow
import com.leanbitlab.ltvl.data.LayoutData
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.data.SortMode
import com.leanbitlab.ltvl.data.homeRows
import com.leanbitlab.ltvl.data.moveApp
import com.leanbitlab.ltvl.data.placeNewApps
import com.leanbitlab.ltvl.data.updateApp
import com.leanbitlab.ltvl.data.withDefaultCategories
import com.leanbitlab.ltvl.databinding.ActivityLauncherBinding
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// shortcut: fixed idle time, make it a setting if users ask.
private const val IDLE_SCREENSAVER_MS = 10 * 60 * 1000L

class LauncherActivity : Activity(), HomeHost {
    private val app by lazy { application as LtvApp }
    private lateinit var views: ActivityLauncherBinding
    private val categories by lazy { CategoryAdapter(this) }
    private var drawer: SettingsDrawer? = null

    override val scope = MainScope()
    override val icons get() = app.iconLoader
    override lateinit var style: CardStyle
        private set

    var layout = LayoutData(emptyList(), emptyList(), emptyList(), emptyList())
        private set

    /** Category and package being reordered with left and right. */
    private var moving: Pair<Long, String>? = null
    private var lastFocus: Pair<Long, String>? = null

    private var packageReceiver: BroadcastReceiver? = null
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            updateClock()
            statusBar.refresh() // data usage changes while we sit here
        }
    }
    private lateinit var statusBar: StatusBar
    private val handler = Handler(Looper.getMainLooper())
    private val idle = Runnable { startActivity(Intent(this, OledScreensaverActivity::class.java)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        views = ActivityLauncherBinding.inflate(layoutInflater)
        setContentView(views.root)
        style = cardStyle(app.prefs)
        statusBar = StatusBar(this, views.statusBar)
        views.categories.layoutManager = LinearLayoutManager(this)
        views.categories.itemAnimator = null
        views.categories.isFocusable = false // only cards take focus: a list is an invisible stop
        views.categories.adapter = categories
        scope.launch {
            reload() // first frame from the database
            sync()
            offerImport()
            showWhatsNewIfDue()
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { handleBack() }
        }
        packageReceiver = app.apps.watch { scope.launch { sync() } }
    }

    private var watching: List<WatchProgram> = emptyList()

    private val watchObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = loadWatching()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, clockReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        updateClock()
        statusBar.start()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && canReadWatchNext(this)) {
            contentResolver.registerContentObserver(TvContract.WatchNextPrograms.CONTENT_URI, true, watchObserver)
        }
    }

    override fun onResume() {
        super.onResume()
        loadWallpaper()
        render() // icons were dropped while hidden
        loadWatching()
        drawer?.refresh()
        resetIdle()
    }

    override fun onPause() {
        handler.removeCallbacks(idle)
        super.onPause()
    }

    override fun onStop() {
        unregisterReceiver(clockReceiver)
        statusBar.stop()
        contentResolver.unregisterContentObserver(watchObserver) // a no-op if never registered
        views.wallpaper.setImageDrawable(null)
        super.onStop()
    }

    override fun onDestroy() {
        packageReceiver?.let(app.apps::unwatch)
        scope.cancel()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        moving = null
        closeDrawer()
        views.categories.scrollToPosition(0)
    }

    override fun onUserInteraction() = resetIdle()

    private fun resetIdle() {
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, IDLE_SCREENSAVER_MS)
    }

    /** Brings the database in line with the installed apps, then redraws. */
    suspend fun sync() {
        withContext(app.dbDispatcher) {
            val migrated = FlutterMigrator(this@LauncherActivity, app.db).migrate()
            val known = app.db.apps().mapTo(HashSet()) { it.packageName }
            app.apps.refresh()
            val data = app.db.readLayout()
            when {
                data.apps.isEmpty() -> Unit
                // A failed migration is retried next start; defaults now would block it.
                data.categories.isEmpty() && !app.prefs.defaultsCreated && migrated -> {
                    app.db.replaceLayout(data.withDefaultCategories())
                    app.prefs.defaultsCreated = true
                }
                app.prefs.autoAddNewApps && known.isNotEmpty() -> {
                    val new = data.apps.map { it.packageName }.filterNot { it in known }
                    if (new.isNotEmpty()) app.db.replaceLayout(data.placeNewApps(new))
                }
            }
        }
        style = cardStyle(app.prefs)
        reload()
    }

    private suspend fun reload() {
        layout = withContext(app.dbDispatcher) { app.db.readLayout() }
        render()
    }

    /** Applies a layout change and redraws. */
    fun edit(change: (LayoutData) -> LayoutData) {
        scope.launch {
            withContext(app.dbDispatcher) { app.db.replaceLayout(change(app.db.readLayout())) }
            reload()
        }
    }

    /** After a preference changed. */
    fun restyle() {
        style = cardStyle(app.prefs)
        // Card views keep their old decoration until rebound.
        views.categories.adapter = categories
        render()
        updateClock()
        statusBar.refresh()
        loadWallpaper()
    }

    private fun render() {
        val focus = focusedCard() ?: lastFocus
        val hadFocus = drawer?.isOpen != true
        var rows = layout.homeRows()
        // Nothing arranged yet (or migration pending): still show every app.
        if (layout.categories.isEmpty()) {
            val all = Category(-1, getString(R.string.all_apps), CategoryKind.CUSTOM, LayoutMode.GRID, SortMode.ALPHABETICAL, 6, 110, 0)
            rows = listOf(HomeRow.Apps(all, layout.apps.filter { !it.isHidden }))
        }
        val shown = visiblePrograms(
            watching, app.prefs.hiddenWatchPackages + layout.apps.filter { it.isHidden }.map { it.packageName },
            app.prefs.hiddenWatchIds, app.prefs.watchHideAt, app.prefs.watchMax,
        )
        if (app.prefs.showContinueWatching && shown.isNotEmpty()) {
            rows = rows.toMutableList()
                .apply { add(app.prefs.watchOrder.coerceIn(0, size), HomeRow.Watch(shown)) }
        }
        categories.submit(rows)
        if (hadFocus) views.categories.post { restoreFocus(focus) }
    }

    private fun focusedCard(): Pair<Long, String>? {
        val card = currentFocus ?: return null
        val cards = card.parent as? RecyclerView ?: return null
        val watch = cards.adapter as? WatchCardAdapter
        if (watch != null) {
            val at = cards.getChildAdapterPosition(card)
            return if (at == RecyclerView.NO_POSITION) null else WATCH_ROW_ID to watch.getItemId(at).toString()
        }
        val adapter = cards.adapter as? AppCardAdapter ?: return null
        val position = cards.getChildAdapterPosition(card)
        if (position == RecyclerView.NO_POSITION) return null
        val name = layout.apps.firstOrNull { it.packageName.hashCode().toLong() == adapter.getItemId(position) }
        return name?.let { adapter.category.id to it.packageName }
    }

    private fun restoreFocus(focus: Pair<Long, String>?) {
        val rows = categories.rows
        val row = rows.indexOfFirst {
            (it is HomeRow.Apps && it.category.id == focus?.first) || (it is HomeRow.Watch && focus?.first == WATCH_ROW_ID)
        }.takeIf { it >= 0 } ?: rows.indexOfFirst { it !is HomeRow.Gap }
        if (row < 0) return
        views.categories.scrollToPosition(row)
        views.categories.post {
            val holder = views.categories.findViewHolderForAdapterPosition(row)
            val (cards, found) = when (holder) {
                is AppsViewHolder -> holder.binding.cards to focus?.second?.let(holder.adapter::positionOf)
                is WatchViewHolder -> holder.binding.cards to focus?.second?.let(holder.adapter::positionOf)
                else -> return@post
            }
            val position = found?.coerceAtLeast(0) ?: 0
            cards.scrollToPosition(position)
            cards.post {
                cards.findViewHolderForAdapterPosition(position)?.itemView?.requestFocusFromTouch() // also after a touch or mouse
            }
        }
    }

    override suspend fun loadIcon(app: AppEntry) =
        withContext(this.app.iconDispatcher) { this@LauncherActivity.app.iconLoader.load(app) }

    override fun open(app: AppEntry) {
        val intent = packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
            ?: packageManager.getLaunchIntentForPackage(app.packageName)
        if (intent == null || !tryStart(intent)) return
        lastFocus = focusedCard()
        val now = System.currentTimeMillis()
        edit { data -> data.updateApp(app.packageName) { it.copy(lastLaunched = now) } }
    }

    override fun showActions(app: AppEntry, category: Category) = showAppActions(this, app, category)

    override val showProgress get() = app.prefs.watchProgress
    override val watchCardHeight get() = app.prefs.watchCardHeight
    override val showPercentage get() = app.prefs.watchPercentage
    override val showDescription get() = app.prefs.watchDescription

    override suspend fun loadPoster(program: WatchProgram, width: Int, height: Int): Bitmap? =
        withContext(app.iconDispatcher) { app.posters.load(program, width, height) }

    override fun open(program: WatchProgram) {
        val intent = watchIntent(program.intentUri)
        lastFocus = focusedCard()
        if (intent == null || !tryStart(intent)) {
            layout.apps.firstOrNull { it.packageName == program.packageName }?.let(::open)
        }
    }

    override fun showActions(program: WatchProgram) {
        menu(this, program.title, listOf(
            getString(R.string.watch_remove) to {
                app.prefs.hiddenWatchIds += program.id.toString()
                render()
            },
            getString(R.string.watch_hide_app) to {
                app.prefs.hideWatchPackage(program.packageName)
                render()
            },
        ))
    }

    fun loadWatching() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!app.prefs.showContinueWatching || !canReadWatchNext(this)) {
            if (watching.isNotEmpty()) { watching = emptyList(); render() }
            return
        }
        scope.launch {
            val found = withContext(app.dbDispatcher) { queryWatchNext(applicationContext) }
            if (found != watching) {
                watching = found
                render()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        if (requestCode != REQUEST_WATCH) return
        loadWatching()
        drawer?.refresh()
    }

    fun startMoving(categoryId: Long, packageName: String) {
        moving = categoryId to packageName
        Toast.makeText(this, R.string.move_hint, Toast.LENGTH_LONG).show()
    }

    fun uninstall(packageName: String) {
        tryStart(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)))
    }

    fun tryStart(intent: Intent): Boolean = try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        failed()
    } catch (_: SecurityException) {
        failed()
    }

    private fun failed(): Boolean {
        Toast.makeText(this, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        return false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val code = event.keyCode
        // Cards run right to left in Arabic and Hebrew, and the drawer sits on the right.
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val startKey = if (rtl) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val endKey = if (rtl) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        moving?.let { (categoryId, packageName) ->
            val step = when (code) {
                startKey -> -1
                endKey -> 1
                else -> 0
            }
            if (step != 0) {
                if (down) edit { it.moveApp(categoryId, packageName, step) }
                return true
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                if (!down) moving = null
                return true
            }
        }
        val open = drawer?.isOpen == true
        val arrow = code in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        if (down && arrow && app.prefs.keyClick) window.decorView.playSoundEffect(SoundEffectConstants.CLICK)
        if (down && event.repeatCount == 0) {
            when {
                code == KeyEvent.KEYCODE_MENU -> {
                    if (open) closeDrawer() else openDrawer()
                    return true
                }
                open && code == endKey -> {
                    closeDrawer()
                    return true
                }
                !open && code == startKey && atStartEdge() -> {
                    openDrawer()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** On the home screen Back only leaves move mode or the drawer. */
    private fun handleBack() {
        when {
            moving != null -> moving = null
            drawer?.isOpen == true && drawer?.back() == true -> Unit
            else -> closeDrawer()
        }
    }

    // Only reached before Android 13: newer versions use the callback registered in onCreate,
    // which lint does not see.
    @Suppress("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = handleBack()

    private fun atStartEdge(): Boolean {
        val card = currentFocus ?: return true
        val cards = card.parent as? RecyclerView ?: return true
        val position = cards.getChildAdapterPosition(card)
        val columns = (cards.layoutManager as? GridLayoutManager)?.spanCount
        return if (columns == null) position == 0 else position % columns == 0
    }

    private fun openDrawer() {
        lastFocus = focusedCard()
        val current = drawer ?: SettingsDrawer(this, views.drawerStub.inflate() as ViewGroup).also { drawer = it }
        views.categories.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        current.open()
    }

    private fun closeDrawer() {
        if (drawer?.isOpen != true) return
        drawer?.root?.visibility = View.GONE
        views.categories.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        restoreFocus(lastFocus)
    }

    private fun updateClock() {
        val now = Date()
        fun format(pattern: String) =
            runCatching { SimpleDateFormat(pattern, Locale.getDefault()).format(now) }.getOrNull()
        views.clock.text = listOfNotNull(
            if (app.prefs.showDate) format(app.prefs.dateFormat) else null,
            if (app.prefs.showTime) format(app.prefs.timeFormat) else null,
        ).joinToString("   ")
    }

    private fun loadWallpaper() {
        val backdrop = BACKDROPS.find { it.id == app.prefs.gradientId } ?: BACKDROPS.first()
        views.root.background = backdrop.drawable(resources.displayMetrics)
        val timeBased = app.prefs.timeBasedWallpaper
        scope.launch {
            val bitmap = withContext(app.iconDispatcher) { app.wallpaper.load(timeBased) }
            views.wallpaper.setImageBitmap(bitmap)
        }
    }

    fun backup() = BackupManager(this, app.db)

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        if (requestCode == REQUEST_EXPORT) export(uri)
        if (requestCode == REQUEST_PICTURE) setPicture(uri)
        if (requestCode == REQUEST_BANNER) bannerFor?.let { setBanner(it, uri) }
        if (requestCode == REQUEST_RESTORE) {
            restore { contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open") }
        }
    }

    /** A gradient replaces any picture, which would otherwise stay on top of it. */
    fun setBackdrop(id: String) {
        listOf("wallpaper", "wallpaper_day", "wallpaper_night").forEach { File(filesDir, it).delete() }
        app.prefs.gradientId = id
        app.prefs.timeBasedWallpaper = false
        app.wallpaper.release()
        loadWallpaper()
    }

    private var bannerFor: String? = null

    fun pickBanner(packageName: String) {
        bannerFor = packageName
        val pick = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        @Suppress("DEPRECATION")
        try {
            startActivityForResult(pick, REQUEST_BANNER)
        } catch (_: ActivityNotFoundException) {
            failed()
        }
    }

    private fun setBanner(packageName: String, uri: Uri) {
        scope.launch {
            val saved = withContext(app.iconDispatcher) {
                runCatching {
                    // Copy to a temporary file, shrink it, then replace: a failed read keeps the old banner.
                    val temp = File(cacheDir, "banner.part")
                    (contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open"))
                        .use { input -> temp.outputStream().use { input.copyTo(it) } }
                    val bitmap = IconLoader.decode(temp) ?: throw java.io.IOException("Not an image")
                    temp.delete()
                    val target = File(filesDir, "custom_banner_${packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.png")
                    target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    app.prefs.setCustomBanner(packageName, target.path)
                }
            }
            if (saved.isFailure) failed()
            bannersChanged(packageName)
        }
    }

    fun hasCustomBanner(packageName: String) = app.prefs.customBanner(packageName) != null

    fun clearBanner(packageName: String) {
        app.prefs.customBanner(packageName)?.let { File(it).delete() }
        app.prefs.setCustomBanner(packageName, null)
        bannersChanged(packageName)
    }

    private fun bannersChanged(packageName: String) {
        app.iconLoader.forget(packageName)
        restyle() // rebinds every card
    }

    private fun setPicture(uri: Uri) {
        scope.launch {
            val result = withContext(app.iconDispatcher) {
                runCatching {
                    // Copy first, so a failed read keeps the old picture.
                    val partial = File(filesDir, "wallpaper.part")
                    (contentResolver.openInputStream(uri) ?: throw java.io.IOException("Cannot open"))
                        .use { input -> partial.outputStream().use { input.copyTo(it) } }
                    check(partial.renameTo(File(filesDir, "wallpaper")))
                }
            }
            if (result.isFailure) failed()
            app.prefs.timeBasedWallpaper = false
            app.wallpaper.release()
            loadWallpaper()
        }
    }

    private fun export(uri: Uri) {
        scope.launch {
            val result = withContext(app.dbDispatcher) {
                runCatching {
                    (contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Cannot write"))
                        .use { backup().export(it) }
                }
            }
            val message = if (result.isSuccess) R.string.export_done else R.string.export_failed
            Toast.makeText(this@LauncherActivity, message, Toast.LENGTH_LONG).show()
        }
    }

    fun backupDir(): File = getExternalFilesDir(null) ?: filesDir

    fun pickBackup() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(pick, REQUEST_RESTORE)
        } catch (_: ActivityNotFoundException) {
            // Many TVs have no file picker: offer the files in the app's own folder.
            val files = backupDir().listFiles { f -> f.name.endsWith(".json") }.orEmpty().sortedByDescending { it.name }
            if (files.isEmpty()) {
                Toast.makeText(this, getString(R.string.no_backups, backupDir().path), Toast.LENGTH_LONG).show()
            } else {
                menu(this, getString(R.string.restore_backup), files.map { file ->
                    file.name to { restore { file.inputStream() } }
                })
            }
        }
    }

    /** A separately installed Flutter app cannot be read, so offer its backup once. */
    /** Once per update, and never on a fresh install. The build is recorded at once, so it shows only once. */
    private fun showWhatsNewIfDue() {
        val build = currentBuild()
        val last = app.prefs.lastSeenBuild
        val fresh = app.prefs.isEmpty
        app.prefs.lastSeenBuild = build
        if (fresh || last == null || last >= build) return
        showWhatsNew()
    }

    fun showWhatsNew() {
        val notes = runCatching { assets.open("whats_new.txt").bufferedReader().use { it.readText() } }.getOrNull()
            ?.lines()?.map { it.trim().trimStart('-', '*', '•').trim() }?.filter { it.isNotEmpty() }
        if (notes.isNullOrEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("${getString(R.string.whats_new)} (${packageManager.getPackageInfo(packageName, 0).versionName})")
            .setMessage(notes.joinToString("\n") { "•  $it" })
            .setPositiveButton(R.string.got_it, null)
            .show()
    }

    fun currentBuild() = PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0))

    private fun offerImport() {
        if (app.prefs.importOffered || layout.apps.none { it.packageName.startsWith(FLUTTER_ID) }) return
        app.prefs.importOffered = true
        AlertDialog.Builder(this)
            .setMessage(R.string.import_offer)
            .setPositiveButton(R.string.restore_backup) { _, _ -> pickBackup() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun restore(open: () -> java.io.InputStream) {
        scope.launch {
            val result = withContext(app.dbDispatcher) {
                runCatching { open().use { backup().import(it) } }
            }
            val message = if (result.isSuccess) R.string.restore_done else R.string.restore_failed
            Toast.makeText(this@LauncherActivity, message, Toast.LENGTH_LONG).show()
            if (result.isSuccess) {
                app.prefs.defaultsCreated = true
                sync()
                restyle()
            }
        }
    }
}

const val REQUEST_RESTORE = 1
const val REQUEST_WATCH = 2
private const val FLUTTER_ID = "com.leanbitlab.ltvL"
const val REQUEST_EXPORT = 2
const val REQUEST_PICTURE = 3
const val REQUEST_BANNER = 4
