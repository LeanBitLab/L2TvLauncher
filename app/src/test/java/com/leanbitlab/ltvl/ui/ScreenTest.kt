package com.leanbitlab.ltvl.ui

import android.app.Activity
import android.content.Context
import android.provider.Settings
import android.content.pm.ResolveInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ActivityInfo
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.Intent
import android.content.ComponentName
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Looper
import android.view.Choreographer
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.HomeRow
import com.leanbitlab.ltvl.data.LayoutMode
import com.leanbitlab.ltvl.data.PrefsStore
import com.leanbitlab.ltvl.data.addCategory
import com.leanbitlab.ltvl.data.homeRows
import com.leanbitlab.ltvl.data.limitTo
import com.leanbitlab.ltvl.data.updateApp
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowActivity
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowToast
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(application = LtvApp::class)
class ScreenTest {
    private val app = RuntimeEnvironment.getApplication()

    @Test
    fun everyThemeHasAName() = assertEquals(THEMES.keys.toList(), THEME_NAMES.map { it.first })

    @Test
    fun languagesOfTheFlutterAppAreUnderstood() {
        val prefs = PrefsStore(app)
        for ((stored, used) in listOf("zh_Hant" to "zh", "iw" to "he", "de" to "de", "" to "")) {
            prefs.appLanguage = stored
            assertEquals(used, prefs.appLanguage)
        }
    }

