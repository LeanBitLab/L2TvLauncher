package com.leanbitlab.ltvl.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.leanbitlab.ltvl.LtvApp
import com.leanbitlab.ltvl.R
import com.leanbitlab.ltvl.data.PrefsStore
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
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.annotation.Config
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
    fun theStillClockShowsTheDateAndMovesOnlyWithTheMinute() {
        PrefsStore(app).screensaverAnimation = "still"
        val screen = Robolectric.buildActivity(OledScreensaverActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val clock = screen.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val row = clock.getChildAt(0) as ViewGroup
        assertEquals(2, (row.getChildAt(0) as TextView).text.lines().size)
        val start = row.x to row.y
        assertEquals((clock.width - row.measuredWidth) / 2f, row.x, 1f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMinutes(1))
        assertNotEquals(start, row.x to row.y)
        assertTrue(row.x >= clock.width * 0.05f && row.x + row.measuredWidth <= clock.width * 0.95f + 1)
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
}