    @Test
    fun talkBackCanReadAndMoveASlider() {
        val slider = GradientSlider(app, 100, 2, 50, { intArrayOf(0, 1) }) {}
        val info = slider.createAccessibilityNodeInfo()
        assertEquals(50f, info.rangeInfo.current)
        assertTrue(slider.performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, Bundle()))
        assertEquals(52, slider.progress)
        slider.progress = 100
        assertFalse(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD in slider.createAccessibilityNodeInfo().actionList)
    }

    @Test
    fun aNewInstallIsBlackWithWhiteSquircles() {
        assertEquals(listOf("squircle", "FFFFFF", "Pitch Black"), PrefsStore(app).run { listOf(theme, accentColor, BACKDROPS.first().name) })
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().start().resume().get()
        assertEquals(listOf(0xFF000000.toInt()), (activity.findViewById<View>(R.id.root).background as GradientDrawable).colors!!.distinct())
        assertEquals(24, activity.style.cornerDp)
    }

    @Test
    fun theHueSliderColoursAWhiteAccent() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().start().resume().get()
        activity.toggleDrawer()
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun row(label: Int) = (0 until items.childCount).map(items::getChildAt).first { (it as? TextView)?.text?.toString() == app.getString(label) }
        row(R.string.appearance).performClick()
        row(R.string.accent).performClick()
        val sliders = (0 until items.childCount).map(items::getChildAt).filterIsInstance<GradientSlider>()
        assertEquals(listOf(0, 0, 100), sliders.map { it.progress })
        repeat(24) { sliders[0].performAccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, Bundle()) }
        assertEquals(listOf(120, 100, 100), sliders.map { it.progress })
        activity.closeDrawer()
        assertEquals("00FF00", PrefsStore(app).accentColor)
    }

    @Test
    fun volumeKeysLeaveTheScreensaverOpen() {
        val screen = Robolectric.buildActivity(OledScreensaverActivity::class.java).create().get()
        fun press(key: Int) = listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { screen.dispatchKeyEvent(KeyEvent(it, key)) }
        press(KeyEvent.KEYCODE_VOLUME_UP)
        assertFalse(screen.isFinishing)
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(screen.isFinishing)
    }

    @Test
    fun aBouncingClockTurnsOnlyOnItsWayOut() {
        assertTrue(turns(101f, 5f, 10f, 100f))
        assertFalse(turns(101f, -5f, 10f, 100f)) // the time got wider at the edge: already going back
        assertTrue(turns(9f, -5f, 10f, 100f))
        assertFalse(turns(9f, 5f, 10f, 100f))
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun theClockIsLargeOnATv() = assertEquals(88f, clockSize(), 0.5f)

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    fun theClockFitsAPhoneHeldUpright() = assertEquals(51.4f, clockSize(), 0.5f)

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun theClockSizeCanBeChosen() {
        PrefsStore(app).screensaverClockSize = 150
        assertEquals(132f, clockSize(), 0.5f)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp")
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // measures real letters
    fun aLargeClockShrinksToFitTheScreen() {
        PrefsStore(app).run {
            screensaverClockSize = 150
            dateFormat = "'Wednesday, September 30, 2026'" // the same width every day
        }
        assertTrue("${clockSize()}", clockSize() < 70f) // 77 would run off the screen
        assertTrue("${shownRow.measuredWidth} of ${shownClock.width}", shownRow.measuredWidth <= shownClock.width * 0.9f + 2)
    }

    private lateinit var shownClock: DriftingClock
    private val shownRow get() = shownClock.getChildAt(0)

    private fun clockSize(): Float {
        PrefsStore(app).screensaverAnimation = "fade"
        val screen = Robolectric.buildActivity(OledScreensaverActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val clock = screen.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        shownClock = clock as DriftingClock
        return clock.parts[0].textSize / app.resources.displayMetrics.density
    }

    @Test
    fun theFadingClockShowsTheDateAndMovesAcrossTheScreen() {
        PrefsStore(app).screensaverAnimation = "fade"
        val screen = Robolectric.buildActivity(OledScreensaverActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val clock = screen.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val row = clock.getChildAt(0) as ViewGroup
        val parts = (clock as DriftingClock).parts
        assertEquals(java.text.SimpleDateFormat("EEEE d", java.util.Locale.getDefault()).format(java.util.Date()), parts.last().text)
        val spots = (1..20).map {
            val start = row.x to row.y
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
            assertNotEquals(start, row.x to row.y)
            assertTrue(row.x >= clock.width * 0.05f && row.x + row.measuredWidth <= clock.width * 0.95f + 1)
            row.y
        }
        // The whole height is used, so that no part of an OLED screen stays lit for long.
        assertTrue("$spots", spots.max() - spots.min() > (clock.height * 0.9f - row.measuredHeight) / 2)
    }

    @Test
    fun scatteredCharactersFlyFromTheOldSpot() {
        PrefsStore(app).screensaverAnimation = "scatter"
        val screen = Robolectric.buildActivity(OledScreensaverActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val clock = screen.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val row = clock.getChildAt(0) as ViewGroup
        val old = row.x
        val parts = (clock as DriftingClock).parts
        assertTrue("${parts.size}", parts.size > 9) // the date comes apart too
        val seen = mutableListOf<Pair<Float, Float>>() // place and visibility of the last date character in every frame
        val recorder = object : Choreographer.FrameCallback {
            override fun doFrame(time: Long) {
                if (row.x != old) parts.last().run { seen += row.x + translationX to alpha }
                if (seen.isEmpty() || parts.last().translationX != 0f || seen.size < 5) Choreographer.getInstance().postFrameCallback(this)
            }
        }
        Choreographer.getInstance().postFrameCallback(recorder)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(35))
        val margin = kotlin.math.abs(row.x - old) / 100 // the new spot is random and can be less than a pixel away
        val low = minOf(old, row.x) + margin
        val high = maxOf(old, row.x) - margin
        assertTrue("$old to ${row.x}: $seen", seen.count { it.first in low..high } > 5)
        assertTrue("$seen", seen.all { it.second > 0.5f }) // it stays visible
        for (part in parts) part.run { assertEquals(listOf(0f, 0f, 1f, 1f), listOf(translationX, translationY, scaleX, alpha)) }
    }

    @Test
    fun removedStylesFallBackToTheClosestOne() {
        app.getSharedPreferences("ltv_prefs", Context.MODE_PRIVATE).edit().putString("app_banner_shape", "minimal")
            .putString("screensaver_clock_style", "digital").putString("screensaver_animation_style", "still").commit()
        PrefsStore(app).run { assertEquals(listOf("modern", "retro", "fade"), listOf(theme, screensaverClockStyle, screensaverAnimation)) }
    }

    /** Counts instead of moving: Robolectric has no tasks. */
    @Implements(Activity::class)
    class TaskShadow : ShadowActivity() {
        var moved = 0
        @Implementation
        override fun moveTaskToBack(nonRoot: Boolean) = true.also { moved++ }
    }

    @Test
    @Config(shadows = [TaskShadow::class])
    fun backLeavesForThePreviousAppUnlessWeAreTheHomeApp() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val task = Shadow.extract<TaskShadow>(activity)
        fun home(name: String) = shadowOf(app.packageManager).setResolveInfosForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            listOf(ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = name; this.name = "Home"; applicationInfo = ApplicationInfo().apply { packageName = name } }
            }))
        home("other.launcher")
        activity.onBackPressed()
        assertEquals(0, task.moved) // not chosen
        PrefsStore(app).backAction = "BACKGROUND"
        activity.toggleDrawer()
        activity.onBackPressed()
        assertEquals(0, task.moved) // closes the settings first
        activity.onBackPressed()
        assertEquals(1, task.moved)
        home(app.packageName)
        activity.onBackPressed()
        assertEquals(1, task.moved)
    }

    @Test
    fun backShowsOurClockOnlyWhenTheScreensaverOfTheTvDoesNotRun() {
        PrefsStore(app).backAction = "SCREENSAVER"
        val dream = ComponentName("com.android.systemui", "com.android.systemui.Somnambulator")
        shadowOf(app.packageManager).run {
            addActivityIfNotPresent(dream)
            addIntentFilterForActivity(dream, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_DEFAULT) })
        }
        val controller = Robolectric.buildActivity(LauncherActivity::class.java).setup()
        val activity = controller.get()
        val started = shadowOf(activity)
        while (started.nextStartedActivity != null) Unit
        fun back(meanwhile: () -> Unit): String? {
            controller.windowFocusChanged(true)
            activity.onBackPressed()
            assertEquals("com.android.systemui.Somnambulator", started.nextStartedActivity.component?.className)
            meanwhile()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            return started.nextStartedActivity?.component?.className
        }
        assertEquals(OledScreensaverActivity::class.java.name, back { activity.onUserInteraction() }) // refused; Android calls this when we start it
        assertEquals(null, back { controller.windowFocusChanged(false) }) // it runs
        assertEquals(null, back { activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)) }) // the user went on
    }

    @Test
    fun theHomeIsDimmedOnlyBehindOpenSettings() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val dim = activity.findViewById<View>(R.id.dim)
        fun color() = (dim.background as ColorDrawable).color
        fun row(label: String) = activity.findViewById<ViewGroup>(R.id.drawer_items).let { items ->
            (0 until items.childCount).map(items::getChildAt).first { (it as? TextView)?.text?.startsWith(label) == true }
        }
        assertEquals(View.GONE, dim.visibility)
        activity.toggleDrawer()
        assertEquals(View.VISIBLE, dim.visibility)
        assertEquals(0x59000000, color())
        row(app.getString(R.string.appearance)).performClick()
        assertEquals(0, color()) // colours are judged by the home behind
        activity.onBackPressed()
        assertEquals(0x59000000, color())
        dim.performClick()
        assertEquals(View.GONE, dim.visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.drawer).visibility)

        val drawer = SettingsDrawer(activity, activity.findViewById(R.id.drawer))
        drawer.open()
        activity.toggleDrawer()
        activity.toggleDrawer()
        drawer.pick("Title", listOf("Close" to { activity.closeDrawer() }))
        row("Close").performClick()
        assertEquals(View.GONE, dim.visibility) // the page is redrawn after the choice closed the drawer
    }

    /** The status bar in a real activity, without the rest of the home screen being resumed. */
    private fun chips(test: (StatusBar, chip: (Int) -> TextView) -> Unit) {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val left = LinearLayout(activity)
        val right = LinearLayout(activity).apply { addView(TextView(activity).apply { id = R.id.clock }) }
        val bar = StatusBar(activity, left, right)
        bar.start()
        test(bar) { label ->
            (0 until left.childCount).map { left.getChildAt(it) as TextView }.first { it.contentDescription.startsWith(app.getString(label)) }
        }
        bar.stop()
    }

    @Test
    fun onlyGoogleTvOpensItsOwnScreensaverSettings() {
        // Google TV or not, its Ambient Mode app: missing, off or on
        for ((feature, ambient) in listOf(true to null, true to false, false to true, true to true)) {
            val google = feature && ambient == true
            shadowOf(app.packageManager).setSystemFeature("com.google.android.feature.AMATI_EXPERIENCE", feature)
            if (ambient != null) shadowOf(app.packageManager).installPackage(PackageInfo().apply {
                packageName = "com.google.android.apps.tv.dreamx"
                applicationInfo = ApplicationInfo().apply { packageName = "com.google.android.apps.tv.dreamx"; enabled = ambient }
            })
            val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
            activity.toggleDrawer()
            val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
            for (label in listOf(R.string.display_screensaver, R.string.screensaver_settings))
                (0 until items.childCount).map(items::getChildAt).first { (it as? TextView)?.text?.toString() == app.getString(label) }.performClick()
            assertEquals(google, shadowOf(activity).nextStartedActivity.action == "com.google.android.tv.settings.ambient")
        }
    }

    @Test
    fun theNewsOfAnUpdateLeadToTheSupportPage() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        PrefsStore(app).lastSeenBuild = 0
        ReflectionHelpers.callInstanceMethod<Unit>(activity, "showWhatsNewIfDue")
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun row(label: String) = (0 until items.childCount).map(items::getChildAt).firstOrNull { (it as? TextView)?.text?.toString() == label }
        val support = row(app.getString(R.string.support_us))!!
        assertTrue(items.indexOfChild(row(app.getString(R.string.got_it))) < items.indexOfChild(support)) // the first is selected
        support.performClick()
        assertTrue(activity.drawer!!.isOpen)
        assertTrue(row("GitHub Sponsors") != null)
        assertTrue(activity.drawer!!.back()) // to the news
        assertTrue(row(app.getString(R.string.got_it)) != null)
        assertEquals(false, activity.drawer!!.back()) // then home, not the settings
    }

    @Test
    fun holdingTheSettingsChipOpensTheAndroidSettings() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val chip = activity.findViewById<ViewGroup>(R.id.status_left).getChildAt(0)
        assertTrue(chip.performLongClick())
        assertEquals(Settings.ACTION_SETTINGS, shadowOf(activity).nextStartedActivity.action)
        shadowOf(app).checkActivities(true) // no such screen
        assertTrue(chip.performLongClick()) // not handed on to the click
        assertEquals(app.getString(R.string.cannot_open), ShadowToast.getTextOfLatestToast())
        assertEquals(null, activity.findViewById<View>(R.id.drawer)) // created when it first opens
        chip.performClick()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.drawer).visibility)
    }

    @Test
    fun aBackupIsRestoredOnlyAfterAYes() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        shadowOf(app).checkActivities(true) // no file picker, as on many TVs
        java.io.File(activity.backupDir(), "picked.json").writeText("not a backup")
        activity.toggleDrawer()
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun texts() = (0 until items.childCount).mapNotNull { (items.getChildAt(it) as? TextView)?.text?.toString() }
        fun click(label: String) = (0 until items.childCount).map(items::getChildAt).last { (it as? TextView)?.text?.toString() == label }.performClick()
        fun toast(): String? { // the file is read on another thread
            repeat(20) { Thread.sleep(20); shadowOf(Looper.getMainLooper()).idle() }
            return ShadowToast.getTextOfLatestToast()
        }
        fun pickFile() {
            activity.pickBackup()
            click("picked.json")
            assertTrue(app.getString(R.string.restore_confirm) in texts())
        }
        pickFile()
        click(app.getString(android.R.string.cancel))
        assertEquals(null, toast())
        activity.toggleDrawer()
        pickFile()
        click(app.getString(R.string.restore_backup))
        assertEquals(app.getString(R.string.restore_failed), toast())
    }

    @Test
    fun theStandInOfAndroidTvIsNotAFilePicker() {
        val picker = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
        fun answer(name: String) = shadowOf(app.packageManager).setResolveInfosForIntent(picker, listOf(ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = name; this.name = "Documents"; applicationInfo = ApplicationInfo().apply { packageName = name } }
        }))
        for (pick in listOf<LauncherActivity.() -> Unit>({ pickPicture("wallpaper") }, { pickBanner("some.app") })) {
            val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
            activity.pick()
            val asked = shadowOf(activity).lastRequestedPermission
            assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", shadowOf(activity).nextStartedActivity.action)
            assertEquals("android.permission.READ_MEDIA_IMAGES", asked.requestedPermissions.single())
            fun refuse() = activity.onRequestPermissionsResult(asked.requestCode, asked.requestedPermissions, intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED))
            answer("some.files")
            refuse()
            assertEquals(Intent.ACTION_GET_CONTENT, shadowOf(activity).nextStartedActivity.action) // the picker of the TV instead
            answer("com.android.tv.frameworkpackagestubs")
            refuse()
            assertNotEquals(Intent.ACTION_GET_CONTENT, shadowOf(activity).nextStartedActivity?.action)
        }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun thePicturesOfTheTvAreShownInPages() {
        var names = listOf<String>()
        Robolectric.buildContentProvider(Pictures::class.java).create("media").get().names = { names }
        shadowOf(app).checkActivities(true) // no file picker
        shadowOf(app).grantPermissions("android.permission.READ_MEDIA_IMAGES")
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        fun tiles() = activity.findViewById<ViewGroup>(R.id.drawer_items)?.let { items ->
            (0 until items.childCount).map(items::getChildAt).filterIsInstance<LinearLayout>().flatMap { row -> (0 until row.childCount).map(row::getChildAt) }
        }.orEmpty().filter { it.contentDescription != null }
        fun shown() = tiles().map { it.contentDescription.toString() }
        fun click(name: String) = tiles().first { it.contentDescription == name }.performClick()
        fun settle(done: () -> Boolean) { // read on another thread
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() } }
            assertTrue("${shown()} ${ShadowToast.getTextOfLatestToast()}", done())
        }
        activity.pickPicture("wallpaper")
        settle { ShadowToast.getTextOfLatestToast() == app.getString(R.string.no_pictures) }
        assertTrue(shown().isEmpty())

        fun photos(numbers: IntRange) = numbers.map { "photo$it.jpg" }
        val previous = app.getString(R.string.previous_page)
        val next = app.getString(R.string.next_page)
        names = photos(1..40)
        shadowOf(app.contentResolver).registerInputStream(android.net.Uri.parse("content://media/external/images/media/38"), java.io.ByteArrayOutputStream().also {
            android.graphics.Bitmap.createBitmap(4, 4, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray().inputStream())
        activity.pickPicture("wallpaper")
        settle { shown() == photos(1..16) + next }
        // Right closes the settings only from the last picture of a row, which leads back to itself.
        assertEquals(listOf(false, true), tiles().take(2).map { it.nextFocusRightId == it.id })
        click(next)
        settle { shown() == photos(17..32) + previous + next }
        click(next)
        settle { shown() == photos(33..40) + previous }
        click(previous)
        settle { shown() == photos(17..32) + previous + next }
        click(next)
        settle { shown() == photos(33..40) + previous }
        click("photo38.jpg")
        assertTrue(shown().isEmpty()) // closed, and nothing is kept
        settle { java.io.File(app.filesDir, "wallpaper").exists() }

        names = photos(1..16) // exactly one page
        activity.pickPicture("wallpaper")
        settle { shown() == photos(1..16) }
        names = photos(1..17)
        activity.onBackPressed() // one Back leaves, however many pages were turned
        assertTrue(shown().isEmpty())
    }

    class Pictures : android.content.ContentProvider() {
        var names = { listOf<String>() }
        override fun onCreate() = true
        override fun query(uri: android.net.Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?) =
            android.database.MatrixCursor(columns).apply { names().forEachIndexed { i, name -> addRow(arrayOf<Any>(i + 1L, name)) } }
        override fun getType(uri: android.net.Uri) = null
        override fun insert(uri: android.net.Uri, values: android.content.ContentValues?) = null
        override fun delete(uri: android.net.Uri, where: String?, args: Array<String>?) = 0
        override fun update(uri: android.net.Uri, values: android.content.ContentValues?, where: String?, args: Array<String>?) = 0
    }

    @Test
    fun theDefaultLauncherRowOpensTheFirstScreenThatExists() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val manager = shadowOf(app.packageManager)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        fun launcher(name: String) = manager.setResolveInfosForIntent(home, listOf(ResolveInfo().apply {
            activityInfo = ActivityInfo().apply { packageName = name; this.name = "Home"; applicationInfo = ApplicationInfo().apply { packageName = name } }
        }))
        val items = activity.findViewById<View>(R.id.drawer_stub).let { activity.toggleDrawer(); activity.findViewById<ViewGroup>(R.id.drawer_items) }
        fun row(label: Int) = (0 until items.childCount).map(items::getChildAt).first { row ->
            val text = row as? TextView ?: (row as? ViewGroup)?.getChildAt(0) as? TextView
            text?.text?.startsWith(app.getString(label)) == true
        }
        fun isOn() = row(R.string.set_default_launcher).createAccessibilityNodeInfo().isChecked
        launcher("other.launcher")
        row(R.string.system).performClick()
        assertFalse(isOn())
        launcher(app.packageName)
        activity.restyle()
        activity.onBackPressed()
        row(R.string.system).performClick()
        assertTrue(isOn())

        shadowOf(app).checkActivities(true) // a missing screen throws, as on a device
        for (action in listOf(Settings.ACTION_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_HOME_SETTINGS)) {
            manager.addActivityIfNotPresent(ComponentName("android.settings", action))
            manager.addIntentFilterForActivity(ComponentName("android.settings", action), IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) })
            row(R.string.set_default_launcher).performClick()
            assertEquals(action, shadowOf(activity).nextStartedActivity.action)
        }
    }

    @Test
    fun statusBarBoxesFollowTheThemeButNeverBecomeCircles() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        val box = activity.findViewById<ViewGroup>(R.id.status_left).getChildAt(0)
        for ((theme, corner) in listOf("classic" to 0f, "modern" to 8f, "capsule" to 12f)) {
            PrefsStore(app).theme = theme
            activity.restyle()
            for (state in listOf(intArrayOf(), intArrayOf(android.R.attr.state_focused))) {
                val states = box.background as StateListDrawable
                states.state = state
                assertEquals(theme, corner, (states.current as GradientDrawable).cornerRadius, 0.001f)
            }
        }
    }

    @Test
    fun offlineAndMissingAccessAreNotShownBeforeTheyAreKnown() {
        PrefsStore(app).apply { showNetwork = true; showData = true }
        chips { _, chip ->
            assertEquals("", chip(R.string.data_usage).text.toString())
            assertFalse(chip(R.string.network_indicator).text.toString() == app.getString(R.string.offline))
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1100))
            assertEquals(app.getString(R.string.offline), chip(R.string.network_indicator).text.toString())
            assertEquals(1f, chip(R.string.network_indicator).alpha) // only the icon is dimmed
        }
    }

    @Test
    fun aVpnIsShownBesideItsNetwork() {
        PrefsStore(app).showNetwork = true
        val manager = shadowOf(app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager)
        fun caps(transport: Int) = ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(transport)
            shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        chips { _, chip ->
            val callback = manager.networkCallbacks.last()
            callback.onCapabilitiesChanged(ShadowNetwork.newInstance(1), caps(NetworkCapabilities.TRANSPORT_WIFI))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("", chip(R.string.network_indicator).text.toString())
            callback.onCapabilitiesChanged(ShadowNetwork.newInstance(2), caps(NetworkCapabilities.TRANSPORT_VPN))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("VPN", chip(R.string.network_indicator).text.toString())
        }
    }

    @Test
    fun settingsSlideInEveryTime() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).create().get()
        repeat(2) {
            activity.toggleDrawer()
            val drawer = activity.findViewById<View>(R.id.drawer)
            assertEquals(0f, drawer.alpha)
            assertTrue(drawer.translationX < 0)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            assertEquals(listOf(1f, 0f), listOf(drawer.alpha, drawer.translationX))
            activity.toggleDrawer()
        }
    }

    @Test
    fun theGradientDoesNotFlashBeforeThePicture() {
        // The main looper is paused, so this is what shows while the picture is being loaded.
        fun atStart() = Robolectric.buildActivity(LauncherActivity::class.java).create().start().resume().get()
            .findViewById<View>(R.id.root).background
        assertTrue(atStart() is GradientDrawable)
        val picture = java.io.File(app.filesDir, "wallpaper").apply { writeText("picture") }
        try {
            assertEquals(null, atStart())
        } finally {
            picture.delete()
        }
    }

    @Test
    fun aBackupIsSavedWholeOrNotAtAll() {
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        fun message(export: () -> Unit): String? {
            ShadowToast.reset()
            export()
            repeat(200) { if (ShadowToast.getTextOfLatestToast() == null) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() } }
            return ShadowToast.getTextOfLatestToast()
        }
        fun save(name: String) = message { activity.export(java.io.File(activity.backupDir(), name)) }
        val picked = android.net.Uri.parse("content://files/picked.json") // chosen in a file picker
        val stream = java.io.ByteArrayOutputStream()
        shadowOf(app.contentResolver).registerOutputStream(picked, stream)
        assertEquals(app.getString(R.string.export_done), message { activity.export(picked) })
        assertTrue(stream.toString().trimEnd().endsWith("}"))
        val good = java.io.File(activity.backupDir(), "good.json")
        activity.toggleDrawer() // the settings, where a backup is saved from
        activity.export(good)
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun texts() = (0 until items.childCount).mapNotNull { (items.getChildAt(it) as? TextView)?.text?.toString() }
        val note = "${good.path}\n\n${app.getString(R.string.export_in_app_folder)}" // Android deletes that folder with the app
        repeat(200) { if (note !in texts()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() } }
        assertTrue(note in texts())
        items.getChildAt(items.childCount - 1).performClick() // OK
        assertEquals(View.GONE, activity.findViewById<View>(R.id.drawer).visibility)
        assertTrue(good.readText().trimEnd().endsWith("}"))
        java.io.File(activity.backupDir(), "taken.json/file").mkdirs() // nothing can be saved under this name
        assertEquals(app.getString(R.string.export_failed), save("taken.json"))
        assertEquals(setOf("good.json", "taken.json"), activity.backupDir().list()!!.toSet())
    }

    @Test
    fun theClockLetsTheTvSleepInTheEnd() {
        val clock = Robolectric.buildActivity(OledScreensaverActivity::class.java).create().get()
        fun awake() = clock.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(3))
        assertTrue(awake())
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofHours(2))
        assertFalse(awake())
    }

    @Test
    fun fullStorageIsReportedInsteadOfCrashing() {
        val db = (app as LtvApp).db
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        var step = 0
        fun settle(done: () -> Boolean) {
            step++
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idle() } }
            // It failed once on GitHub and never here: say where and with what.
            assertTrue("wait $step, toasts ${ShadowToast.shownToastCount()}, last ${ShadowToast.getTextOfLatestToast()}, rows ${activity.layout.categories.map { it.name.take(20) }}", done())
        }
        fun reported() = ShadowToast.getTextOfLatestToast() == app.getString(R.string.save_failed)
        fun names() = activity.layout.categories.map { it.name }
        activity.edit { it.addCategory("Old") }
        settle { "Old" in names() }
        val before = names()

        db.limitTo(1)
        activity.edit { it.addCategory("x".repeat(500_000)) }
        settle(::reported)
        assertEquals(before, names())

        ShadowToast.reset()
        for (i in 1..50) shadowOf(app.packageManager).run { // the scan at the start finds apps and cannot save them
            val main = ComponentName("tv.new$i", "tv.new.Main")
            installPackage(PackageInfo().apply {
                packageName = main.packageName
                applicationInfo = ApplicationInfo().apply { packageName = main.packageName; nonLocalizedLabel = "x".repeat(1000) }
            })
            addActivityIfNotPresent(main)
            addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })
        }
        activity.scope.launch { activity.sync() }
        settle(::reported)

        db.limitTo(1L shl 30)
        activity.edit { it.addCategory("New") }
        settle { "New" in names() }
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun theFrameIsOpenWhereARowGoesOn() {
        for (i in 1..12) shadowOf(app.packageManager).run {
            val main = ComponentName("tv.app$i", "tv.app.Main")
            addActivityIfNotPresent(main)
            addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })
        }
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        val list = activity.findViewById<RecyclerView>(R.id.categories)
        fun first() = (list.adapter as CategoryAdapter).rows.filterIsInstance<HomeRow.Apps>().firstOrNull()
        fun settle(done: () -> Boolean) {
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) } }
            assertTrue(done())
        }
        fun frame(): android.graphics.RectF {
            var drawn: android.graphics.RectF? = null
            val canvas = object : android.graphics.Canvas() {
                override fun drawRoundRect(rect: android.graphics.RectF, rx: Float, ry: Float, paint: android.graphics.Paint) { drawn = drawn ?: android.graphics.RectF(rect) }
            }
            MoveFrame(activity).onDrawOver(canvas, list, RecyclerView.State())
            return drawn!!
        }
        fun show(mode: LayoutMode, apps: Int) {
            activity.edit { data ->
                data.copy(
                    categories = data.categories.map { it.copy(layoutMode = mode) },
                    apps = data.apps.mapIndexed { i, app -> app.copy(isHidden = i >= apps) },
                )
            }
            settle { first()?.run { category.layoutMode == mode && this.apps.size == apps } == true && list.childCount > 0 }
            activity.startMoving(first()!!.category.id, first()!!.apps.first().packageName, wholeCategory = true)
            settle { activity.categoryMoves != null }
        }
        settle { first() != null }
        show(LayoutMode.ROW, 12)
        assertTrue("${frame()}", frame().left > 0 && frame().right > list.width)
        show(LayoutMode.ROW, 2) // all on the screen
        assertTrue("${frame()}", frame().left > 0 && frame().right < list.width)
        show(LayoutMode.GRID, 12)
        assertTrue("${frame()}", frame().left > 0 && frame().right < list.width)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun aFocusedCardNeverCoversTheNextOne() = cardsKeepTheirDistance()

    @Test
    @Config(qualifiers = "ar-ldrtl-w960dp-h540dp-tvdpi")
    fun aFocusedCardNeverCoversTheNextOneRightToLeft() = cardsKeepTheirDistance()

    private fun cardsKeepTheirDistance() {
        for (i in 1..12) shadowOf(app.packageManager).run {
            val main = ComponentName("tv.app$i", "tv.app.Main")
            addActivityIfNotPresent(main)
            addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER) })
        }
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        val list = activity.findViewById<RecyclerView>(R.id.categories)
        val density = activity.resources.displayMetrics.density
        fun first() = (list.adapter as CategoryAdapter).rows.filterIsInstance<HomeRow.Apps>().firstOrNull()
        fun settle(done: () -> Boolean) {
            val end = System.nanoTime() + 20_000_000_000
            while (!done() && System.nanoTime() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) }
            assertTrue(done())
        }
        fun left(view: View) = android.graphics.Rect(0, 0, view.width, view.height).also { list.offsetDescendantRectToMyCoords(view, it) }
        settle { first() != null }
        for ((mode, sizes) in listOf(LayoutMode.ROW to listOf(60, 80, 110, 150, 180, 200), LayoutMode.GRID to (4..8).toList())) for (size in sizes) {
            activity.edit { data -> data.copy(categories = data.categories.map { it.copy(layoutMode = mode, columnsCount = size, rowHeightDp = size) }) }
            settle { first()!!.category.run { layoutMode == mode && rowHeightDp == size } }
            for (theme in THEMES.keys) {
                (app as LtvApp).prefs.theme = theme
                activity.restyle()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
                val row = (list.getChildAt(0) as ViewGroup)
                val cards = row.findViewById<RecyclerView>(R.id.cards)
                val at = "$theme $mode $size"
                val (one, two) = listOf(0, 1).map { left(cards.findViewHolderForAdapterPosition(it)!!.itemView.findViewById(R.id.frame)) }
                val ring = 6 * density
                val reach = (one.width() / 2f + ring) * activity.style.focusScale
                val apart = kotlin.math.abs(one.exactCenterX() - two.exactCenterX()) - two.width() / 2f
                assertTrue("$at: reaches $reach, next card at $apart", reach <= apart + 1)
                assertTrue("$at: wider than needed, $reach and $apart", apart - maxOf(reach, one.width() / 2f + 2 * ring) < 4)
                val rtl = list.layoutDirection == View.LAYOUT_DIRECTION_RTL
                val title = left(row.findViewById(R.id.title))
                val start = if (rtl) title.right - ring - one.right else one.left - title.left - ring
                assertEquals("$at: first card under the title", 0f, start, 2f)
                if (mode == LayoutMode.GRID) {
                    val last = left(cards.findViewHolderForAdapterPosition(size - 1)!!.itemView.findViewById(R.id.frame))
                    assertEquals("$at: the last column", one.top, last.top)
                    val edge = if (rtl) last.left - 40 * density - ring else list.width - 40 * density - ring - last.right
                    assertEquals("$at: the last card ends at the edge", 0f, edge, size + 2f)
                }
            }
        }
    }

    private fun installTwoApps() {
        for ((name, kind) in listOf("tv.one" to Intent.CATEGORY_LEANBACK_LAUNCHER, "phone.one" to Intent.CATEGORY_LAUNCHER)) {
            val main = ComponentName(name, "$name.Main")
            shadowOf(app.packageManager).run {
                addActivityIfNotPresent(main)
                addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(kind) })
            }
        }
    }

    @Test
    @Config(qualifiers = "fr-w960dp-h540dp")
    fun theFirstCategoriesAreTranslatedOnlyOnTheScreen() {
        installTwoApps()
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        val list = activity.findViewById<RecyclerView>(R.id.categories)
        fun titles() = (0 until list.childCount).mapNotNull { list.getChildAt(it).findViewById<TextView>(R.id.title)?.text?.toString() }
        fun saved() = (app as LtvApp).db.readLayout().categories.map { it.name }
        fun settle(done: () -> Boolean) { // the layout is read and saved on another thread
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) } }
            assertTrue("${titles()} ${saved()}", done())
        }
        settle { titles() == listOf("Applications TV", "Applications non TV") }
        assertEquals(listOf("TV Apps", "Non-TV Apps", "Favorites"), saved())

        activity.toggleDrawer()
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun views() = (0 until items.childCount).map(items::getChildAt)
        fun click(label: String) = views().last { (it as? TextView)?.text?.startsWith(label) == true }.performClick()
        fun rename(change: String?) {
            click(app.getString(R.string.rename))
            val field = views().first { it is android.widget.EditText } as TextView
            if (change != null) field.text = change else assertEquals("Applications TV", field.text.toString())
            click(app.getString(android.R.string.ok))
        }
        click(app.getString(R.string.all_apps))
        click(app.getString(R.string.categories))
        click("Applications TV")
        rename(null) // OK without a change: new apps still find the category by its saved name
        activity.edit { it.addCategory("Later") } // saved after the rename, if there was one
        settle { "Later" in saved() }
        assertEquals(listOf("TV Apps", "Non-TV Apps", "Favorites", "Later"), saved())
        rename("Salon")
        settle { titles().firstOrNull() == "Salon" && saved().first() == "Salon" }
    }

    @Test
    fun aHiddenAppCanBeOpenedWithoutShowingItAgain() {
        installTwoApps()
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        fun hidden() = activity.layout.apps.filter { it.isHidden }.map { it.packageName }
        fun settle(done: () -> Boolean) { // the layout is read and saved on another thread
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) } }
            assertTrue("${hidden()}", done())
        }
        settle { activity.layout.apps.size == 2 && activity.layout.homeRows().isNotEmpty() }
        val one = activity.layout.apps.first()
        activity.edit { it.updateApp(one.packageName) { app -> app.copy(isHidden = true) } }
        settle { hidden() == listOf(one.packageName) }
        activity.toggleDrawer()
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        fun texts() = (0 until items.childCount).mapNotNull { (items.getChildAt(it) as? TextView)?.text?.toString() }
        fun click(label: String) = (0 until items.childCount).map(items::getChildAt).last { (it as? TextView)?.text?.startsWith(label) == true }.performClick()
        click(app.getString(R.string.all_apps))
        click(app.getString(R.string.hidden_apps))
        click(one.displayName)
        assertTrue("${texts()}", texts().containsAll(listOf(R.string.open, R.string.unhide, R.string.app_info, R.string.uninstall).map(app::getString)))
        activity.onBackPressed()
        assertEquals(listOf(one.packageName), hidden()) // looking at the menu changes nothing
        click(one.displayName)
        click(app.getString(R.string.unhide))
        settle { hidden().isEmpty() && app.getString(R.string.no_hidden_apps) in texts() } // back on the list, which is now empty
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp")
    fun aCategoryIsMovedFromTheHoldMenu() {
        installTwoApps()
        val activity = Robolectric.buildActivity(LauncherActivity::class.java).setup().get()
        val list = activity.findViewById<RecyclerView>(R.id.categories)
        fun rows() = (list.adapter as CategoryAdapter).rows.filterIsInstance<HomeRow.Apps>().map { it.category.name }
        fun dimmed() = (0 until list.childCount).map { list.getChildAt(it).alpha < 1f }
        fun settle(done: () -> Boolean) { // the layout is read and saved on another thread
            repeat(200) { if (!done()) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) } }
            assertTrue("${rows()} ${dimmed()}", done())
        }
        fun press(key: Int) = listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { activity.dispatchKeyEvent(KeyEvent(it, key)) }
        settle { rows() == listOf("TV Apps", "Non-TV Apps") && list.childCount == 2 }

        val row = (list.adapter as CategoryAdapter).rows.first() as HomeRow.Apps
        activity.showActions(row.apps.first(), row.category)
        val items = activity.findViewById<ViewGroup>(R.id.drawer_items)
        val entries = (0 until items.childCount).map(items::getChildAt).filter { it.isClickable }.map { (it as TextView).text.toString() }
        assertEquals(listOf(R.string.open, R.string.app_info).map(app::getString), entries.take(2))
        assertEquals(app.getString(R.string.uninstall), entries.last()) // far from Open
        (0 until items.childCount).map(items::getChildAt).first { (it as? TextView)?.text?.toString() == app.getString(R.string.move_category) }.performClick()
        settle { dimmed() == listOf(false, true) }
        assertEquals(listOf(90f), activity.categoryMoves) // it is the first row: only down

        press(KeyEvent.KEYCODE_DPAD_RIGHT) // moves no app
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        settle { rows() == listOf("Non-TV Apps", "TV Apps") && dimmed() == listOf(true, false) }
        assertEquals(listOf(270f), activity.categoryMoves)
        // The frame around the category stands for the focus, not the card.
        val card = list.getChildAt(1).findViewById<RecyclerView>(R.id.cards).getChildAt(0).apply { isFocusableInTouchMode = true }
        assertTrue(card.requestFocus())
        fun look() = (card.findViewById<View>(R.id.ring).visibility == View.VISIBLE) to (card.translationZ > 0f)
        assertEquals(false to false, look())
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(true to true, look())
        assertEquals(listOf(false, false), dimmed())
        assertEquals(null, activity.moving)
        assertEquals(listOf("Non-TV Apps", "TV Apps"), (app as LtvApp).db.readLayout().homeRows().map { (it as HomeRow.Apps).category.name })
    }
}
